package com.matchora.app

import com.matchora.app.domain.Sport
import com.matchora.app.state.isTeamSport
import com.matchora.app.ui.components.defaultTournamentRoster
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TournamentRosterDefaultTest {
    @Test
    fun noTeamSportStartsAtOneAthlete() {
        val tooSmall = Sport.entries.filter { it.isTeamSport && defaultTournamentRoster(it) < 2 }
        assertTrue(tooSmall.isEmpty(), "team sports that start a tournament roster at one: $tooSmall")
    }

    @Test
    fun newTeamSportsStartAtTheirOwnFormat() {
        assertEquals(4, defaultTournamentRoster(Sport.ESPORTS_PUBG_MOBILE))
        assertEquals(5, defaultTournamentRoster(Sport.ESPORTS_MOBILE_LEGENDS))
        assertEquals(12, defaultTournamentRoster(Sport.DRAGON_BOAT))
        assertEquals(7, defaultTournamentRoster(Sport.NETBALL))
    }

    @Test
    fun existingStartingValuesStayTheSame() {
        assertEquals(5, defaultTournamentRoster(Sport.FOOTBALL))
        assertEquals(6, defaultTournamentRoster(Sport.VOLLEYBALL))
        assertEquals(11, defaultTournamentRoster(Sport.CRICKET))
        assertEquals(2, defaultTournamentRoster(Sport.PADEL))
        assertEquals(1, defaultTournamentRoster(Sport.TENNIS))
        assertEquals(1, defaultTournamentRoster(Sport.CUSTOM))
    }
}
