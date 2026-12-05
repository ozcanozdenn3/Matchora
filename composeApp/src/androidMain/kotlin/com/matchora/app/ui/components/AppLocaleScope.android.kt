package com.matchora.app.ui.components

import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Before Android 13 there is no per-app locale, so month, weekday and widget labels would follow the device. */
@Composable
actual fun AppLocaleScope(languageTag: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val current = LocalConfiguration.current
    val localized = remember(context, current, languageTag) {
        val configuration = Configuration(current).apply { setLocale(Locale.forLanguageTag(languageTag)) }
        val resources = context.createConfigurationContext(configuration).resources
        object : ContextWrapper(context) { override fun getResources(): Resources = resources } to configuration
    }
    CompositionLocalProvider(LocalContext provides localized.first, LocalConfiguration provides localized.second, content = content)
}
