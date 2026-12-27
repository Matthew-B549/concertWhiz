package com.concertwhiz.app.core.util

sealed interface AppResult<out T> {
    data class Success<T>(val data: T, val warnings: List<String> = emptyList()) : AppResult<T>
    data class Error(val error: AppError) : AppResult<Nothing>
}

sealed class AppError(val userMessage: String) {
    data class Network(val detail: String? = null) :
        AppError(detail ?: "Network error. Check your internet connection and try again.")

    data class RateLimited(val providerName: String) :
        AppError("$providerName rate limit reached. Showing cached or alternate results.")

    data class MissingApiKey(val providerName: String) :
        AppError("$providerName API key is not configured in local.properties.")

    data class InvalidUsername(val username: String) :
        AppError("Could not find Last.fm user \"$username\". Double-check the username.")

    data class ParseError(val detail: String) :
        AppError("Failed to parse file: $detail")

    data class Unknown(val detail: String? = null) :
        AppError(detail ?: "Something went wrong. Please try again.")
}
