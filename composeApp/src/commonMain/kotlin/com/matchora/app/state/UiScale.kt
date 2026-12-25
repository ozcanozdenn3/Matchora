package com.matchora.app.state

/** Screen density and text scale the Android app draws with. */
data class PhoneUiScale(val densityDpi: Int, val fontScale: Float)

/** Width the screens were designed for: the iPhone point width. */
private const val DESIGN_WIDTH_DP = 402
private const val MAX_FONT_SCALE = 1.1f

/**
 * Narrower Android phones (usually 360 dp) are given a lower density so they show the same layout as iOS
 * instead of an enlarged one; a large system text size is honoured up to [MAX_FONT_SCALE].
 */
fun phoneUiScale(widthDp: Int, densityDpi: Int, fontScale: Float): PhoneUiScale = PhoneUiScale(
    densityDpi = if (widthDp in 1 until DESIGN_WIDTH_DP) densityDpi * widthDp / DESIGN_WIDTH_DP else densityDpi,
    fontScale = fontScale.coerceAtMost(MAX_FONT_SCALE)
)
