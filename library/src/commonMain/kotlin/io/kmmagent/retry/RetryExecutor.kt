package io.kmmagent.retry

import io.kmmagent.exceptions.ApiException
import kotlinx.coroutines.delay
import kotlin.math.min

suspend fun <T> withRetry(policy: RetryPolicy, block: suspend () -> T): T {
    var currentDelay = policy.initialDelayMillis
    var lastError: Throwable? = null

    repeat(policy.maxAttempts) { attempt ->
        try {
            return block()
        } catch (error: Throwable) {
            lastError = error
            val shouldRetry = when (error) {
                is ApiException -> error.statusCode in policy.retryOnStatuses
                else -> false
            }

            if (!shouldRetry || attempt == policy.maxAttempts - 1) {
                throw error
            }

            delay(currentDelay)
            currentDelay = min((currentDelay * policy.backoffMultiplier).toLong(), policy.maxDelayMillis)
        }
    }

    throw lastError ?: IllegalStateException("Retry executor finished without result")
}
