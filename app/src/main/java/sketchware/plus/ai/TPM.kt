package sketchware.plus.ai

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import kotlin.math.ceil
import kotlin.math.max

/**
 * TPM (Tokens Per Minute), TPS (Tokens Per Second), and RPM (Requests Per Minute)
 * Calculator & Rate Limit Predictor.
 *
 * Tracks token and request usage over rolling time windows (60 seconds for TPM/RPM, 1 second for TPS)
 * to predict when AI requests will hit rate limits (default: 8,000 TPM, 30 RPM) and calculates
 * exact delay times (in milliseconds) to prevent API rate-limit errors (HTTP 429).
 */
class TPM @JvmOverloads constructor(
    /** Identifier or model name for this calculator instance. */
    val modelName: String = "default",

    /** Maximum allowed tokens per minute (default 8000). */
    var tpmLimit: Int = DEFAULT_TPM_LIMIT,

    /** Maximum allowed requests per minute (default 30). */
    var rpmLimit: Int = DEFAULT_RPM_LIMIT,

    /** Maximum allowed tokens per second (default 8000 / 60 ≈ 134 or configurable). */
    var tpsLimit: Int = DEFAULT_TPS_LIMIT,

    /** Rolling TPM/RPM window duration in milliseconds (default 60,000ms = 1 minute). */
    var minuteWindowMs: Long = DEFAULT_MINUTE_WINDOW_MS,

    /** Rolling TPS window duration in milliseconds (default 1,000ms = 1 second). */
    var secondWindowMs: Long = DEFAULT_SECOND_WINDOW_MS,

    /** Safety threshold ratio (e.g. 0.95 = start throttling at 95% of limit). */
    var safetyMarginRatio: Float = DEFAULT_SAFETY_MARGIN_RATIO
) {

    /** Single token usage record entry. */
    data class TokenRecord(
        val timestampMs: Long,
        val tokenCount: Int,
        val requestCount: Int = 1
    )

    /** Comprehensive status snapshot of TPM, TPS, and RPM metrics. */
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

    private val records = ConcurrentLinkedDeque<TokenRecord>()

    companion object {
        /** Default TPM limit requested for AI models (8000 TPM). */
        const val DEFAULT_TPM_LIMIT: Int = 8000

        /** Default RPM limit for tool-calling AI models (30 RPM). */
        const val DEFAULT_RPM_LIMIT: Int = 30

        /** Default TPS limit (default set to 8000 TPM / 60s ≈ 134 TPS). */
        const val DEFAULT_TPS_LIMIT: Int = 134

        /** 1 minute rolling window (60,000 milliseconds). */
        const val DEFAULT_MINUTE_WINDOW_MS: Long = 60_000L

        /** 1 second rolling window (1,000 milliseconds). */
        const val DEFAULT_SECOND_WINDOW_MS: Long = 1_000L

        /** Safety ratio to prevent hitting exact ceiling (95%). */
        const val DEFAULT_SAFETY_MARGIN_RATIO: Float = 0.95f

        /** Estimated average characters per token for English & code. */
        private const val CHARS_PER_TOKEN_ESTIMATE: Double = 3.8

        /** Thread-safe registry mapping model names to their respective TPM instances. */
        private val modelRegistry = ConcurrentHashMap<String, TPM>()

        /** Shared global instance for general or fallback token tracking. */
        @JvmStatic
        val shared: TPM by lazy { TPM("global") }

        /**
         * Returns a thread-safe TPM calculator instance dedicated to the given [modelName].
         * Automatically normalizes model keys and configures limits.
         */
        @JvmStatic
        fun forModel(modelName: String?): TPM {
            if (modelName.isNullOrEmpty()) return shared
            val key = modelName.trim().lowercase()
            return modelRegistry.computeIfAbsent(key) { name ->
                TPM(
                    modelName = name,
                    tpmLimit = DEFAULT_TPM_LIMIT,
                    rpmLimit = DEFAULT_RPM_LIMIT,
                    tpsLimit = DEFAULT_TPS_LIMIT
                )
            }
        }

        /**
         * Fast token estimation based on character count heuristics.
         * Accounts for spaces, code symbols, and formatting overhead.
         */
        @JvmStatic
        fun estimateTokens(text: CharSequence?): Int {
            if (text.isNullOrEmpty()) return 0
            val length = text.length
            val estimated = ceil(length / CHARS_PER_TOKEN_ESTIMATE).toInt()
            return max(1, estimated)
        }

        /**
         * Estimates tokens for a complete prompt payload including optional system instructions.
         */
        @JvmStatic
        fun estimatePayloadTokens(promptText: CharSequence?, systemInstruction: CharSequence? = null): Int {
            var total = estimateTokens(promptText)
            if (!systemInstruction.isNullOrEmpty()) {
                total += estimateTokens(systemInstruction) + 4
            }
            return total
        }
    }

    /** Effective maximum usable TPM before safety throttling kicks in. */
    val safeTpmLimit: Int
        get() = max(1, (tpmLimit * safetyMarginRatio).toInt())

    /** Effective maximum usable TPS before safety throttling kicks in. */
    val safeTpsLimit: Int
        get() = max(1, (tpsLimit * safetyMarginRatio).toInt())

    /** Effective maximum usable RPM before safety throttling kicks in. */
    val safeRpmLimit: Int
        get() = max(1, (rpmLimit * safetyMarginRatio).toInt())

    /**
     * Records token and request consumption at the specified timestamp.
     *
     * @param tokens Number of tokens consumed (prompt + completion or estimate).
     * @param timestampMs Time of usage (defaults to current time).
     */
    @JvmOverloads
    fun recordTokens(tokens: Int, timestampMs: Long = System.currentTimeMillis()) {
        val safeTokens = max(1, tokens)
        records.add(TokenRecord(timestampMs, safeTokens, requestCount = 1))
        pruneExpiredRecords(timestampMs)
    }

    /**
     * Estimates and records token usage for a text payload.
     * Returns the estimated token count.
     */
    @JvmOverloads
    fun recordTextUsage(text: CharSequence?, timestampMs: Long = System.currentTimeMillis()): Int {
        val estimated = estimateTokens(text)
        recordTokens(estimated, timestampMs)
        return estimated
    }

    /**
     * Gets total tokens consumed in the active rolling 60-second window (Tokens Per Minute).
     */
    @JvmOverloads
    fun getCurrentTpm(currentTimeMs: Long = System.currentTimeMillis()): Int {
        pruneExpiredRecords(currentTimeMs)
        val cutoff = currentTimeMs - minuteWindowMs
        var sum = 0
        for (record in records) {
            if (record.timestampMs >= cutoff) {
                sum += record.tokenCount
            }
        }
        return sum
    }

    /**
     * Gets total tokens consumed in the active rolling 1-second window (Tokens Per Second).
     */
    @JvmOverloads
    fun getCurrentTps(currentTimeMs: Long = System.currentTimeMillis()): Int {
        pruneExpiredRecords(currentTimeMs)
        val cutoff = currentTimeMs - secondWindowMs
        var sum = 0
        for (record in records) {
            if (record.timestampMs >= cutoff) {
                sum += record.tokenCount
            }
        }
        return sum
    }

    /**
     * Gets total requests executed in the active rolling 60-second window (Requests Per Minute).
     */
    @JvmOverloads
    fun getCurrentRpm(currentTimeMs: Long = System.currentTimeMillis()): Int {
        pruneExpiredRecords(currentTimeMs)
        val cutoff = currentTimeMs - minuteWindowMs
        var count = 0
        for (record in records) {
            if (record.timestampMs >= cutoff) {
                count += record.requestCount
            }
        }
        return count
    }

    /** Gets remaining TPM available in the 1-minute window. */
    @JvmOverloads
    fun getRemainingTpm(currentTimeMs: Long = System.currentTimeMillis()): Int {
        val current = getCurrentTpm(currentTimeMs)
        return max(0, tpmLimit - current)
    }

    /** Gets remaining TPS available in the 1-second window. */
    @JvmOverloads
    fun getRemainingTps(currentTimeMs: Long = System.currentTimeMillis()): Int {
        val current = getCurrentTps(currentTimeMs)
        return max(0, tpsLimit - current)
    }

    /** Gets remaining RPM available in the 1-minute window. */
    @JvmOverloads
    fun getRemainingRpm(currentTimeMs: Long = System.currentTimeMillis()): Int {
        val current = getCurrentRpm(currentTimeMs)
        return max(0, rpmLimit - current)
    }

    /**
     * Predicts whether adding [estimatedTokens] will breach TPM, TPS, or RPM safe limits.
     */
    @JvmOverloads
    fun predictWillExceed(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Boolean {
        val currentTpm = getCurrentTpm(currentTimeMs)
        val currentTps = getCurrentTps(currentTimeMs)
        val currentRpm = getCurrentRpm(currentTimeMs)

        val exceedTpm = (currentTpm + estimatedTokens) > safeTpmLimit
        val exceedTps = (currentTps + estimatedTokens) > safeTpsLimit
        val exceedRpm = (currentRpm + 1) > safeRpmLimit

        return exceedTpm || exceedTps || exceedRpm
    }

    /**
     * Calculates required delay (in milliseconds) considering TPM (60s), TPS (1s), and RPM (60s) limits.
     * Returns 0L if request can proceed immediately.
     */
    @JvmOverloads
    fun calculateRequiredDelayMs(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Long {
        pruneExpiredRecords(currentTimeMs)

        val tpmDelay = calculateDelayForWindowMs(
            estimatedTokens = estimatedTokens,
            currentTimeMs = currentTimeMs,
            windowMs = minuteWindowMs,
            targetLimit = safeTpmLimit
        )

        val tpsDelay = calculateDelayForWindowMs(
            estimatedTokens = estimatedTokens,
            currentTimeMs = currentTimeMs,
            windowMs = secondWindowMs,
            targetLimit = safeTpsLimit
        )

        val rpmDelay = calculateRpmDelayMs(
            currentTimeMs = currentTimeMs,
            windowMs = minuteWindowMs,
            targetRpmLimit = safeRpmLimit
        )

        return max(tpmDelay, max(tpsDelay, rpmDelay))
    }

    /**
     * Checks if a request can proceed now, or returns the required delay in milliseconds.
     */
    @JvmOverloads
    fun acquireDelayOrProceed(estimatedTokens: Int, currentTimeMs: Long = System.currentTimeMillis()): Long {
        return calculateRequiredDelayMs(estimatedTokens, currentTimeMs)
    }

    /**
     * Returns a snapshot of current TPM, TPS, and RPM metrics and health status.
     */
    @JvmOverloads
    fun getStatus(currentTimeMs: Long = System.currentTimeMillis()): TpmStatus {
        val currentTpm = getCurrentTpm(currentTimeMs)
        val currentTps = getCurrentTps(currentTimeMs)
        val currentRpm = getCurrentRpm(currentTimeMs)

        val remainingTpm = max(0, tpmLimit - currentTpm)
        val remainingTps = max(0, tpsLimit - currentTps)
        val remainingRpm = max(0, rpmLimit - currentRpm)

        val percentageMinute = if (tpmLimit > 0) ((currentTpm.toFloat() / tpmLimit) * 100).toInt() else 0
        val percentageSecond = if (tpsLimit > 0) ((currentTps.toFloat() / tpsLimit) * 100).toInt() else 0
        val percentageRpm = if (rpmLimit > 0) ((currentRpm.toFloat() / rpmLimit) * 100).toInt() else 0

        val isNear = (currentTpm >= safeTpmLimit) || (currentTps >= safeTpsLimit) || (currentRpm >= safeRpmLimit)

        return TpmStatus(
            modelName = modelName,
            currentTpm = currentTpm,
            tpmLimit = tpmLimit,
            remainingTpm = remainingTpm,
            currentTps = currentTps,
            tpsLimit = tpsLimit,
            remainingTps = remainingTps,
            currentRpm = currentRpm,
            rpmLimit = rpmLimit,
            remainingRpm = remainingRpm,
            usagePercentageMinute = percentageMinute,
            usagePercentageSecond = percentageSecond,
            usagePercentageRpm = percentageRpm,
            isNearLimit = isNear,
            activeRecordsCount = records.size
        )
    }

    /**
     * Clears all token records for this instance.
     */
    fun reset() {
        records.clear()
    }

    /**
     * Computes required delay for a specific token window duration and limit threshold.
     */
    private fun calculateDelayForWindowMs(
        estimatedTokens: Int,
        currentTimeMs: Long,
        windowMs: Long,
        targetLimit: Int
    ): Long {
        val cutoff = currentTimeMs - windowMs
        var windowTokensSum = 0

        val windowRecords = ArrayList<TokenRecord>()
        for (record in records) {
            if (record.timestampMs >= cutoff) {
                windowTokensSum += record.tokenCount
                windowRecords.add(record)
            }
        }

        if (windowTokensSum + estimatedTokens <= targetLimit) {
            return 0L
        }

        if (estimatedTokens > targetLimit) {
            val oldest = windowRecords.firstOrNull()
            val waitUntilMs = oldest?.let { it.timestampMs + windowMs } ?: (currentTimeMs + windowMs)
            return max(0L, waitUntilMs - currentTimeMs)
        }

        val neededFreedTokens = (windowTokensSum + estimatedTokens) - targetLimit
        var freedTokens = 0
        var releaseTimestampMs = currentTimeMs

        for (record in windowRecords) {
            freedTokens += record.tokenCount
            releaseTimestampMs = record.timestampMs + windowMs
            if (freedTokens >= neededFreedTokens) {
                break
            }
        }

        return max(0L, releaseTimestampMs - currentTimeMs)
    }

    /**
     * Computes required delay for RPM limit threshold.
     */
    private fun calculateRpmDelayMs(
        currentTimeMs: Long,
        windowMs: Long,
        targetRpmLimit: Int
    ): Long {
        val cutoff = currentTimeMs - windowMs
        var windowRpmCount = 0
        val windowRecords = ArrayList<TokenRecord>()

        for (record in records) {
            if (record.timestampMs >= cutoff) {
                windowRpmCount += record.requestCount
                windowRecords.add(record)
            }
        }

        if (windowRpmCount + 1 <= targetRpmLimit) {
            return 0L
        }

        val oldest = windowRecords.firstOrNull()
        val releaseTimestampMs = oldest?.let { it.timestampMs + windowMs } ?: (currentTimeMs + windowMs)
        return max(0L, releaseTimestampMs - currentTimeMs)
    }

    /**
     * Removes records older than [minuteWindowMs] relative to [currentTimeMs].
     */
    private fun pruneExpiredRecords(currentTimeMs: Long) {
        val cutoff = currentTimeMs - minuteWindowMs
        while (true) {
            val first = records.peekFirst() ?: break
            if (first.timestampMs < cutoff) {
                records.pollFirst()
            } else {
                break
            }
        }
    }
}
