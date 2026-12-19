package com.matchora.app

import com.matchora.app.state.Mission
import com.matchora.app.ui.screens.passportMissionMeta
import com.matchora.app.ui.screens.passportSignedDelta
import kotlin.test.Test
import kotlin.test.assertEquals

class PassportCardsTest {
    private fun mission(progress: Int, target: Int, claimed: Boolean = false) =
        Mission("m1", "Örnek görev", "Örnek açıklama", progress, target, 15, "🧩", claimed)

    @Test fun rowValuesAlwaysCarryTheirSign() {
        assertEquals("+14", passportSignedDelta(14))
        assertEquals("−8", passportSignedDelta(-8))
        assertEquals("0", passportSignedDelta(0))
    }

    @Test fun missionRowShowsCappedProgressAndWhereTheRewardStands() {
        assertEquals("2/3 · Devam ediyor", passportMissionMeta(mission(2, 3)))
        assertEquals("3/3 · Tamamlandı", passportMissionMeta(mission(5, 3)))
        assertEquals("3/3 · Ödül yüklendi ✓", passportMissionMeta(mission(3, 3, claimed = true)))
    }
}
