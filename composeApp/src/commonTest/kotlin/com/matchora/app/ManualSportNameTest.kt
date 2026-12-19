package com.matchora.app

import androidx.compose.ui.graphics.Color
import com.matchora.app.data.*
import com.matchora.app.domain.Sport
import com.matchora.app.state.*
import kotlin.test.*

/** A branch that is not in the catalog is typed by hand: the name travels with CUSTOM and is shown instead of "Özel / Diğer". */
class ManualSportNameTest {
    private fun team(sport: Sport, customSportName: String? = null) = TeamProfile(
        "team-1", "Örnek Takım", sport, "Kadıköy", "ÖT", Color(0xFFFF4D00), "me", null, listOf("me"), emptyList(),
        1000, 0, 0, 0, 0, 5f, 100, true, "Hafta sonu", customSportName = customSportName
    )
    private fun community(sports: List<Sport>, names: List<String> = emptyList()) = CommunityInfo(
        "community-1", "Örnek Topluluk", CommunityType.CLUB, "Kadıköy", 1, CommunityAccess.OPEN, "🛡️", 0, "", sports, "İstanbul",
        customSportNames = names
    )
    private fun memory(sport: Sport, customSportName: String? = null) = MatchMemoryPost(
        "memory-1", "me", "Deneme Sporcu", "DS", sport, "Örnek Salon", "Kadıköy", "İstanbul", null, "Gösteri günü",
        timeAgo = "Şimdi", likes = 0, remoteUploadId = "upload-1", customSportName = customSportName
    )
    private fun profile(vararg skills: SportSkill) = UserProfile(
        "Deneme Sporcu", "İstanbul", "Kadıköy", "", 1995, "", "", skills.toList(), emptySet(), 100, 0f, 0, 0, null, null, "", emptyList()
    )
    private fun skill(sport: Sport, customSportName: String? = null) =
        SportSkill(sport, SkillLevel.INTERMEDIATE, 1000, 0, 0, null, null, customSportName = customSportName)
    private fun draft() = PassportDraft(name = "Deniz", birthYear = (currentYear() - 24).toString())

    // ── Payloads ─────────────────────────────────────────────────────────────

    @Test fun aTeamPayloadCarriesTheTypedNameOnlyWithTheManualBranch() {
        val named = team(Sport.CUSTOM, "  Kılıç   Kalkan ").toApiPayload()
        assertEquals("CUSTOM", named.s("sport"))
        assertEquals("Kılıç Kalkan", named.s("customSportName"))
        // Released servers and catalog branches never see the field, not even as null.
        assertFalse("customSportName" in team(Sport.TENNIS, "Kılıç Kalkan").toApiPayload())
        assertFalse("customSportName" in team(Sport.CUSTOM).toApiPayload())
        assertFalse("customSportName" in team(Sport.CUSTOM, " a ").toApiPayload())
    }

    @Test fun aCommunityPayloadNamesItsMainBranchAndItsBranchList() {
        val main = community(listOf(Sport.CUSTOM, Sport.TENNIS), listOf("Matrak", "Cirit Atma")).toApiPayload()
        assertEquals("CUSTOM", main.s("sport"))
        assertEquals(listOf("CUSTOM", "TENNIS"), main.ss("sports"))
        assertEquals("Matrak", main.s("customSportName"))
        assertEquals(listOf("Matrak", "Cirit Atma"), main.ss("customSportNames"))

        // CUSTOM in the list but not the main branch: only the list is named.
        val secondary = community(listOf(Sport.TENNIS, Sport.CUSTOM), listOf("Matrak")).toApiPayload()
        assertEquals("TENNIS", secondary.s("sport"))
        assertFalse("customSportName" in secondary)
        assertEquals(listOf("Matrak"), secondary.ss("customSportNames"))

        val plain = community(listOf(Sport.TENNIS), listOf("Matrak")).toApiPayload()
        assertFalse("customSportName" in plain)
        assertFalse("customSportNames" in plain)
    }

