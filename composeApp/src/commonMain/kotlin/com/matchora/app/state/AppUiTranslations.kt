package com.matchora.app.state

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.AnnotatedString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import matchora.composeapp.generated.resources.Res

private val appUiTranslationsState = mutableStateOf<Map<String, Map<String, String>>>(emptyMap())
private val appUiTemplateTranslationsState = mutableStateOf<Map<String, List<AppUiTemplateTranslation>>>(emptyMap())
private var appUiTranslationsLoaded = false

/** Identity of the installed catalog; lets composables cache a translation until the catalog changes. */
internal val appUiCatalog: Any get() = appUiTranslationsState.value

internal data class AppUiTemplateTranslation(
    val pattern: Regex,
    val translatedTemplate: String,
    val specificity: Int,
    val isGenericSeparatorOnly: Boolean
)

internal suspend fun loadAppUiTranslations() {
    if (appUiTranslationsLoaded) return
    installAppUiTranslations(Res.readBytes("files/app-translations.json").decodeToString())
}

internal fun installAppUiTranslations(serialized: String) {
    val root = Json.parseToJsonElement(serialized).jsonObject
    appUiTranslationsState.value = root.getValue("static").jsonObject.mapValues { (_, entries) ->
        entries.jsonObject.mapValues { (_, translation) -> translation.jsonPrimitive.content }
    }
    appUiTemplateTranslationsState.value = root.getValue("templates").jsonObject.mapValues { (_, entries) ->
        entries.jsonObject.map { (source, translation) ->
            appUiTemplate(source, translation.jsonPrimitive.content)
        }.sortedWith(
            compareBy<AppUiTemplateTranslation> { it.isGenericSeparatorOnly }
                .thenByDescending { it.specificity }
        )
    }
    appUiTranslationsLoaded = true
}

internal fun appUiTemplate(sourceTemplate: String, translatedTemplate: String): AppUiTemplateTranslation {
    val pattern = StringBuilder()
    var cursor = 0
    for (match in placeholderPattern.findAll(sourceTemplate)) {
        pattern.append(Regex.escape(sourceTemplate.substring(cursor, match.range.first)))
        pattern.append("([\\s\\S]*?)")
        cursor = match.range.last + 1
    }
    pattern.append(Regex.escape(sourceTemplate.substring(cursor)))
    val literalPart = sourceTemplate.replace(placeholderPattern, "")
    val hasWordOrDigit = literalPart.any { it.isLetterOrDigit() }
    return AppUiTemplateTranslation(
        Regex(pattern.toString()),
        translatedTemplate,
        literalPart.length,
        !hasWordOrDigit
    )
}

private val compoundSeparators = listOf("\n", " · ", " • ", " | ", " — ", " – ")

private fun translateUiCore(raw: String, languageTag: String, depth: Int): String {
    if (raw.isEmpty() || depth > 4) return raw
    val staticMap = appUiTranslationsState.value[languageTag]
    staticMap?.get(raw)?.let { return it }

    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return raw
    if (trimmed != raw) {
        val startIdx = raw.indexOf(trimmed)
        val prefix = raw.substring(0, startIdx)
        val suffix = raw.substring(startIdx + trimmed.length)
        val inner = translateUiCore(trimmed, languageTag, depth + 1)
        return if (inner == trimmed) raw else "$prefix$inner$suffix"
    }

    val templates = appUiTemplateTranslationsState.value[languageTag].orEmpty()

    // 1. Specific templates (those containing actual words/digits, not pure separator patterns)
    val specificMatch = templates.asSequence()
        .filter { !it.isGenericSeparatorOnly }
        .firstNotNullOfOrNull { template -> template.pattern.matchEntire(raw)?.let { template to it } }
    if (specificMatch != null) {
        val (template, result) = specificMatch
        return placeholderPattern.replace(template.translatedTemplate) { token ->
            val index = token.groupValues[1].toIntOrNull() ?: return@replace token.value
            val captured = result.groups[index + 1]?.value ?: return@replace token.value
            if (captured.isNotBlank() && captured != raw) translateUiCore(captured, languageTag, depth + 1) else captured
        }
    }

    // 2. Multi-segment decomposition (e.g. "Futbol · Orta · Rekabetçi", multiline blocks)
    if (depth < 3) {
        for (sep in compoundSeparators) {
            if (sep in raw) {
                val parts = raw.split(sep)
                if (parts.size >= 2) {
                    var changed = false
                    val mapped = parts.map { part ->
                        val next = if (part.isNotBlank() && part != raw) translateUiCore(part, languageTag, depth + 1) else part
                        if (next != part) changed = true
                        next
                    }
                    if (changed) return mapped.joinToString(sep)
                }
            }
        }
        // Short comma-separated day/tag lists (e.g. "Pzt, Çar, Cum")
        if (", " in raw && raw.length <= 64 && !raw.endsWith(".")) {
            val parts = raw.split(", ")
            if (parts.size in 2..7 && parts.all { it.length <= 20 }) {
                var changed = false
                val mapped = parts.map { part ->
                    val next = translateUiCore(part, languageTag, depth + 1)
                    if (next != part) changed = true
                    next
                }
                if (changed) return mapped.joinToString(", ")
            }
        }
        // "Label: Value" pairs when Label translates
        val colonIdx = raw.indexOf(": ")
        if (colonIdx > 0 && raw.indexOf(": ", colonIdx + 2) < 0) {
            val left = raw.substring(0, colonIdx)
            val right = raw.substring(colonIdx + 2)
            val leftTranslated = staticMap?.get(left)
            if (leftTranslated != null) {
                val rightTranslated = translateUiCore(right, languageTag, depth + 1)
                return "$leftTranslated: $rightTranslated"
            }
        }
        // Leading symbol/emoji + space (e.g. "⚽ Futbol", "✓ Onaylandı", "✕ Reddedildi")
        val firstSpace = raw.indexOf(' ')
        if (firstSpace in 1..6) {
            val head = raw.substring(0, firstSpace)
            val tail = raw.substring(firstSpace + 1)
            if (head.none { it.isLetterOrDigit() } && tail.isNotBlank()) {
                val tailTranslated = translateUiCore(tail, languageTag, depth + 1)
                if (tailTranslated != tail) return "$head $tailTranslated"
            }
        }
        // Trailing space + symbol/emoji (e.g. "Bekliyor ⏳", "⚽ Futbol ✕")
        val lastSpace = raw.lastIndexOf(' ')
        if (lastSpace > 0 && raw.length - lastSpace - 1 in 1..6) {
            val body = raw.substring(0, lastSpace)
            val end = raw.substring(lastSpace + 1)
            if (end.none { it.isLetterOrDigit() } && body.isNotBlank()) {
                val bodyTranslated = translateUiCore(body, languageTag, depth + 1)
                if (bodyTranslated != body) return "$bodyTranslated $end"
            }
        }
    }

    // 3. Generic separator-only templates fallback
    val genericMatch = templates.asSequence()
        .filter { it.isGenericSeparatorOnly }
        .firstNotNullOfOrNull { template -> template.pattern.matchEntire(raw)?.let { template to it } }
    if (genericMatch != null) {
        val (template, result) = genericMatch
        return placeholderPattern.replace(template.translatedTemplate) { token ->
            val index = token.groupValues[1].toIntOrNull() ?: return@replace token.value
            val captured = result.groups[index + 1]?.value ?: return@replace token.value
            if (captured.isNotBlank() && captured != raw) translateUiCore(captured, languageTag, depth + 1) else captured
        }
    }

    return raw
}

