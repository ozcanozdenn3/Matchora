package com.matchora.app

import com.matchora.app.domain.EventStatus
import com.matchora.app.state.DemoData
import com.matchora.app.state.SportEvent
import com.matchora.app.ui.screens.ChatComposerState
import com.matchora.app.ui.screens.chatComposerState
import com.matchora.app.ui.screens.homeSpotlight
import kotlin.test.*

class HomeSpotlightAndChatBarTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val me = "me"

    private fun listing(
        id: String,
        startsInHours: Long = 5,
        status: EventStatus = EventStatus.PUBLISHED,
        hostId: String = "host-x",
        emergency: Boolean = false,
        durationMin: Int = 90,
    ): SportEvent = DemoData.events.first().copy(
        id = id, hostId = hostId, status = status, emergency = emergency, durationMin = durationMin,
        startsAtEpochMillis = now + startsInHours * hour, startsInMin = null, participantIds = emptyList(),
    )

    private fun spotlight(all: List<SportEvent>, discoverable: List<SportEvent> = all, joined: Set<String> = emptySet(), at: Long = now) =
        homeSpotlight(all, discoverable, joined, me, at)

    @Test fun withoutARosterTheCardIsTheUrgentCallThenTheFirstListing() {
        val plain = listing("plain")
        val urgent = listing("urgent", emergency = true)
        assertEquals(listOf("urgent"), spotlight(listOf(plain, urgent)).events.map { it.id })
        assertEquals(listOf("plain"), spotlight(listOf(plain)).events.map { it.id })
        assertTrue(spotlight(emptyList()).events.isEmpty())
        assertFalse(spotlight(listOf(plain, urgent)).mine)
    }

    @Test fun theMomentARosterIsJoinedTheCardShowsIt() {
        val plain = listing("plain")
        val urgent = listing("urgent", emergency = true)
        val joinedOne = listing("joined", startsInHours = 30)
        val result = spotlight(listOf(plain, urgent, joinedOne), joined = setOf("joined"))
        assertTrue(result.mine)
        assertEquals(listOf("joined"), result.events.map { it.id })
    }

    @Test fun aJoinedListingShowsEvenWhenTheFeedFiltersHideIt() {
        val joinedElsewhere = listing("joined-elsewhere")
        val inThisCity = listing("here")
        val result = spotlight(all = listOf(inThisCity, joinedElsewhere), discoverable = listOf(inThisCity), joined = setOf("joined-elsewhere"))
        assertEquals(listOf("joined-elsewhere"), result.events.map { it.id })
    }

    @Test fun severalRostersAreShownSoonestFirst() {
        val later = listing("later", startsInHours = 48)
        val sooner = listing("sooner", startsInHours = 3)
        val middle = listing("middle", startsInHours = 20)
        val result = spotlight(listOf(later, sooner, middle), joined = setOf("later", "sooner", "middle"))
        assertEquals(listOf("sooner", "middle", "later"), result.events.map { it.id })
    }

    @Test fun finishedOrCancelledListingsDoNotCount() {
        val completed = listing("completed", status = EventStatus.COMPLETED)
        val verified = listing("verified", status = EventStatus.VERIFIED)
        val disputed = listing("disputed", status = EventStatus.DISPUTED)
        val cancelled = listing("cancelled", status = EventStatus.CANCELLED)
        val archived = listing("archived", status = EventStatus.ARCHIVED)
        val endedByTime = listing("ended", startsInHours = -3, durationMin = 90)
        val all = listOf(completed, verified, disputed, cancelled, archived, endedByTime)
        val result = spotlight(all, discoverable = emptyList(), joined = all.map { it.id }.toSet())
        assertFalse(result.mine)
        assertTrue(result.events.isEmpty())
    }

    @Test fun aListingThatIsBeingPlayedNowStillCounts() {
        val live = listing("live", startsInHours = 0, status = EventStatus.IN_PROGRESS, durationMin = 120)
        val result = spotlight(listOf(live), joined = setOf("live"), at = now + hour / 2)
        assertEquals(listOf("live"), result.events.map { it.id })
        assertTrue(result.mine)
    }

    @Test fun aListingYouHostCountsEvenWhenItsIdIsNotInTheJoinedSet() {
        val mine = listing("hosted", hostId = me)
        val other = listing("other", emergency = true)
        val result = spotlight(listOf(other, mine))
        assertTrue(result.mine)
        assertEquals(listOf("hosted"), result.events.map { it.id })
    }

    @Test fun anIdThatIsOnlyPendingOrWaitlistedIsNotARoster() {
        val urgent = listing("urgent", emergency = true)
        val result = spotlight(listOf(urgent), joined = emptySet())
        assertFalse(result.mine)
        assertEquals(listOf("urgent"), result.events.map { it.id })
    }

    @Test fun anIdWithoutAnyLoadedListingIsIgnored() {
        val plain = listing("plain")
        val result = spotlight(listOf(plain), joined = setOf("not-loaded"))
        assertFalse(result.mine)
        assertEquals(listOf("plain"), result.events.map { it.id })
    }

    @Test fun withoutAnEpochStartTheMinutesToStartDecideWhetherItIsOver() {
        val demo = listing("demo").copy(startsAtEpochMillis = null, startsInMin = 90, durationMin = 60)
        val over = listing("over").copy(startsAtEpochMillis = null, startsInMin = -120, durationMin = 60)
        val result = spotlight(listOf(demo, over), joined = setOf("demo", "over"))
        assertEquals(listOf("demo"), result.events.map { it.id })
    }

    @Test fun aClosedEventChatReplacesTheComposer() {
        assertEquals(ChatComposerState.OPEN, chatComposerState(locked = false, blocked = false, blockedByMe = false))
        assertEquals(ChatComposerState.CLOSED, chatComposerState(locked = true, blocked = false, blockedByMe = false))
        assertEquals(ChatComposerState.CLOSED, chatComposerState(locked = false, blocked = true, blockedByMe = false))
    }

    @Test fun aChatYouBlockedSaysSoAndNothingElseDoes() {
        assertEquals(ChatComposerState.BLOCKED_BY_ME, chatComposerState(locked = true, blocked = true, blockedByMe = true))
        assertEquals(ChatComposerState.OPEN, chatComposerState(locked = false, blocked = false, blockedByMe = true))
    }
}
