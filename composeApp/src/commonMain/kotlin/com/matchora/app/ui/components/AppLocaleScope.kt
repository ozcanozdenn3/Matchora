package com.matchora.app.ui.components

import androidx.compose.runtime.Composable

/** Shows platform-formatted widgets (calendar, clock) in the app language instead of the device language. */
@Composable
expect fun AppLocaleScope(languageTag: String, content: @Composable () -> Unit)
