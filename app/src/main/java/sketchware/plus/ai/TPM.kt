package sketchware.plus.ai

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * TPM / TPS / RPM tracker + rate limit predictor, one instance per model.
 *
 * Rules:
 *  - Uses a MONOTONIC clock (user changing phone time / NTP can't corrupt windows).
 *  - A record is "in window" while timestamp > now - window (expires exactly at ts + window).
 *  - Delay >= 0  -> wait that many ms.   Delay == -1 ([IMPOSSIBLE]) -> request can NEVER fit, don't loop.
 *
 * Flow for one API call:
 *   val r = tpm.reserve(estimate)          // wait r.waitMs and retry until r.granted
 *   ...call API...
 *   tpm.settle(r, usage.total_tokens)      // fix estimate with REAL usage  (this keeps UI numbers right)
 *   // failed before reaching provider -> tpm.cancel(r)
 *   // got HTTP 429                    -> tpm.onRateLimited(retryAfterMs)
 *   // response has x-ratelimit-* hdrs -> tpm.syncFromHeaders(...)
 */
class TPM @JvmOverloads constructor(
    val modelName: String = "default",
    @Volatile var tpmLimit: Int = DEFAULT_TPM_LIMIT,
    @Volatile var rpmLimit: Int = DEFAULT_RPM_LIMIT,
    @Volatile var tpsLimit: Int = DEFAULT_TPS_LIMIT, // <= 0 disables the per-second check
    @Volatile var minuteWindowMs: Long = DEFAULT_MINUTE_WINDOW_MS,
    @Volatile var secondWindowMs: Long = DEFAULT_SECOND_WINDOW_MS,
    @Volatile var safetyMarginRatio: Float = DEFAULT_SAFETY_MARGIN_RATIO,
    private val clock: () -> Long = MONOTONIC_CLOCK
) {

    class TokenRecord(
        val id: Long,
        val timestampMs: Long,
        var tokenCount: Int,
        var requestCount: Int = 1
    )

    /** Result of [reserve]. */
    class Reservation(
        val id: Long,
        val waitMs: Long,
        val impossible: Boolean,
        val estimatedTokens: Int
    ) {
        val granted: Boolean get() = id >= 0 && waitMs == 0L && !impossible
    }

    data class TpmStatus(
        val modelName: String,
        val currentTpm: Int,
        val tpmLimit: Int,
        val remainingTpm: Int,
        val currentTps: Int,
        val tpsLimit: Int,
        val remainingTps: Int,
        val currentRpm: Int,
        val rpmLimit: Int,
        val remainingRpm: Int,
        val usagePercentageMinute: Int,
        val usagePercentageSecond: Int,
        val usagePercentageRpm: Int,
        val isNearLimit: Boolean,
        val activeRecordsCount: Int,
        /** ms until usage starts dropping (oldest record in minute window expires). 0 = nothing tracked. */
        val nextFreeMs: Long = 0L,
        /** ms still blocked after a 429. 0 = not blocked. */
        val blockedForMs: Long = 0L
    )

    private class Caps(val tpm: Int, val tps: Int, val rpm: Int)

    private val lock = Any()
    private val ids = AtomicLong(0)

    // Sorted oldest-first. Guarded by [lock].
    private val records = ArrayList<TokenRecord>()
    private var blockedUntilMs = 0L

    /** Learned actual/estimate ratio so estimates get closer to real usage over time. */
    @Volatile var calibration: Double = 1.0
        private set

    companion object {
        const val DEFAULT_TPM_LIMIT: Int = 8000
        const val DEFAULT_RPM_LIMIT: Int = 30
        const val DEFAULT_TPS_LIMIT: Int = 134
        const val DEFAULT_MINUTE_WINDOW_MS: Long = 60_000L
        const val DEFAULT_SECOND_WINDOW_MS: Long = 1_000L
        const val DEFAULT_SAFETY_MARGIN_RATIO: Float = 0.95f
        const val IMPOSSIBLE: Long = -1L

        private const val CHARS_PER_TOKEN_ESTIMATE: Double = 3.8

        @JvmField
        val MONOTONIC_CLOCK: () -> Long = { System.nanoTime() / 1_000_000L }

        private val modelRegistry = ConcurrentHashMap<String, TPM>()

        @Volatile private var activeKey: String? = null

        /** Global toggle to bypass proactive TPM/RPM delays while maintaining token calculation metrics. */
        @JvmStatic
        @Volatile
        var bypassRateLimits: Boolean = false

        @JvmStatic
        val shared: TPM by lazy { TPM("global") }

        private fun normalize(name: String?): String? {
            if (name.isNullOrBlank()) return null
            return name.trim().lowercase().removePrefix("models/")
        }

        /** Get (or create) tracker for a model. Name is normalized so "Models/X" == "x". */
        @JvmStatic
        fun forModel(modelName: String?): TPM {
            val key = normalize(modelName) ?: return shared
            return modelRegistry.computeIfAbsent(key) { TPM(modelName = it) }
        }

        /** Same, but also applies this model's real limits (pass <= 0 to leave a limit unchanged). */
        @JvmStatic
        fun forModel(modelName: String?, tpm: Int, rpm: Int, tps: Int = 0): TPM {
            val t = forModel(modelName)
            if (tpm > 0) t.tpmLimit = tpm
            if (rpm > 0) t.rpmLimit = rpm
            if (tps > 0) t.tpsLimit = tps
            return t
        }

        /** Call when the user switches model so the UI and the requests read the same tracker. */
        @JvmStatic
        fun setActiveModel(modelName: String?) {
            activeKey = normalize(modelName)
            if (activeKey != null) forModel(activeKey)
        }

        @JvmStatic
        fun active(): TPM = activeKey?.let { forModel(it) } ?: shared

        /** Status of every model that has a tracker (for a usage screen). */
        @JvmStatic
        fun allStatuses(): List<TpmStatus> = modelRegistry.values.map { it.getStatus() }

        @JvmStatic
        fun resetAll() {
            modelRegistry.values.forEach { it.reset() }
            shared.reset()
        }

        @JvmStatic
        fun estimateTokens(text: CharSequence?): Int {
            if (text.isNullOrEmpty()) return 0
            return max(1, ceil(text.length / CHARS_PER_TOKEN_ESTIMATE).toInt())
        }

        @JvmStatic
        @JvmOverloads
        fun estimatePayloadTokens(promptText: CharSequence?, systemInstruction: CharSequence? = null): Int {
            var total = estimateTokens(promptText)
            if (!systemInstruction.isNullOrEmpty()) {
                total += estimateTokens(systemInstruction) + 4
            }
            return total
        }
    }

    val safeTpmLimit: Int get() = max(1, (tpmLimit * safetyMarginRatio).toInt())
    val safeTpsLimit: Int get() = max(1, (tpsLimit * safetyMarginRatio).toInt())
    val safeRpmLimit: Int get() = max(1, (rpmLimit * safetyMarginRatio).toInt())

    private fun caps() = Caps(safeTpmLimit, safeTpsLimit, safeRpmLimit)

    /** Estimate that uses this model's learned calibration. */
    fun estimate(promptText: CharSequence?, systemInstruction: CharSequence? = null): Int =
        ceil(estimatePayloadTokens(promptText, systemInstruction) * calibration).toInt()

    // ---------------------------------------------------------------- reserve / settle

    /** Atomic check-and-reserve. If granted, the estimate is already counted. */
    fun reserve(estimatedTokens: Int): Reservation {
        val est = max(0, estimatedTokens)
        synchronized(lock) {
            val now = clock()
            pruneLocked(now)
            if (bypassRateLimits) {
                val id = ids.incrementAndGet()
                addRecordLocked(TokenRecord(id, now, est, 1))
                return Reservation(id, 0L, false, est)
            }
            val delay = delayLocked(est, now, caps())
            return when {
                delay == IMPOSSIBLE -> Reservation(-1, 0, true, est)
                delay > 0 -> Reservation(-1, delay, false, est)
                else -> {
                    val id = ids.incrementAndGet()
                    addRecordLocked(TokenRecord(id, now, est, 1))
                    Reservation(id, 0, false, est)
                }
            }
        }
    }

    /** Replace the estimate with the REAL token usage from the API response. */
    fun settle(reservation: Reservation, actualTokens: Int) {
        if (!reservation.granted || actualTokens < 0) return
        synchronized(lock) {
            val rec = findLocked(reservation.id) ?: return
            rec.tokenCount = actualTokens
            if (reservation.estimatedTokens > 0 && actualTokens > 0) {
                val observed = actualTokens.toDouble() / reservation.estimatedTokens
                calibration = (calibration * 0.8 + observed * 0.2).coerceIn(0.5, 2.0)
            }
        }
    }

    /** Request never reached the provider (network error etc): give the budget back. */
    fun cancel(reservation: Reservation) {
        if (!reservation.granted) return
        synchronized(lock) { records.removeAll { it.id == reservation.id } }
    }

    /** Old API kept: 0 = reserved & go, >0 = wait ms, -1 = can never fit. */
    fun tryAcquire(estimatedTokens: Int): Long {
        val r = reserve(estimatedTokens)
        return if (r.impossible) IMPOSSIBLE else r.waitMs
    }

    // ---------------------------------------------------------------- record

    fun recordTokens(tokens: Int) {
        synchronized(lock) {
            val now = clock()
            addRecordLocked(TokenRecord(ids.incrementAndGet(), now, max(0, tokens), 1))
            pruneLocked(now)
        }
    }

    fun recordTextUsage(text: CharSequence?): Int {
        val estimated = estimateTokens(text)
        recordTokens(estimated)
        return estimated
    }

    /** Provider said 429. Block everything for this model until retry-after passes. */
    @JvmOverloads
    fun onRateLimited(retryAfterMs: Long = 1_000L) {
        synchronized(lock) {
            blockedUntilMs = max(blockedUntilMs, clock() + max(1_000L, retryAfterMs))
        }
    }

    /**
     * Sync with provider headers (x-ratelimit-limit-tokens / remaining-tokens / limit-requests / remaining-requests).
     * Pass -1 for anything you don't have. Fixes limits AND drift when other apps share the same key.
     */
    @JvmOverloads
    fun syncFromHeaders(
        limitTokens: Int = -1,
        remainingTokens: Int = -1,
        limitRequests: Int = -1,
        remainingRequests: Int = -1
    ) {
        synchronized(lock) {
            val now = clock()
            pruneLocked(now)
            if (limitTokens > 0) tpmLimit = limitTokens
            if (limitRequests > 0) rpmLimit = limitRequests

            if (remainingTokens >= 0) {
                val missing = (tpmLimit - remainingTokens) - tokensInWindowLocked(now, minuteWindowMs)
                if (missing > 0) addRecordLocked(TokenRecord(ids.incrementAndGet(), now, missing, 0))
            }
            if (remainingRequests >= 0) {
                val missing = (rpmLimit - remainingRequests) - requestsInWindowLocked(now, minuteWindowMs)
                if (missing > 0) addRecordLocked(TokenRecord(ids.incrementAndGet(), now, 0, missing))
            }
        }
    }

    // ---------------------------------------------------------------- current

    fun getCurrentTpm(): Int = synchronized(lock) { tokensInWindowLocked(clock(), minuteWindowMs) }
    fun getCurrentTps(): Int = synchronized(lock) { tokensInWindowLocked(clock(), secondWindowMs) }
    fun getCurrentRpm(): Int = synchronized(lock) { requestsInWindowLocked(clock(), minuteWindowMs) }

    fun getRemainingTpm(): Int = max(0, tpmLimit - getCurrentTpm())
    fun getRemainingTps(): Int = max(0, tpsLimit - getCurrentTps())
    fun getRemainingRpm(): Int = max(0, rpmLimit - getCurrentRpm())

    // ---------------------------------------------------------------- predict

    /** Uses the exact same logic as the delay calc, so predict and wait can never disagree. */
    fun predictWillExceed(estimatedTokens: Int): Boolean = calculateRequiredDelayMs(estimatedTokens) != 0L

    /** 0 = go now, >0 = wait ms, -1 = request can never fit under the limits. Does NOT reserve. */
    fun calculateRequiredDelayMs(estimatedTokens: Int): Long {
        synchronized(lock) {
            val now = clock()
            pruneLocked(now)
            return delayLocked(max(0, estimatedTokens), now, caps())
        }
    }

    fun acquireDelayOrProceed(estimatedTokens: Int): Long = calculateRequiredDelayMs(estimatedTokens)

    // ---------------------------------------------------------------- status

    fun getStatus(): TpmStatus {
        synchronized(lock) {
            val now = clock()
            pruneLocked(now)
            val c = caps()
            val tpm = tokensInWindowLocked(now, minuteWindowMs)
            val tps = tokensInWindowLocked(now, secondWindowMs)
            val rpm = requestsInWindowLocked(now, minuteWindowMs)

            fun pct(cur: Int, lim: Int) =
                if (lim > 0) ((cur.toLong() * 100) / lim).toInt().coerceIn(0, 100) else 0

            val oldest = records.firstOrNull { it.timestampMs > now - minuteWindowMs }
            val tpsOn = tpsLimit > 0

            return TpmStatus(
                modelName = modelName,
                currentTpm = tpm,
                tpmLimit = tpmLimit,
                remainingTpm = max(0, tpmLimit - tpm),
                currentTps = tps,
                tpsLimit = tpsLimit,
                remainingTps = max(0, tpsLimit - tps),
                currentRpm = rpm,
                rpmLimit = rpmLimit,
                remainingRpm = max(0, rpmLimit - rpm),
                usagePercentageMinute = pct(tpm, tpmLimit),
                usagePercentageSecond = pct(tps, tpsLimit),
                usagePercentageRpm = pct(rpm, rpmLimit),
                isNearLimit = tpm >= c.tpm || (tpsOn && tps >= c.tps) || rpm >= c.rpm || blockedUntilMs > now,
                activeRecordsCount = records.size,
                nextFreeMs = if (oldest == null) 0L else max(0L, oldest.timestampMs + minuteWindowMs - now),
                blockedForMs = max(0L, blockedUntilMs - now)
            )
        }
    }

    fun reset() {
        synchronized(lock) {
            records.clear()
            blockedUntilMs = 0L
        }
    }

    // ---------------------------------------------------------------- internals (lock held)

    private fun findLocked(id: Long): TokenRecord? {
        for (i in records.indices.reversed()) if (records[i].id == id) return records[i]
        return null
    }

    private fun addRecordLocked(record: TokenRecord) {
        val outOfOrder = records.isNotEmpty() && record.timestampMs < records[records.size - 1].timestampMs
        records.add(record)
        if (outOfOrder) records.sortBy { it.timestampMs }
    }

    private fun tokensInWindowLocked(now: Long, windowMs: Long): Int {
        val cutoff = now - windowMs
        var sum = 0L
        for (r in records) if (r.timestampMs > cutoff) sum += r.tokenCount
        return sum.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun requestsInWindowLocked(now: Long, windowMs: Long): Int {
        val cutoff = now - windowMs
        var sum = 0L
        for (r in records) if (r.timestampMs > cutoff) sum += r.requestCount
        return sum.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun delayLocked(tokens: Int, now: Long, c: Caps): Long {
        // Bigger than the whole budget -> waiting never helps. Caller must shrink the prompt.
        if (tokens > c.tpm) return IMPOSSIBLE

        var delay = max(0L, blockedUntilMs - now)
        delay = max(delay, windowDelayLocked(now, minuteWindowMs, tokens.toLong(), c.tpm) { it.tokenCount })
        if (tpsLimit > 0) {
            // A request bigger than the per-second cap can only wait for an empty second, so cap the ask.
            delay = max(delay, windowDelayLocked(now, secondWindowMs, min(tokens, c.tps).toLong(), c.tps) { it.tokenCount })
        }
        delay = max(delay, windowDelayLocked(now, minuteWindowMs, 1L, c.rpm) { it.requestCount })
        return delay
    }

    /** How long until [needed] more units fit under [limit]. Frees as many old records as required. */
    private inline fun windowDelayLocked(
        now: Long,
        windowMs: Long,
        needed: Long,
        limit: Int,
        weight: (TokenRecord) -> Int
    ): Long {
        val cutoff = now - windowMs
        var used = 0L
        for (r in records) if (r.timestampMs > cutoff) used += weight(r)

        if (used + needed <= limit) return 0L

        val mustFree = used + needed - limit
        var freed = 0L
        for (r in records) {
            if (r.timestampMs <= cutoff) continue
            freed += weight(r)
            if (freed >= mustFree) return max(0L, r.timestampMs + windowMs - now)
        }
        return 0L
    }

    private fun pruneLocked(now: Long) {
        val cutoff = now - max(minuteWindowMs, secondWindowMs)
        var drop = 0
        while (drop < records.size && records[drop].timestampMs <= cutoff) drop++
        if (drop > 0) records.subList(0, drop).clear()
    }
}