fun appUiText(source: String, languageTag: String): String {
    if (source.isEmpty()) return source
    val localized = if (languageTag.startsWith("tr", ignoreCase = true)) {
        source
    } else {
        translateUiCore(source, languageTag, depth = 0)
    }
    return localizedDatePattern.replace(localized) { match ->
        val day = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val year = match.groupValues[3]
        when (languageTag) {
            "en-US" -> "$month/$day/$year"
            "ja-JP", "zh-Hans" -> "$year/$month/$day"
            "ko-KR" -> "$year. $month. $day."
            "nl-NL" -> "$day-$month-$year"
            "tr-TR", "de-DE", "ru-RU" -> "${day.toString().padStart(2, '0')}.${month.toString().padStart(2, '0')}.$year"
            else -> "$day/$month/$year"
        }
    }.let { value ->
        localizedTryAmountPattern.replace(value) { match ->
            val digits = match.groupValues[2].filter(Char::isDigit)
            val grouped = groupCurrencyDigits(digits, currencyGroupSeparator(languageTag), languageTag == "hi-IN")
            "₺${match.groupValues[1]}$grouped${currencyDecimalSeparator(languageTag)}${match.groupValues[3]}"
        }
    }
}

fun appUiText(source: AnnotatedString, languageTag: String): AnnotatedString {
    val translated = appUiText(source.text, languageTag)
    if (translated == source.text) return source

    val builder = AnnotatedString.Builder(translated)
    source.spanStyles.forEach { span ->
        val sourceSpan = source.text.substring(span.start, span.end)
        val translatedSpan = appUiText(sourceSpan, languageTag)
        val start = translated.indexOf(translatedSpan)
        if (start >= 0) builder.addStyle(span.item, start, start + translatedSpan.length)
    }
    return builder.toAnnotatedString()
}

private fun currencyDecimalSeparator(languageTag: String): String = when (languageTag) {
    "en-US", "ja-JP", "zh-Hans", "ko-KR", "hi-IN" -> "."
    "ar" -> "٫"
    else -> ","
}

private fun currencyGroupSeparator(languageTag: String): String = when (languageTag) {
    "fr-FR" -> "\u202f"
    "ru-RU" -> "\u00a0"
    "ar" -> "٬"
    "tr-TR", "de-DE", "es-ES", "pt-BR", "it-IT", "nl-NL", "id-ID" -> "."
    else -> ","
}

private fun groupCurrencyDigits(digits: String, separator: String, indianGrouping: Boolean): String {
    if (digits.length <= 3) return digits
    val groups = mutableListOf<String>()
    var end = digits.length
    var groupSize = 3
    while (end > 0) {
        val start = (end - groupSize).coerceAtLeast(0)
        groups += digits.substring(start, end)
        end = start
        groupSize = if (indianGrouping) 2 else 3
    }
    return groups.asReversed().joinToString(separator)
}

private val placeholderPattern = Regex("""\{\{(\d+)\}\}""")
private val localizedDatePattern = Regex("""(?<!\d)(\d{1,2})\.(\d{1,2})\.(\d{4})(?!\d)""")
private val localizedTryAmountPattern = Regex("""₺(\s*)(\d{1,3}(?:[.,]\d{3})*|\d+)[,.](\d{2})(?!\d)""")
