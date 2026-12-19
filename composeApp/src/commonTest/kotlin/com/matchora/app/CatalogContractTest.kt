package com.matchora.app

import com.matchora.app.data.*
import com.matchora.app.domain.Sport
import com.matchora.app.state.sportFromWire
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlin.test.*

/** What the 1.6 app promises the server: it announces catalog 2 and never shows an unknown branch as football. */
class CatalogContractTest {
    private class MemorySession(var value: String? = null) : SessionPersistence {
        override fun read() = value
        override fun write(value: String?) { this.value = value }
    }
    private class Disk : PendingSendStorage {
        val files = mutableMapOf<String, String>()
        override fun read(owner: String) = files[owner]
        override fun write(owner: String, value: String?) { if (value == null) files.remove(owner) else files[owner] = value }
    }
    private fun response(status: Int, data: JsonObject) = ApiHttpResponse(status, data.toString().encodeToByteArray())
    private val session = apiPayload("accessToken" to "access-test", "refreshToken" to "refresh-test", "userId" to "user-test")
    private val unknown = "SPORT_FROM_A_LATER_CATALOG"

    // ── Unknown codes ────────────────────────────────────────────────────────

    @Test fun aCodeThisBuildDoesNotKnowBecomesTheManualBranch() {
        assertEquals(Sport.CUSTOM, sportFromWire(unknown))
        assertEquals(Sport.CUSTOM, sportFromWire("football"))
    }

    @Test fun everyKnownCodeMapsToItself() {
        Sport.entries.forEach { assertEquals(it, sportFromWire(it.name)) }
        assertEquals("ESPORTS_DOTA2", sportFromWire("ESPORTS_DOTA2").name)
    }

    @Test fun aRecordWithoutASportFieldKeepsTheDefaultOfTheLiveApps() {
        assertEquals(Sport.FOOTBALL, sportFromWire(""))
        val plainChatPhoto = mapOf("id" to "message-1", "uploadId" to "upload-1")
        val data = BackendSnapshot(apiPayload("userId" to "user-test", "threads" to listOf(mapOf("id" to "thread-1", "messages" to listOf(plainChatPhoto)))))
        assertEquals(Sport.FOOTBALL, data.threads.single().messages.single().attachedMemory?.sport)
    }

    @Test fun serverRecordsWithAnUnknownSportAreShownAsTheManualBranch() {
        val data = BackendSnapshot(apiPayload(
            "userId" to "user-test",
            "profile" to mapOf("name" to "Deneme Sporcu", "skills" to listOf(mapOf("sport" to unknown))),
            "players" to listOf(mapOf("id" to "player-1", "name" to "Deneme Oyuncu", "skills" to listOf(mapOf("sport" to unknown, "rating" to 1100)))),
            "events" to listOf(mapOf("id" to "event-1", "sport" to unknown)),
            "teams" to listOf(mapOf("id" to "team-1", "sport" to unknown)),
            "tournaments" to listOf(mapOf("id" to "tournament-1", "sport" to unknown)),
            "communities" to listOf(mapOf("id" to "community-1", "sport" to unknown)),
            "memories" to listOf(mapOf("id" to "memory-1", "sport" to unknown)),
            "matchHistory" to listOf(mapOf("id" to "match-1", "sport" to unknown)),
            "rankings" to listOf(mapOf("sport" to unknown, "userId" to "player-1")),
            "threads" to listOf(mapOf("id" to "thread-1", "messages" to listOf(
                mapOf("id" to "message-1", "uploadId" to "upload-1", "memoryMeta" to mapOf("id" to "memory-1", "sport" to unknown))
            )))
        ))
        assertEquals(Sport.CUSTOM, data.profile?.skills?.single()?.sport, "profile")
        assertEquals(listOf(Sport.CUSTOM), data.players.single().sports, "player")
        assertEquals(mapOf(Sport.CUSTOM to 1100), data.players.single().sportRatings, "player ratings")
        assertEquals(Sport.CUSTOM, data.events.single().sport, "event")
        assertEquals(Sport.CUSTOM, data.teams.single().sport, "team")
        assertEquals(Sport.CUSTOM, data.tournaments.single().sport, "tournament")
        assertEquals(listOf(Sport.CUSTOM), data.communities.single().sports, "community")
        assertEquals(Sport.CUSTOM, data.memories.single().sport, "memory")
        assertEquals(Sport.CUSTOM, data.history.single().sport, "match history")
        assertEquals(Sport.CUSTOM, data.rankings.single().sport, "ranking")
        assertEquals(Sport.CUSTOM, data.threads.single().messages.single().attachedMemory?.sport, "chat memory")
    }

