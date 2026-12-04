package sketchware.plus.ai

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * TPM / TPS / RPM calculator and rate limit predictor.
 *
 * Rolling windows: 60s for TPM/RPM, 1s for TPS. A record is "in window" while
 * timestamp > now - window, so it expires EXACTLY at timestamp + window
 * (delays returned are exact, no off-by-one).
 */
class TPM @JvmOverloads constructor(
    val modelName: String = "default",
    @Volatile var tpmLimit: Int = DEFAULT_TPM_LIMIT,
    @Volatile var rpmLimit: Int = DEFAULT_RPM_LIMIT,
    @Volatile var tpsLimit: Int = DEFAULT_TPS_LIMIT,
    @Volatile var minuteWindowMs: Long = DEFAULT_MINUTE_WINDOW_MS,
    @Volatile var secondWindowMs: Long = DEFAULT_SECOND_WINDOW_MS,
    @Volatile var safetyMarginRatio: Float = DEFAULT_SAFETY_MARGIN_RATIO
) {

    data class TokenRecord(
        val timestampMs: Long,
        val tokenCount: Int,
        val requestCount: Int = 1
    )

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
        val activeRecordsCount: Int
    )

    private val lock = Any()

    // Always kept sorted by timestamp (oldest first). Guarded by [lock].
    private val records = ArrayList<TokenRecord>()

    companion object {
        const val DEFAULT_TPM_LIMIT: Int = 8000
        const val DEFAULT_RPM_LIMIT: Int = 30
        const val DEFAULT_TPS_LIMIT: Int = 134
        const val DEFAULT_MINUTE_WINDOW_MS: Long = 60_000L
        const val DEFAULT_SECOND_WINDOW_MS: Long = 1_000L
        const val DEFAULT_SAFETY_MARGIN_RATIO: Float = 0.95f

        private const val CHARS_PER_TOKEN_ESTIMATE: Double = 3.8

        private val modelRegistry = ConcurrentHashMap<String, TPM>()

        @JvmStatic
        val shared: TPM by lazy { TPM("global") }

        @JvmStatic
        fun forModel(modelName: String?): TPM {
            if (modelName.isNullOrBlank()) return shared
            val key = modelName.trim().lowercase()
            return modelRegistry.computeIfAbsent(key) { name -> TPM(modelName = name) }
        }

        @JvmStatic
        fun estimateTokens(text: CharSequence?): Int {
            if (text.isNullOrEmpty()) return 0
            return max(1, ceil(text.length / CHARS_PER_TOKEN_ESTIMATE).toInt())
        }

        // FIX: @JvmOverloads so Java can call estimatePayloadTokens(prompt) with one arg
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

    val safeTpmLimit: Int
        get() = max(1, (tpmLimit * safetyMarginRatio).toInt())

    val safeTpsLimit: Int
        get() = max(1, (tpsLimit * safetyMarginRatio).toInt())

    val safeRpmLimit: Int
        get() = max(1, (rpmLimit * safetyMarginRatio).toInt())

    // ---------------------------------------------------------------- record

    @JvmOverloads
    fun recordTokens(tokens: Int, timestampMs: Long = System.currentTimeMillis()) {
        // FIX: 0 tokens is valid (failed/empty response), only clamp negatives
        val safeTokens = max(0, tokens)
        synchronized(lock) {
            addRecordLocked(TokenRecord(timestampMs, safeTokens, requestCount = 1))
            // FIX: prune against real "now", not the record's own timestamp
            pruneLocked(max(timestampMs, System.currentTimeMillis()))
        }
    }

    @JvmOverloads
    fun recordTextUsage(text: CharSequence?, timestampMs: Long = System.currentTimeMillis()): Int {
        val estimated = estimateTokens(text)
        recordTokens(estimated, timestampMs)
        return estimated
    }

    /**
     * FIX: atomic check-and-reserve. The old acquireDelayOrProceed only checked, so
     * two threads could both get 0 and blow the limit together.
     * Returns 0 and records the usage if it can go now, otherwise returns the delay
     * in ms and records nothing.
     */
    @JvmOverloads
    fun tryAcquire(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Long {
        synchronized(lock) {
            pruneLocked(currentTimeMs)
            val delay = delayLocked(estimatedTokens, currentTimeMs)
            if (delay == 0L) {
                addRecordLocked(TokenRecord(currentTimeMs, max(0, estimatedTokens), 1))
            }
            return delay
        }
    }

    // ---------------------------------------------------------------- current

    @JvmOverloads
    fun getCurrentTpm(currentTimeMs: Long = System.currentTimeMillis()): Int =
        synchronized(lock) { tokensInWindowLocked(currentTimeMs, minuteWindowMs) }

    @JvmOverloads
    fun getCurrentTps(currentTimeMs: Long = System.currentTimeMillis()): Int =
        synchronized(lock) { tokensInWindowLocked(currentTimeMs, secondWindowMs) }

    @JvmOverloads
    fun getCurrentRpm(currentTimeMs: Long = System.currentTimeMillis()): Int =
        synchronized(lock) { requestsInWindowLocked(currentTimeMs, minuteWindowMs) }

    @JvmOverloads
    fun getRemainingTpm(currentTimeMs: Long = System.currentTimeMillis()): Int =
        max(0, tpmLimit - getCurrentTpm(currentTimeMs))

    @JvmOverloads
    fun getRemainingTps(currentTimeMs: Long = System.currentTimeMillis()): Int =
        max(0, tpsLimit - getCurrentTps(currentTimeMs))

    @JvmOverloads
    fun getRemainingRpm(currentTimeMs: Long = System.currentTimeMillis()): Int =
        max(0, rpmLimit - getCurrentRpm(currentTimeMs))

    // ---------------------------------------------------------------- predict

    @JvmOverloads
    fun predictWillExceed(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Boolean {
        synchronized(lock) {
            pruneLocked(currentTimeMs)
            val tpm = tokensInWindowLocked(currentTimeMs, minuteWindowMs)
            val tps = tokensInWindowLocked(currentTimeMs, secondWindowMs)
            val rpm = requestsInWindowLocked(currentTimeMs, minuteWindowMs)

            val exceedTpm = (tpm.toLong() + estimatedTokens) > safeTpmLimit
            // FIX: a single request bigger than the TPS cap could NEVER pass, so it
            // always reported "exceed". Cap the per-second check to the limit itself.
            val exceedTps = (tps.toLong() + min(estimatedTokens, safeTpsLimit)) > safeTpsLimit
            val exceedRpm = (rpm + 1) > safeRpmLimit
            return exceedTpm || exceedTps || exceedRpm
        }
    }

    @JvmOverloads
    fun calculateRequiredDelayMs(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Long {
        synchronized(lock) {
            pruneLocked(currentTimeMs)
            return delayLocked(estimatedTokens, currentTimeMs)
        }
    }

    @JvmOverloads
    fun acquireDelayOrProceed(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Long =
        calculateRequiredDelayMs(estimatedTokens, currentTimeMs)

    // ---------------------------------------------------------------- status

    @JvmOverloads
    fun getStatus(currentTimeMs: Long = System.currentTimeMillis()): TpmStatus {
        synchronized(lock) {
            pruneLocked(currentTimeMs)
            // FIX: one consistent snapshot instead of 3 separate prune+scan calls
            val tpm = tokensInWindowLocked(currentTimeMs, minuteWindowMs)
            val tps = tokensInWindowLocked(currentTimeMs, secondWindowMs)
            val rpm = requestsInWindowLocked(currentTimeMs, minuteWindowMs)

            fun pct(cur: Int, lim: Int) = if (lim > 0) ((cur.toLong() * 100) / lim).toInt() else 0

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
                isNearLimit = tpm >= safeTpmLimit || tps >= safeTpsLimit || rpm >= safeRpmLimit,
                activeRecordsCount = records.size
            )
        }
    }

    fun reset() {
        synchronized(lock) { records.clear() }
    }

    // ---------------------------------------------------------------- internals (call with lock held)

    private fun addRecordLocked(record: TokenRecord) {
        val outOfOrder = records.isNotEmpty() && record.timestampMs < records[records.size - 1].timestampMs
        records.add(record)
        // FIX: delay math + prune assume oldest-first. Custom timestamps could break that.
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

    private fun delayLocked(estimatedTokens: Int, now: Long): Long {
        val tpmDelay = windowDelayLocked(
            now = now,
            windowMs = minuteWindowMs,
            needed = estimatedTokens,
            limit = safeTpmLimit,
            weight = { it.tokenCount }
        )
        // FIX: cap the per-request ask at the TPS limit, otherwise big requests got
        // a pointless delay every single time (they can never "fit" in 1 second).
        val tpsDelay = windowDelayLocked(
            now = now,
            windowMs = secondWindowMs,
            needed = min(estimatedTokens, safeTpsLimit),
            limit = safeTpsLimit,
            weight = { it.tokenCount }
        )
        val rpmDelay = windowDelayLocked(
            now = now,
            windowMs = minuteWindowMs,
            needed = 1,
            limit = safeRpmLimit,
            weight = { it.requestCount }
        )
        return max(tpmDelay, max(tpsDelay, rpmDelay))
    }

    /**
     * Generic "how long until [needed] more units fit under [limit]" calc.
     * FIX (RPM): old code only waited for the OLDEST record to expire, which is wrong
     * when you're several requests over. This frees as many records as actually needed.
     */
    private inline fun windowDelayLocked(
        now: Long,
        windowMs: Long,
        needed: Int,
        limit: Int,
        weight: (TokenRecord) -> Int
    ): Long {
        val cutoff = now - windowMs
        var used = 0L
        val inWindow = ArrayList<TokenRecord>()
        for (r in records) {
            if (r.timestampMs > cutoff) {
                used += weight(r)
                inWindow.add(r)
            }
        }

        if (used + needed <= limit) return 0L
        if (inWindow.isEmpty()) return 0L // waiting can't help, nothing to expire

        // Request is bigger than the whole limit: best case is a totally empty window.
        if (needed > limit) {
            val last = inWindow[inWindow.size - 1]
            return max(0L, last.timestampMs + windowMs - now)
        }

        val mustFree = (used + needed) - limit
        var freed = 0L
        var releaseAt = now
        for (r in inWindow) {
            freed += weight(r)
            releaseAt = r.timestampMs + windowMs
            if (freed >= mustFree) break
        }
        return max(0L, releaseAt - now)
    }

    private fun pruneLocked(now: Long) {
        // Longest window decides what's safe to drop (FIX: respects a custom secondWindowMs > minuteWindowMs too)
        val cutoff = now - max(minuteWindowMs, secondWindowMs)
        var drop = 0
        while (drop < records.size && records[drop].timestampMs <= cutoff) drop++
        if (drop > 0) records.subList(0, drop).clear()
    }
}