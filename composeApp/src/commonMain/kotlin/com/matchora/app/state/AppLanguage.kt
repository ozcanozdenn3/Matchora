package com.matchora.app.state

import androidx.compose.runtime.staticCompositionLocalOf

data class AppLanguage(val tag: String, val label: String) {
    /** The flag shown next to the language: the region in its tag, or the country it is most spoken in. */
    val flag: String
        get() = countryFlag(when (tag) { "ar" -> "SA"; "zh-Hans" -> "CN"; else -> tag.substringAfter('-', "") })
}

val supportedAppLanguages = listOf(
    AppLanguage("tr-TR", "Türkçe"),
    AppLanguage("en-US", "English"),
    AppLanguage("es-ES", "Español"),
    AppLanguage("pt-BR", "Português (Brasil)"),
    AppLanguage("de-DE", "Deutsch"),
    AppLanguage("fr-FR", "Français"),
    AppLanguage("it-IT", "Italiano"),
    AppLanguage("ar", "العربية"),
    AppLanguage("ja-JP", "日本語"),
    AppLanguage("zh-Hans", "简体中文"),
    AppLanguage("hi-IN", "हिन्दी"),
    AppLanguage("id-ID", "Bahasa Indonesia"),
    AppLanguage("ko-KR", "한국어"),
    AppLanguage("nl-NL", "Nederlands"),
    AppLanguage("ru-RU", "Русский")
)

fun appLanguageFor(tag: String?): AppLanguage {
    val normalized = tag?.replace('_', '-')?.lowercase().orEmpty()
    return supportedAppLanguages.firstOrNull { it.tag.lowercase() == normalized }
        ?: supportedAppLanguages.firstOrNull { it.tag.substringBefore('-').lowercase() == normalized.substringBefore('-') }
        ?: supportedAppLanguages.first { it.tag == "en-US" }
}

val LocalAppLanguage = staticCompositionLocalOf { supportedAppLanguages.first { it.tag == "en-US" } }
val LocalOnAppLanguageChange = staticCompositionLocalOf<(String) -> Unit> { {} }
