package io.kmmagent.retry

data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 500,
    val maxDelayMillis: Long = 5_000,
    val backoffMultiplier: Double = 2.0,
    val retryOnStatuses: Set<Int> = setOf(429, 500, 502, 503, 504, 529)
) {
    init {
        require(maxAttempts > 0) { "maxAttempts must be greater than 0" }
        require(initialDelayMillis >= 0) { "initialDelayMillis must be non-negative" }
        require(maxDelayMillis >= initialDelayMillis) { "maxDelayMillis must be >= initialDelayMillis" }
        require(backoffMultiplier >= 1.0) { "backoffMultiplier must be >= 1.0" }
    }
}