    @Test fun aCommunityEditSendsTheNamesWithTheBranchList() {
        val edit = communityUpdatePayload("community-1", 3, "Örnek Topluluk", "Düzenlendi", CommunityAccess.APPROVAL,
            listOf(Sport.CUSTOM, Sport.PADEL), listOf("Matrak"))
        assertEquals("community-1", edit.s("communityId"))
        assertEquals(3, edit.i("expectedVersion"))
        assertEquals("APPROVAL", edit.s("access"))
        assertEquals("CUSTOM", edit.s("sport"))
        assertEquals(listOf("CUSTOM", "PADEL"), edit.ss("sports"))
        assertEquals("Matrak", edit.s("customSportName"))
        assertEquals(listOf("Matrak"), edit.ss("customSportNames"))

        // A record of a released app has CUSTOM without a name: the edit leaves the fields out and the server keeps what it has.
        val legacy = communityUpdatePayload("community-1", 3, "Örnek Topluluk", "", CommunityAccess.OPEN, listOf(Sport.CUSTOM), emptyList())
        assertFalse("customSportName" in legacy)
        assertFalse("customSportNames" in legacy)
    }

    @Test fun aVenuePayloadCarriesTheNamesOfItsManualBranch() {
        val fields = apiPayload("name" to "Örnek Salon", "sports" to listOf(Sport.FOOTBALL, Sport.CUSTOM))
        val named = fields.withCustomSportNames(listOf(Sport.FOOTBALL, Sport.CUSTOM), listOf(" Kılıç Kalkan ", "Matrak", "a"))
        assertEquals(listOf("Kılıç Kalkan", "Matrak"), named.ss("customSportNames"))
        assertEquals("Örnek Salon", named.s("name"))
        assertFalse("customSportNames" in fields.withCustomSportNames(listOf(Sport.FOOTBALL), listOf("Matrak")))
        assertFalse("customSportNames" in fields.withCustomSportNames(listOf(Sport.FOOTBALL, Sport.CUSTOM), emptyList()))
    }

    @Test fun aSharedMemoryCarriesTheTypedNameWhenItIsPublishedAndWhenItIsEdited() {
        val created = memory(Sport.CUSTOM, "Matrak").toCreatePayload("thread-1")
        assertEquals("CUSTOM", created.s("sport"))
        assertEquals("Matrak", created.s("customSportName"))
        assertEquals("thread-1", created.s("shareThreadId"))
        assertEquals("upload-1", created.s("uploadId"))
        assertFalse("customSportName" in memory(Sport.FOOTBALL, "Matrak").toCreatePayload(null))
        assertFalse("customSportName" in memory(Sport.CUSTOM).toCreatePayload(null))

        val edited = memory(Sport.CUSTOM, "Cirit Atma").toUpdatePayload("upload-2")
        assertEquals("memory-1", edited.s("memoryId"))
        assertEquals("upload-2", edited.s("uploadId"))
        assertEquals("Cirit Atma", edited.s("customSportName"))
        assertFalse("customSportName" in memory(Sport.FOOTBALL, "Cirit Atma").toUpdatePayload("upload-2"))
    }

    @Test fun aPassportPayloadCarriesTheNameOfItsManualBranch() {
        val named = profile(skill(Sport.TENNIS), skill(Sport.CUSTOM, "Matrak")).toApiPayload(4)
        assertEquals(listOf("Matrak"), named.ss("customSportNames"))
        assertEquals(listOf("TENNIS", "CUSTOM"), named.a("skills").map { it.s("sport") })
        assertFalse("customSportNames" in profile(skill(Sport.TENNIS)).toApiPayload(4))
        assertFalse("customSportNames" in profile(skill(Sport.CUSTOM)).toApiPayload(4))
    }

    @Test fun theFirstPassportCarriesTheTypedName() {
        val typed = draft().copy(sport = Sport.CUSTOM, customSportName = " Matrak ", position = positionsForSport(Sport.CUSTOM).first())
        assertEquals("Matrak", typed.toProfile().skills.single().customSportName)
        assertEquals(listOf("Matrak"), typed.toProfile().toApiPayload(0).ss("customSportNames"))
        // A name left over from an earlier pick does not follow a catalog branch.
        assertNull(draft().copy(customSportName = "Matrak").toProfile().skills.single().customSportName)
    }

    // ── What the server sends back ───────────────────────────────────────────

