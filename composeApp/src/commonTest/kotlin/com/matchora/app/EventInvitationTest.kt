package com.matchora.app

import com.matchora.app.ui.components.*
import com.matchora.app.state.DemoData
import com.matchora.app.data.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class EventInvitationTest {
    private val id = "df52123a-9e7b-4aa0-8143-5c819cbbbd36"
    @Test fun sharedIdAndDeepLinkResolveToTheSamePermanentId() {
        assertEquals(id, eventInvitationId("  ${id.uppercase()}  "))
        assertEquals(id, eventInvitationId("matchora://event/$id?source=share#invite"))
        assertNull(eventInvitationId("../../account"))
        assertNull(eventInvitationId("https://attacker.invalid/$id"))
        assertNull(eventInvitationId("-".repeat(36)))
        assertNull(eventInvitationId("ev_ad_1"))
        assertEquals("ev_ad_1", eventInvitationId("ev_ad_1", preview = true))
    }
    @Test fun bothNativeShareSheetsUseAnExplicitIdAndRadarInstructions() {
        val event = DemoData.events.first().copy(id = id)
        val text = eventInvitationText(event)
        assertTrue(text.contains("İlan ID: $id"))
        assertTrue(text.contains("Spor radarı → ID ile bul"))
        assertTrue(text.contains("matchora://event/$id"))
    }
    @Test fun onlyTheOrganizersShareCarriesThePrivateInvitationCode() {
        val event = DemoData.events.first().copy(id = id)
        assertTrue(eventInvitationText(event).contains("Davet Kodu: #ILN-BBBD36\n"))
        assertTrue(eventInvitationText(event).endsWith("matchora://event/$id"))
        val hosted = eventInvitationText(event.copy(inviteCode = "a1b2c3d4"))
        assertTrue(hosted.contains("Davet Kodu: #ILN-BBBD36-A1B2C3D4\n"))
        assertTrue(hosted.endsWith("matchora://event/$id?invite=A1B2C3D4"))
    }
    @Test fun pastedCodeAndLinkSplitIntoLookupAndPrivateParts() {
        assertEquals("A1B2C3D4", eventInviteSecret(" #ILN-bbbd36-a1b2c3d4 "))
        assertEquals("ILN-bbbd36", eventLookupCode(" #ILN-bbbd36-a1b2c3d4 "))
        assertEquals("A1B2C3D4", eventInviteSecret("matchora://event/$id?invite=a1b2c3d4"))
        assertNull(eventInviteSecret("#ILN-BBBD36"))
        assertNull(eventInviteSecret(id))
        assertNull(eventInviteSecret("#ILN-BBBD36-ZZZZZZZZ"))
        assertEquals("ILN-BBBD36", eventLookupCode("#ILN-BBBD36"))
        assertEquals(id, eventLookupCode(id))
        // The code typed into "ID ile bul" survives the input check untouched.
        assertEquals("ILN-BBBD36-A1B2C3D4", eventInvitationId("#ILN-BBBD36-A1B2C3D4", preview = true))
    }
    @Test fun eventLinksKeepTheirInvitationCodeAndOtherLinksNeverCarryOne() {
        DeviceEventBridge.consumeNavigation()
        DeviceEventBridge.openUrl("matchora://event/$id?invite=a1b2c3d4")
        assertEquals(PendingNavigation("EVENT", id, inviteCode = "A1B2C3D4"), DeviceEventBridge.navigation.value)
        DeviceEventBridge.openUrl("matchora://event/$id")
        assertEquals(PendingNavigation("EVENT", id), DeviceEventBridge.navigation.value)
        DeviceEventBridge.openUrl("matchora://team/$id?invite=a1b2c3d4")
        assertEquals(PendingNavigation("TEAM", id), DeviceEventBridge.navigation.value)
        DeviceEventBridge.consumeNavigation()
    }
    @Test fun invitationCodeIsSentToTheServerOnlyWhenWellFormed() = runBlocking {
        val requests = mutableListOf<String>()
        val storage = object : SessionPersistence { override fun read(): String? = null; override fun write(value: String?) {} }
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            requests += request.url
            ApiHttpResponse(200, apiPayload("id" to id, "inviteValid" to true).toString().encodeToByteArray())
        }, persistence = storage)
        assertTrue(repository.eventDetails("ILN-bbbd36", "A1B2C3D4").b("inviteValid"))
        assertTrue(requests.last().endsWith("/v1/events/ILN-bbbd36?invite=A1B2C3D4"))
        repository.eventDetails(id, "not a code&x=1")
        assertTrue(requests.last().endsWith("/v1/events/$id"))
    }
    @Test fun invitationLookupIsIndependentOfTheSelectedBrowseCity() = runBlocking {
        val requests = mutableListOf<String>()
        val storage = object : SessionPersistence { override fun read(): String? = null; override fun write(value: String?) {} }
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            requests += request.url
            ApiHttpResponse(200, apiPayload("id" to id, "city" to "Ankara").toString().encodeToByteArray())
        }, persistence = storage)
        repository.setBrowseCity("İstanbul")
        assertEquals("Ankara", repository.eventDetails(id).s("city"))
        assertTrue(requests.last().contains("/v1/events/$id"))
    }
}
