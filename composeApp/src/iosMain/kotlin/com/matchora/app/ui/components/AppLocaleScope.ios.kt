package com.matchora.app.ui.components

import androidx.compose.runtime.Composable

/** iOS already formats with the app language: savePreferredAppLanguage writes it to AppleLanguages. */
@Composable
actual fun AppLocaleScope(languageTag: String, content: @Composable () -> Unit) = content()