    @Test fun serverRecordsShowTheTypedNameInsteadOfTheManualLabel() {
        val data = BackendSnapshot(apiPayload(
            "userId" to "user-test",
            "profile" to mapOf("name" to "Deneme Sporcu", "customSportNames" to listOf("Matrak"),
                "skills" to listOf(mapOf("sport" to "TENNIS"), mapOf("sport" to "CUSTOM", "customSportName" to "Matrak"))),
            "players" to listOf(mapOf("id" to "player-1", "name" to "Deneme Oyuncu", "customSportNames" to listOf("Cirit Atma"),
                "skills" to listOf(mapOf("sport" to "CUSTOM", "customSportName" to "Cirit Atma", "rating" to 1100)))),
            "teams" to listOf(mapOf("id" to "team-1", "sport" to "CUSTOM", "customSportName" to "Kılıç Kalkan")),
            "communities" to listOf(mapOf("id" to "community-1", "sport" to "CUSTOM", "sports" to listOf("CUSTOM", "TENNIS"),
                "customSportName" to "Matrak", "customSportNames" to listOf("Matrak", "Cirit Atma"))),
            "venues" to listOf(mapOf("id" to "venue-1", "sports" to listOf("FOOTBALL", "CUSTOM"), "customSportNames" to listOf("Kılıç Kalkan"))),
            "memories" to listOf(mapOf("id" to "memory-1", "sport" to "CUSTOM", "customSportName" to "Matrak")),
            "threads" to listOf(mapOf("id" to "thread-1", "messages" to listOf(
                mapOf("id" to "message-1", "uploadId" to "upload-1", "memoryMeta" to mapOf("id" to "memory-1", "sport" to "CUSTOM", "customSportName" to "Matrak"))
            )))
        ))
        assertEquals(listOf("Tenis", "Matrak"), data.profile?.skills?.map { it.displaySportLabel }, "profile")
        assertEquals("Cirit Atma", data.players.single().customSportName, "player")
        assertEquals("Kılıç Kalkan", data.teams.single().displaySportLabel, "team")
        assertEquals(listOf("Matrak", "Cirit Atma", "Tenis"), data.communities.single().sportBadges.map { it.label }, "community")
        assertEquals(listOf("Futbol", "Kılıç Kalkan"), data.venues.single().sportBadges.map { it.label }, "venue")
        assertEquals("Matrak", data.memories.single().customSportName, "memory")
        assertEquals("Matrak", data.threads.single().messages.single().attachedMemory?.customSportName, "chat memory")
    }

    @Test fun aNameSentInOnlyOneOfTheTwoFormsIsStillShown() {
        val data = BackendSnapshot(apiPayload(
            "userId" to "user-test",
            // The passport list without the per-skill copy, and a community with the single field only.
            "profile" to mapOf("name" to "Deneme Sporcu", "customSportNames" to listOf("Matrak"), "skills" to listOf(mapOf("sport" to "CUSTOM"))),
            "players" to listOf(mapOf("id" to "player-1", "name" to "Deneme Oyuncu", "skills" to listOf(mapOf("sport" to "CUSTOM", "customSportName" to "Cirit Atma")))),
            "communities" to listOf(mapOf("id" to "community-1", "sport" to "CUSTOM", "customSportName" to "Matrak"))
        ))
        assertEquals("Matrak", data.profile?.skills?.single()?.displaySportLabel)
        assertEquals("Cirit Atma", data.players.single().customSportName)
        assertEquals(listOf("Matrak"), data.communities.single().sportBadges.map { it.label })
    }

    @Test fun recordsOfReleasedAppsKeepTheManualLabel() {
        val data = BackendSnapshot(apiPayload(
            "userId" to "user-test",
            "profile" to mapOf("name" to "Deneme Sporcu", "skills" to listOf(mapOf("sport" to "CUSTOM"))),
            "players" to listOf(mapOf("id" to "player-1", "name" to "Deneme Oyuncu", "skills" to listOf(mapOf("sport" to "CUSTOM")))),
            "teams" to listOf(mapOf("id" to "team-1", "sport" to "CUSTOM"), mapOf("id" to "team-2", "sport" to "TENNIS", "customSportName" to "Yok sayılır")),
            "communities" to listOf(mapOf("id" to "community-1", "sport" to "CUSTOM", "sports" to listOf("CUSTOM"))),
            "venues" to listOf(mapOf("id" to "venue-1", "sports" to listOf("CUSTOM"))),
            "memories" to listOf(mapOf("id" to "memory-1", "sport" to "CUSTOM"))
        ))
        assertEquals("Özel / Diğer", data.profile?.skills?.single()?.displaySportLabel)
        assertNull(data.players.single().customSportName)
        assertEquals(listOf("Özel / Diğer", "Tenis"), data.teams.map { it.displaySportLabel })
        assertEquals(listOf(SportBadge(Sport.CUSTOM, "Özel / Diğer")), data.communities.single().sportBadges)
        assertEquals(listOf("Özel / Diğer"), data.venues.single().sportBadges.map { it.label })
        assertNull(data.memories.single().customSportName)
    }

