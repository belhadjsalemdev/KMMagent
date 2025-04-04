package io.kmmagent.models

data class SafetyResult(
    val allowed: Boolean,
    val reason: String? = null
)