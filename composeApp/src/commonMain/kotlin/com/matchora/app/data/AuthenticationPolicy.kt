package com.matchora.app.data

import kotlinx.serialization.json.JsonObject

private val signInEmailPattern = Regex("^[^\\s@<>()\\[\\]\\\\,;:\"]+@[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+\$")

/** A sign-in e-mail address the way the server accepts it, trimmed and in lower case; null when it is not an address. */
fun normalizeSignInEmail(value: String): String? {
    val email = value.trim().lowercase()
    return email.takeIf { it.length <= 254 && it.indexOf('@') <= 64 && signInEmailPattern.matches(it) }
}

/**
 * The sign-in buttons for a platform. X is offered only when the server's configuration ([serverAuth], the "auth"
 * part of /v1/config) reports it connected, so the button never shows while that sign-in cannot work.
 */
fun supportedSignInProviders(platform: String, serverAuth: JsonObject? = null): List<String> =
    (if (platform == "ios") listOf("apple", "google") else listOf("google")) +
        listOfNotNull("x".takeIf { serverAuth?.b("x") == true })

fun normalizeAuthPhone(value: String): String? {
    val raw = value.trim()
    if (raw.startsWith("+")) {
        val digits = raw.substring(1).filter(Char::isDigit)
        return if (digits.length in 7..15) "+$digits" else null
    }
    var digits = raw.filter(Char::isDigit)
    if (digits.startsWith("90") && digits.length == 12) digits = digits.substring(2)
    if (digits.startsWith("0") && digits.length == 11) digits = digits.substring(1)
    if (Regex("^5\\d{9}$").matches(digits)) return "+90$digits"
    return if (digits.length in 7..15) "+$digits" else null
}

private fun looksTechnicalErrorMessage(message: String): Boolean {
    val trimmed = message.trim()
    if (trimmed.isEmpty()) return true
    if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("<")) return true
    val lower = trimmed.lowercase().replace("\u0307", "")
    return listOf(
        "exception", "throwable", "nsurlerror", "firebase console", "blaze",
        "socket", "timeout", "timed out", "connection refused", "cleartext",
        "failed to connect", "unable to resolve", "unknownhost", "eofexception",
        "stacktrace", "http ", "status code", "internal error", "permission denied",
        "an error occurred", "operation couldn't be completed", "domain="
    ).any { it in lower }
}

fun friendlyErrorMessage(error: Throwable?, fallback: String = "İşlem tamamlanamadı."): String {
    if (error is BackendFailure) {
        val raw = error.message.orEmpty().trim()
        val lower = raw.lowercase().replace("\u0307", "")
        return when {
            error.code == "OFFLINE" || error.code == "NETWORK_ERROR" ||
                "bağlanılamadı" in lower || "ulaşılamadı" in lower || "internet bağlantısı" in lower ->
                "İnternet bağlantısı yok"
            raw.isNotBlank() && !looksTechnicalErrorMessage(raw) -> raw
            else -> fallback
        }
    }
    val raw = error?.message.orEmpty().trim()
    val lower = raw.lowercase().replace("\u0307", "")
    return when {
        "bağlanılamadı" in lower || "ulaşılamadı" in lower || "internet" in lower ||
            "network" in lower || "unknownhost" in lower || "failed to connect" in lower ||
            "connection refused" in lower || "nsurlerror" in lower ->
            "İnternet bağlantısı yok"
        raw.isNotBlank() && !looksTechnicalErrorMessage(raw) -> raw
        else -> fallback
    }
}