    // ── Showing a branch ─────────────────────────────────────────────────────

    @Test fun aTypedNameReplacesTheLabelOfTheManualBranchOnly() {
        assertEquals("Matrak", sportDisplayLabel(Sport.CUSTOM, " Matrak "))
        assertEquals("Özel / Diğer", sportDisplayLabel(Sport.CUSTOM, null))
        assertEquals("Özel / Diğer", sportDisplayLabel(Sport.CUSTOM, "  "))
        assertEquals("Tenis", sportDisplayLabel(Sport.TENNIS, "Matrak"))
        assertEquals("Matrak", typedSportName(Sport.CUSTOM, "Matrak"))
        assertNull(typedSportName(Sport.TENNIS, "Matrak"))
        assertNull(typedSportName(null, "Matrak"))
    }

    @Test fun aBranchListShowsTheManualBranchOncePerTypedName() {
        val badges = sportBadges(listOf(Sport.TENNIS, Sport.CUSTOM, Sport.CHESS), listOf("Matrak", " ", "Cirit Atma"))
        assertEquals(listOf("Tenis", "Matrak", "Cirit Atma", "Satranç"), badges.map { it.label })
        assertEquals(listOf(false, true, true, false), badges.map { it.typed })
        assertEquals(listOf("🎾", "✨", "✨", "♟️"), badges.map { it.emoji })
        // Names without the manual branch are not shown.
        assertEquals(listOf("Tenis"), sportBadges(listOf(Sport.TENNIS), listOf("Matrak")).map { it.label })
    }

    // ── Forms ────────────────────────────────────────────────────────────────

    @Test fun aManualBranchWithoutAUsableNameIsRejectedInTheForm() {
        for (name in listOf(null, "", "   ", "a", "x".repeat(61)))
            assertEquals(MANUAL_SPORT_NAME_REQUIRED, manualSportNameError(Sport.CUSTOM, name), "name: $name")
        assertNull(manualSportNameError(Sport.CUSTOM, "Matrak"))
        assertNull(manualSportNameError(Sport.TENNIS, ""))

        assertEquals(MANUAL_SPORT_NAME_REQUIRED, manualSportNamesError(listOf(Sport.TENNIS, Sport.CUSTOM), emptyList()))
        assertEquals(MANUAL_SPORT_NAME_REQUIRED, manualSportNamesError(listOf(Sport.CUSTOM), listOf(" ", "a")))
        assertNull(manualSportNamesError(listOf(Sport.TENNIS, Sport.CUSTOM), listOf("Matrak")))
        assertNull(manualSportNamesError(listOf(Sport.TENNIS), emptyList()))
    }

    @Test fun theFirstPassportRejectsTheManualBranchWithoutAName() {
        assertNull(draft().sportError())
        assertEquals(MANUAL_SPORT_NAME_REQUIRED, draft().copy(sport = Sport.CUSTOM).sportError())
        assertEquals(MANUAL_SPORT_NAME_REQUIRED, draft().copy(sport = Sport.CUSTOM, customSportName = " ").sportError())
        assertNull(draft().copy(sport = Sport.CUSTOM, customSportName = "Matrak").sportError())
    }

    @Test fun typedNamesAreAddedOnceAndStopAtFive() {
        assertEquals(listOf("Matrak"), addManualSportName(emptyList(), "  Matrak "))
        assertEquals(listOf("Matrak", "Cirit Atma"), addManualSportName(listOf("Matrak"), "Cirit Atma"))
        assertEquals(listOf("Cirit Atma", "Matrak"), addManualSportName(listOf("Matrak"), "Cirit Atma", first = true))
        // The same name again changes nothing, whatever its case or spacing.
        assertEquals(listOf("Matrak", "Cirit Atma"), addManualSportName(listOf("Matrak", "Cirit Atma"), "cirit  atma"))
        assertNull(addManualSportName(listOf("Matrak"), "a"))
        val full = listOf("Bir Oyun", "İki Oyun", "Üç Oyun", "Dört Oyun", "Beş Oyun")
        assertEquals(MANUAL_SPORT_NAMES_MAX, full.size)
        assertNull(addManualSportName(full, "Altı Oyun"))
        assertEquals(full, addManualSportName(full, "üç oyun"))
    }
}
