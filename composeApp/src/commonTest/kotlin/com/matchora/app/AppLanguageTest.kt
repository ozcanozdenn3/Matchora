package com.matchora.app

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.graphics.Color
import com.matchora.app.state.appLanguageFor
import com.matchora.app.state.appUiText
import com.matchora.app.state.installAppUiTranslations
import com.matchora.app.state.supportedAppLanguages
import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    @Test
    fun supportsTheAgreedFifteenLanguageOptions() {
        assertEquals(15, supportedAppLanguages.size)
        assertEquals(15, supportedAppLanguages.map { it.tag }.distinct().size)
    }

    @Test
    fun matchesDeviceLanguageAndFallsBackToEnglish() {
        assertEquals("es-ES", appLanguageFor("es-MX").tag)
        assertEquals("pt-BR", appLanguageFor("pt-PT").tag)
        assertEquals("en-US", appLanguageFor("sv-SE").tag)
    }

    @Test
    fun localizesDateAndCurrencySeparatorsWithoutChangingTurkishFormatting() {
        assertEquals("12/2/2026", appUiText("02.12.2026", "en-US"))
        assertEquals("2026/12/2", appUiText("02.12.2026", "ja-JP"))
        assertEquals("02.12.2026", appUiText("02.12.2026", "tr-TR"))
        assertEquals("₺10.50", appUiText("₺10,50", "en-US"))
        assertEquals("₺10,50", appUiText("₺10,50", "de-DE"))
        assertEquals("₺1,234.50", appUiText("₺1.234,50", "en-US"))
        assertEquals("₺1.234,50", appUiText("₺1.234,50", "de-DE"))
        assertEquals("₺12,34,567.50", appUiText("₺1.234.567,50", "hi-IN"))
    }

    @Test
    fun translatesStaticAndInterpolatedTextFromTheLoadedCatalog() {
        installAppUiTranslations(
            """{"static":{"es-ES":{"Maçlar":"Partidos"}},"templates":{"es-ES":{"{{0}} maç":"{{0}} partido"}}}"""
        )
        assertEquals("Partidos", appUiText("Maçlar", "es-ES"))
        assertEquals("3 partido", appUiText("3 maç", "es-ES"))
    }

    @Test
    fun localizesAnnotatedTextAndPreservesStyledSpans() {
        installAppUiTranslations(
            """{"static":{"en-US":{"Spor radarı":"Sports radar","Spor ":"Sports ","radarı":"radar"}},"templates":{}}"""
        )
        val source: AnnotatedString = buildAnnotatedString {
            pushStyle(SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
            append("Spor ")
            pop()
            pushStyle(SpanStyle(color = Color.Red))
            append("radarı")
            pop()
        }

        val translated = appUiText(source, "en-US")
        assertEquals("Sports radar", translated.text)
        assertEquals(2, translated.spanStyles.size)
    }

    @Test
    fun prefersSpecificTemplatesOverGenericInterpolatedPatterns() {
        installAppUiTranslations(
            """{"static":{"en-US":{}},"templates":{"en-US":{"{{0}} · {{1}}":"{{0}} · {{1}}","Saha · {{0}} oyun":"Field · {{0}} games","{{0}} · spor buluşmaları":"{{0}} · sports meetups","{{0}} aktif branş":"{{0}} active sports"}}}"""
        )

        assertEquals("Field · 0 games", appUiText("Saha · 0 oyun", "en-US"))
        assertEquals("CA · sports meetups", appUiText("CA · spor buluşmaları", "en-US"))
        assertEquals("63 active sports", appUiText("63 aktif branş", "en-US"))
    }
}