    @Test fun sportListsKeepKnownCodesAndFoldUnknownOnesIntoOneManualBranch() {
        val sports = listOf(unknown, "PADEL", "ANOTHER_UNKNOWN_CODE", "ESPORTS_DOTA2")
        val data = BackendSnapshot(apiPayload(
            "userId" to "user-test",
            "communities" to listOf(mapOf("id" to "community-1", "sport" to "PADEL", "sports" to sports)),
            "venues" to listOf(mapOf("id" to "venue-1", "sports" to sports))
        ))
        val expected = listOf(Sport.CUSTOM, Sport.PADEL, Sport.valueOf("ESPORTS_DOTA2"))
        assertEquals(expected, data.communities.single().sports)
        assertEquals(expected, data.venues.single().sports)
    }

    // ── Catalog header ───────────────────────────────────────────────────────

    private fun assertAnnouncesCatalog(requests: List<ApiHttpRequest>) {
        assertTrue(requests.isNotEmpty())
        requests.forEach { assertEquals("2", it.headers["X-Matchora-Catalog"], "${it.method} ${it.url}") }
    }

    @Test fun signInBootstrapCommandsAndPublicConfigurationAnnounceTheCatalog() = runBlocking<Unit> {
        val requests = mutableListOf<ApiHttpRequest>()
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            requests += request
            when {
                request.url.endsWith("/auth/dev") -> response(200, session)
                request.url.contains("/commands/") -> response(200, apiPayload("result" to mapOf("id" to "new"), "snapshot" to mapOf("userId" to "user-test")))
                else -> response(200, apiPayload("userId" to "user-test"))
            }
        }, persistence = MemorySession())
        repository.developmentLogin()
        repository.reload()
        repository.command("event.create", apiPayload(), "create-key")
        assertEquals(setOf("auth/dev", "bootstrap", "config", "commands/event.create"),
            requests.map { it.url.substringAfter("/v1/").substringBefore('?') }.toSet())
        assertAnnouncesCatalog(requests)
    }

    @Test fun theRefreshCallAndTheRetriedRequestAnnounceTheCatalog() = runBlocking<Unit> {
        val requests = mutableListOf<ApiHttpRequest>()
        var rejected = false
        val repository = BackendRepository("https://api.example.invalid", "production", transport = { request ->
            requests += request
            when {
                request.url.endsWith("/refresh") -> response(200, apiPayload("accessToken" to "rotated-access", "refreshToken" to "rotated-refresh", "userId" to "user-test"))
                request.url.endsWith("/bootstrap") && !rejected -> { rejected = true; response(401, apiPayload("error" to mapOf("code" to "SESSION_EXPIRED", "message" to "Süre doldu"))) }
                else -> response(200, apiPayload("userId" to "user-test"))
            }
        }, persistence = MemorySession(session.toString()))
        repository.reload()
        assertEquals(1, requests.count { it.url.endsWith("/refresh") })
        assertEquals(2, requests.count { it.url.endsWith("/bootstrap") })
        assertAnnouncesCatalog(requests)
    }

    @Test fun mediaUploadAndDownloadAnnounceTheCatalog() = runBlocking<Unit> {
        val disk = Disk()
        PendingSendQueue(disk).add("user-test", "chat.send", apiPayload("threadId" to "thread"), "aW1hZ2U=")
        val requests = mutableListOf<ApiHttpRequest>()
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            requests += request
            when {
                request.url.endsWith("/media") -> response(200, apiPayload("id" to "upload-1"))
                request.url.contains("/media/") -> ApiHttpResponse(404, ByteArray(0))
                else -> response(200, apiPayload("result" to mapOf("id" to "message-1"), "snapshot" to mapOf("userId" to "user-test")))
            }
        }, persistence = MemorySession(session.toString()), pendingSendStorage = disk)
        repository.processPendingSends()
        assertFailsWith<BackendFailure> { repository.photo("00000000-0000-0000-0000-000000000000") }
        assertEquals(1, requests.count { it.method == "POST" && it.url.endsWith("/v1/media") })
        assertEquals(1, requests.count { it.method == "GET" && it.url.contains("/v1/media/") })
        assertAnnouncesCatalog(requests)
    }

    @Test fun theRealtimeConnectionAnnouncesTheCatalog() = runBlocking<Unit> {
        val opened = CompletableDeferred<Pair<String, Map<String, String>>>()
        val repository = BackendRepository("https://api.example.invalid", "local",
            transport = { response(200, apiPayload("userId" to "user-test")) },
            persistence = MemorySession(session.toString()),
            realtime = { url, headers, _ -> opened.complete(url to headers); awaitCancellation() })
        val connection = launch { repository.runRealtime() }
        val (url, headers) = withTimeout(5_000) { opened.await() }
        connection.cancelAndJoin()
        assertTrue(url.endsWith("/v1/realtime"), url)
        assertEquals("2", headers["X-Matchora-Catalog"])
        assertEquals("Bearer access-test", headers["Authorization"])
    }
}
