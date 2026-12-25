package com.matchora.app

import com.matchora.app.state.phoneUiScale
import kotlin.test.Test
import kotlin.test.assertEquals

class UiScaleTest {
    @Test
    fun narrowPhoneIsShrunkToTheDesignWidth() {
        // 1080 px at 480 dpi is 360 dp wide; the same pixels must count as 402 dp.
        val scale = phoneUiScale(widthDp = 360, densityDpi = 480, fontScale = 1f)
        assertEquals(429, scale.densityDpi)
        assertEquals(1f, scale.fontScale)
    }

    @Test
    fun wideScreensKeepTheirDensity() {
        assertEquals(420, phoneUiScale(widthDp = 411, densityDpi = 420, fontScale = 1f).densityDpi)
        assertEquals(320, phoneUiScale(widthDp = 800, densityDpi = 320, fontScale = 1f).densityDpi)
    }

    @Test
    fun largeSystemTextIsCappedAndSmallTextIsKept() {
        assertEquals(1.1f, phoneUiScale(widthDp = 411, densityDpi = 420, fontScale = 1.5f).fontScale)
        assertEquals(0.85f, phoneUiScale(widthDp = 411, densityDpi = 420, fontScale = 0.85f).fontScale)
    }

    @Test
    fun unknownWidthChangesNothing() {
        assertEquals(480, phoneUiScale(widthDp = 0, densityDpi = 480, fontScale = 1f).densityDpi)
    }
}
