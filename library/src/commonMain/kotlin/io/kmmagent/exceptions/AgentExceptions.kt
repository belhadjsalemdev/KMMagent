package io.kmmagent.exceptions

open class AgentException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class ApiException(
    val statusCode: Int,
    message: String,
    cause: Throwable? = null
) : AgentException(message, cause)

class ToolExecutionException(message: String, cause: Throwable? = null) : AgentException(message, cause)

class MaxIterationsException(message: String) : AgentException(message)
