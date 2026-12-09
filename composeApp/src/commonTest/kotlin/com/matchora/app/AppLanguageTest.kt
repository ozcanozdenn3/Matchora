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
    fun everyLanguageHasItsOwnFlag() {
        assertEquals("🇹🇷", appLanguageFor("tr-TR").flag)
        assertEquals("🇧🇷", appLanguageFor("pt-BR").flag)
        assertEquals("🇸🇦", appLanguageFor("ar").flag)
        assertEquals("🇨🇳", appLanguageFor("zh-Hans").flag)
        assertEquals(15, supportedAppLanguages.map { it.flag }.filter { it.length == 4 }.distinct().size)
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

    @Test
    fun templatesWhosePlaceholdersDoNotStartAtZeroOrAreReorderedStillResolve() {
        installAppUiTranslations(
            """{"static":{"en-US":{}},"templates":{"en-US":{"Davet Kodu: {{1}}":"Invite Code: {{1}}","Bağlantı: {{2}}":"Link: {{2}}","{{1}} · {{0}} kişi":"{{1}} · {{0}} people","{{0}} / {{1}}":"{{1}} of {{0}}"}}}"""
        )

        assertEquals("Invite Code: #ILN-AB12CD", appUiText("Davet Kodu: #ILN-AB12CD", "en-US"))
        assertEquals("Link: matchora://event/1", appUiText("Bağlantı: matchora://event/1", "en-US"))
        assertEquals("Kadıköy · 8 people", appUiText("Kadıköy · 8 kişi", "en-US"))
        assertEquals("10 of 4", appUiText("4 / 10", "en-US"))
    }

    @Test
    fun serverDatesAreLocalizedAsDatesAndNeverAsWords() {
        installAppUiTranslations(
            """{"static":{"en-US":{"Ara":"Search","Cum":"Fri","Bugün":"Today"},"de-DE":{"Ara":"Suchen"},"ja-JP":{"Ara":"検索"},"ko-KR":{"Ara":"검색"}},"templates":{"en-US":{"{{0}} {{1}}":"{{0}} {{1}}","Son başvuru: {{0}}":"Apply by {{0}}"},"de-DE":{"{{0}} {{1}}":"{{0}} {{1}}"},"ja-JP":{"{{0}} {{1}}":"{{0}} {{1}}"},"ko-KR":{"{{0}} {{1}}":"{{0}} {{1}}"}}}"""
        )

        assertEquals("Dec 5", appUiText("5 Ara", "en-US"))
        assertEquals("Dec 5, 2026", appUiText("5 Ara 2026", "en-US"))
        assertEquals("Fri Dec 5 20:00", appUiText("Cum 5 Ara 20:00", "en-US"))
        assertEquals("Today · May 12", appUiText("Bugün · 12 May", "en-US"))
        assertEquals("Apply by Jan 31", appUiText("Son başvuru: 31 Oca", "en-US"))
        assertEquals("5. Dez. 2026", appUiText("5 Ara 2026", "de-DE"))
        assertEquals("2026年12月5日", appUiText("5 Ara 2026", "ja-JP"))
        assertEquals("12월 5일", appUiText("5 Ara", "ko-KR"))
        // The word itself still translates, a longer word is left alone, and Turkish is untouched.
        assertEquals("Search", appUiText("Ara", "en-US"))
        assertEquals("5 Aralık", appUiText("5 Aralık", "en-US"))
        assertEquals("5 Ara", appUiText("5 Ara", "tr-TR"))
    }

    @Test
    fun namesPeopleChoseAreNeverTranslatedAndCompoundTextIsNotSwallowedByOneTemplate() {
        installAppUiTranslations(
            """{"static":{"en-US":{"Spor":"Sports","Kaptan":"Captain","Futbol":"Football"}},"templates":{"en-US":{"{{0}} maç":"{{0}} matches","Kaptan: {{0}}":"Captain: {{0}}","{{0}} · {{1}}":"{{0}} · {{1}}"}}}"""
        )
        com.matchora.app.state.protectUiNames(listOf("Kaptan Spor · Futbol", "12 maç"))
        // A club may be called anything, including text that looks like a template or a word list.
        assertEquals("Kaptan Spor · Futbol", appUiText("Kaptan Spor · Futbol", "en-US"))
        assertEquals("12 maç", appUiText("12 maç", "en-US"))
        assertEquals("Captain: 12 maç", appUiText("Kaptan: 12 maç", "en-US"))
        assertEquals("8 matches", appUiText("8 maç", "en-US"))
        // "Kaptan: {{0}}" must not capture across the separator; each segment is translated on its own.
        assertEquals("Captain: Ali · 8 matches", appUiText("Kaptan: Ali · 8 maç", "en-US"))
        assertEquals("Football · 8 matches", appUiText("Futbol · 8 maç", "en-US"))
        com.matchora.app.state.protectUiNames(emptyList())
    }
}
