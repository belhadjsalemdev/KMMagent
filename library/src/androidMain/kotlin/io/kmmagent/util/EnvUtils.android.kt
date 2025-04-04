package io.kmmagent.util

actual fun getEnv(name: String): String? = System.getenv(name)
