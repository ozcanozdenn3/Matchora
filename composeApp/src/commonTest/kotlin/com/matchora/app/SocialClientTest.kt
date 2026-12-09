package com.matchora.app

import com.matchora.app.data.*
import com.matchora.app.state.*
import com.matchora.app.ui.components.*
import com.matchora.app.ui.screens.formatPassportAvailability
import com.matchora.app.ui.screens.passportTraitItems
import com.matchora.app.ui.screens.resolveChatParticipantPlayer
import com.matchora.app.ui.screens.resolvePassportDisplayState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*

class SocialClientTest {
    private class MemorySession : SessionPersistence {
        var value: String? = null
        override fun read() = value
        override fun write(value: String?) { this.value = value }
    }
    private fun response(value: JsonObject) = ApiHttpResponse(200, value.toString().encodeToByteArray())
    private val threadId = "12345678-1234-1234-1234-123456789012"
    private fun message(id: String, sequence: Int) = mapOf("id" to id, "sequence" to sequence, "createdAt" to 1, "text" to id)
    private fun snapshot(revision: String) = apiPayload("threads" to listOf(mapOf("id" to threadId, "historyRevision" to revision, "messages" to listOf(message("latest", 3)), "nextMessageCursor" to "older")))

    @Test fun changedHistoryRevisionDropsPreviouslyLoadedDeletedContent() = runBlocking {
        var revision = "0:1"
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            response(when {
                request.url.endsWith("/config") -> apiPayload()
                request.url.contains("/messages?") -> apiPayload("items" to listOf(message("deleted-private", 1), message("older", 2)))
                else -> snapshot(revision)
            })
        }, persistence = MemorySession())
        repository.start(); repository.loadOlderMessages(threadId)
        assertEquals(listOf("deleted-private", "older", "latest"), repository.snapshots.value!!.a("threads").single().a("messages").map { it.s("id") })
        revision = "1:1"; repository.reload()
        assertEquals(listOf("latest"), repository.snapshots.value!!.a("threads").single().a("messages").map { it.s("id") })
    }

    @Test fun switchingAccountsDoesNotInheritAnotherMembersCachedHistoryOrFeed() = runBlocking {
        var account = "first"
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            response(when {
                request.url.endsWith("/auth/dev") -> apiPayload("userId" to account, "accessToken" to account)
                request.url.contains("/messages?") -> apiPayload("items" to listOf(message("first-only", 1)))
                request.url.contains("/memories?") -> apiPayload("items" to listOf(mapOf("id" to "first-pending")))
                else -> snapshot("0:1")
            })
        }, persistence = MemorySession())
        repository.developmentLogin(); repository.loadOlderMessages(threadId)
        repository.selectMemoryFeed("mine", "İstanbul", "Kadıköy", null, null, "seed")
        account = "second"; repository.developmentLogin()
        assertNull(repository.memoryFeed.value)
        assertEquals(listOf("latest"), repository.snapshots.value!!.a("threads").single().a("messages").map { it.s("id") })
    }

    @Test fun feedPagesAreDeduplicatedRevalidatedAfterBlockingAndFiltersAreEncoded() = runBlocking {
        var blocked = false
        val urls = mutableListOf<String>()
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            urls += request.url
            response(when {
                request.url.contains("/commands/") -> { blocked = true; apiPayload("result" to mapOf("blocked" to true), "snapshot" to emptyMap<String, String>()) }
                request.url.contains("after=") -> apiPayload("items" to if (blocked) emptyList() else listOf(mapOf("id" to "first"), mapOf("id" to "second")))
                else -> apiPayload("items" to listOf(mapOf("id" to "first")), "nextCursor" to "private+cursor")
            })
        }, persistence = MemorySession())
        repository.selectMemoryFeed("nearby", "İstanbul", "Kadıköy & Moda", 41.0, 29.0, "seed")
        repository.loadMoreMemories()
        assertEquals(listOf("first", "second"), repository.memoryFeed.value!!.a("items").map { it.s("id") })
        assertTrue(urls.first().contains("district=Kad%C4%B1k%C3%B6y%20%26%20Moda"))
        assertTrue(urls.last().contains("after=private%2Bcursor"))
        repository.command("user.block", apiPayload("userId" to "peer", "blocked" to true), "block-once")
        assertEquals(listOf("first"), repository.memoryFeed.value!!.a("items").map { it.s("id") })
    }

    @Test fun notificationCategoryWinsOverPriorityAndTextHeuristics() {
        val notification = AppNotification(id = "n", priority = NotifPriority.P0, emoji = "", title = "Token başvurusu", body = "", timeAgo = "Şimdi", category = "teams")
        assertTrue(notification.matchesFilter(NotifFilterCategory.SQUADS))
        assertFalse(notification.matchesFilter(NotifFilterCategory.WALLET))
    }
    @Test fun leavingWaitlistNeverAcceptsAnOfferAndVerifiedHistoryPreservesTheActualOutcome() {
        val snapshot = BackendSnapshot(apiPayload("userId" to "me", "waitlist" to listOf(mapOf("event_id" to "event", "status" to "offered")),
            "matchHistory" to listOf(mapOf("id" to "played", "sport" to "TENNIS", "title" to "Kort maçı", "date" to "8 Kas", "score" to "2 – 1", "won" to true, "verified" to true, "mode" to "COMPETITIVE", "mmrDelta" to 12)),
            "reliabilityHistory" to listOf(mapOf("reason" to "Doğrulanmış katılım", "delta" to 2, "date" to "8 Kas", "detail" to "Kort maçı"))))
        assertEquals("leave", snapshot.waitlistAction("event"))
        assertEquals("join", snapshot.waitlistAction("other-event"))
        assertEquals(true, snapshot.history.single().won)
        assertEquals("8 Kas", snapshot.reliabilityHistory.single().time)
    }

    @Test fun guestPassportShowsTheRealEmptyProfileOnTheLiveBackendAndASampleOnlyInDemoMode() {
        val guest = UserProfile("Misafir Sporcu", "Ankara", "Çankaya", "", 2000, "", "", emptyList(), emptySet(), 100, 0f, 0, 0, null, null, "", emptyList())
        val live = resolvePassportDisplayState(
            user = guest, isLoggedIn = false, liveMode = true,
            historyOverride = emptyList(), reliabilityOverride = emptyList(), badgesOverride = emptyList(), missionsOverride = emptyList()
        )
        assertEquals("Misafir Sporcu", live.effectiveUser.name)
        assertTrue(live.effectiveUser.skills.isEmpty())
        assertTrue(live.history.isEmpty())
        assertTrue(live.reliabilityRecords.isEmpty())
        assertTrue(live.badges.isEmpty())
        assertTrue(live.allMissions.isEmpty())
        val state = resolvePassportDisplayState(
            user = guest, isLoggedIn = false, liveMode = false,
            historyOverride = emptyList(), reliabilityOverride = emptyList(), badgesOverride = emptyList(), missionsOverride = emptyList()
        )
        assertEquals("Deniz Yılmaz", state.effectiveUser.name)
        assertEquals("Ankara", state.effectiveUser.city)
        assertEquals("Çankaya", state.effectiveUser.area)
        assertEquals("Sol ayak · Sağ el", state.effectiveUser.dominantSide)
        assertTrue(state.effectiveUser.bio.isNotBlank())
        assertTrue(state.effectiveUser.availability.isNotEmpty())
        assertEquals(DemoData.me.skills, state.effectiveUser.skills)
        assertEquals(DemoData.history, state.history)
        assertEquals(DemoData.reliabilityRecords, state.reliabilityRecords)
        assertEquals(DemoData.badges, state.badges)
        assertEquals(DemoData.missions, state.allMissions)
        assertTrue(guest.skills.isEmpty())
        assertEquals(0, guest.verifiedMatches)
    }

    @Test fun guestPreviewNeverDisplaysThePreviousAccountsContactDetailsOrPhoto() {
        val previousUser = DemoData.me.copy(name = "Özel Hesap", phone = "+905551112233", email = "private@example.test", bio = "Özel açıklama")
        for (liveMode in listOf(true, false)) {
            val state = resolvePassportDisplayState(previousUser, false, liveMode, null, null, null, null)
            assertEquals("", state.effectiveUser.phone)
            assertEquals("", state.effectiveUser.email)
            assertNull(state.effectiveUser.avatar)
            assertEquals("Özel Hesap", previousUser.name)
        }
        val demo = resolvePassportDisplayState(previousUser, false, false, null, null, null, null)
        assertEquals("Deniz Yılmaz", demo.effectiveUser.name)
        assertNotEquals(previousUser.bio, demo.effectiveUser.bio)
    }

    @Test fun signedInPassportKeepsRealProfileAndEmptyBackendResultsInsteadOfTheGuestSample() {
        val actual = DemoData.me.copy(name = "Gerçek Sporcu", dominantSide = "Sağ ayak · Sol el", bio = "Benim açıklamam")
        val state = resolvePassportDisplayState(actual, true, true, emptyList(), emptyList(), emptyList(), emptyList())
        assertSame(actual, state.effectiveUser)
        assertTrue(state.history.isEmpty())
        assertTrue(state.badges.isEmpty())
        assertTrue(state.allMissions.isEmpty())
        assertTrue(state.reliabilityRecords.isEmpty())
        val unloaded = resolvePassportDisplayState(actual, true, true, null, null, null, null)
        assertTrue(unloaded.history.isEmpty())
        assertTrue(unloaded.badges.isEmpty())
        assertTrue(unloaded.allMissions.isEmpty())
    }

    @Test fun duplicateNamesInGroupChatsResolveOnlyTheClickedSenderIdentity() {
        val first = DemoData.players.first().copy(id = "first", name = "Aynı İsim")
        val second = first.copy(id = "second", rating = 1700)
        val selected = resolveChatParticipantPlayer("Aynı İsim", null, true, listOf(first, second), "second", "")
        assertEquals("second", selected.id)
        assertEquals(1700, selected.rating)
        val uncached = resolveChatParticipantPlayer("Aynı İsim", null, true, listOf(first), "not-cached", "")
        assertEquals("not-cached", uncached.id)
        assertFalse(uncached.profileAvailable)
    }

    @Test fun liveChatParticipantResolutionAvoidsStaticDemoStatsAndUsesRealIds() {
        val demoPeerName = DemoData.players.first().name
        val uncached = resolveChatParticipantPlayer(
            name = demoPeerName,
            threadId = "thread-1",
            backendMode = true,
            livePlayers = emptyList(),
            directOtherUserId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            fallbackArea = "Çankaya"
        )
        assertEquals("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", uncached.id)
        assertEquals(0, uncached.verifiedMatches)
        assertEquals(false, uncached.reliabilityVisible)
        assertEquals(false, uncached.verified)
        assertEquals("", uncached.bio)

        val livePlayer = uncached.copy(verifiedMatches = 19, reliability = 97, rating = 1520, verified = true, bio = "Canlı profil")
        val resolved = resolveChatParticipantPlayer(
            name = demoPeerName,
            threadId = "thread-1",
            backendMode = true,
            livePlayers = listOf(livePlayer),
            directOtherUserId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            fallbackArea = "Çankaya"
        )
        assertEquals(1520, resolved.rating)
        assertEquals("Canlı profil", resolved.bio)
    }

    @Test fun liveMemoryFeedPaginationMergesAdditionalPagesCleanly() = runBlocking {
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            response(when {
                request.url.contains("after=page-2") -> apiPayload(
                    "items" to (25..30).map { idx -> mapOf("id" to "mem-$idx", "authorId" to "u1", "authorName" to "Sporcu", "sport" to "FOOTBALL", "venue" to "Saha", "area" to "Kadıköy", "city" to "İstanbul", "caption" to "Kare $idx") },
                    "nextCursor" to null
                )
                else -> apiPayload(
                    "items" to (1..24).map { idx -> mapOf("id" to "mem-$idx", "authorId" to "u1", "authorName" to "Sporcu", "sport" to "FOOTBALL", "venue" to "Saha", "area" to "Kadıköy", "city" to "İstanbul", "caption" to "Kare $idx") },
                    "nextCursor" to "page-2"
                )
            })
        }, persistence = MemorySession())
        repository.selectMemoryFeed("nearby", "İstanbul", "Kadıköy", null, null, "seed")
        assertEquals(24, repository.memoryFeed.value!!.a("items").size)
        assertEquals("page-2", repository.memoryFeed.value!!.s("nextCursor"))
        repository.loadMoreMemories()
        assertEquals(30, repository.memoryFeed.value!!.a("items").size)
        assertEquals("", repository.memoryFeed.value!!.s("nextCursor"))
    }

    @Test fun signedInPassportTraitsAndAvailabilityMatchThePreviewStyling() {
        val profile = DemoData.me.copy(
            dominantSide = "Sol ayak · Sağ el",
            campus = "İTÜ",
            company = "Acıbadem",
            jerseyNumber = null,
            availability = listOf(
                "Pzt 19:00–23:00",
                "Sal 19:00–23:00",
                "Çar 19:00–23:00",
                "Per 19:00–23:00",
                "Cum 19:00–23:00",
                "Cmt 09:00–13:00"
            )
        )
        val traits = passportTraitItems(profile)
        assertEquals(listOf("Sol ayak", "Sağ el", "İTÜ", "Acıbadem"), traits.map { it.second })
        assertNotEquals(traits[0].first, traits[1].first)
        assertEquals("PassportFoot", traits[0].first.name)
        assertTrue(traits[1].first.name.contains("BackHand"))
        assertEquals("Hafta içi 19:00–23:00 · Cumartesi 09:00–13:00", formatPassportAvailability(profile.availability))
        assertEquals("Her gün 19:00–23:00", formatPassportAvailability(passportDays.map { "$it 19:00–23:00" }))
        assertEquals("Hafta sonu 10:00–14:00", formatPassportAvailability(listOf("Cmt 10:00–14:00", "Paz 10:00–14:00")))
        assertEquals("Pazartesi 20:00–22:00 · Sal, Çar 19:00–21:00", formatPassportAvailability(listOf("Pzt 20:00–22:00", "Sal 19:00–21:00", "Çar 19:00–21:00")))
    }
}
