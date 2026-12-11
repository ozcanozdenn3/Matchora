package com.matchora.app

import com.matchora.app.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*

class AuthenticationFlowClientTest {
    private class Storage : SessionPersistence { var value: String? = null; override fun read() = value; override fun write(value: String?) { this.value = value } }
    private fun response(status: Int = 200, value: JsonObject) = ApiHttpResponse(status, value.toString().encodeToByteArray())
    private val session = apiPayload("userId" to "user", "accessToken" to "matchora-session", "refreshToken" to "refresh")
    @Test fun androidNeverOffersAppleAndNoPlatformOffersPhone() {
        assertEquals(listOf("google"), supportedSignInProviders("android"))
        assertEquals(listOf("apple", "google"), supportedSignInProviders("ios"))
    }
    @Test fun xIsOfferedOnlyWhenTheServerReportsItConnected() {
        assertEquals(listOf("google"), supportedSignInProviders("android", null))
        assertEquals(listOf("apple", "google"), supportedSignInProviders("ios", apiPayload("email" to true, "x" to false)))
        assertEquals(listOf("google", "x"), supportedSignInProviders("android", apiPayload("x" to true)))
        assertEquals(listOf("apple", "google", "x"), supportedSignInProviders("ios", apiPayload("email" to true, "x" to true)))
    }
    @Test fun signInEmailIsNormalizedAndRefusedWhenItIsNotAnAddress() {
        assertEquals("player@example.invalid", normalizeSignInEmail("  Player@Example.INVALID "))
        assertEquals("i.name+tag@sub.example.invalid", normalizeSignInEmail("I.Name+tag@sub.example.invalid"))
        listOf("", "player", "player@", "@example.invalid", "player@example", "two@@example.invalid", "spa ce@example.invalid",
            "player@-example.invalid", "a".repeat(65) + "@example.invalid").forEach { assertNull(normalizeSignInEmail(it), it) }
    }
    @Test fun emailCodeIsVerifiedBeforeAnySessionIsAccepted() = runBlocking {
        val storage = Storage(); val requests = mutableListOf<ApiHttpRequest>()
        val repository = BackendRepository("https://api.example.invalid", "production", transport = { request ->
            requests += request
            when {
                request.url.endsWith("/email/start") -> response(value = apiPayload("challengeId" to "chal-2", "resendAfterSeconds" to 60))
                request.url.endsWith("/email/verify") -> response(value = session)
                else -> response(value = apiPayload("userId" to "user", "role" to "user", "profile" to null))
            }
        }, persistence = storage)
        assertEquals("chal-2", repository.startEmailOtp("player@example.invalid").s("challengeId"))
        assertFalse(repository.authenticated); assertNull(storage.value)
        repository.verifyEmailOtp("chal-2", "player@example.invalid", "123456")
        assertTrue(repository.authenticated)
        val verify = requests.first { it.url.endsWith("/email/verify") }
        assertNull(verify.headers["Authorization"]); assertFalse(storage.value!!.contains("123456"))
        assertFalse(requests.any { it.url.endsWith("/dev") })
    }
    @Test fun rejectedEmailCodeCannotUnlockAnAccount() = runBlocking {
        val storage = Storage()
        val repository = BackendRepository("https://api.example.invalid", "production", transport = {
            response(401, apiPayload("error" to mapOf("code" to "OTP_INVALID", "message" to "Kod geçersiz")))
        }, persistence = storage)
        assertEquals("OTP_INVALID", assertFailsWith<BackendFailure> { repository.verifyEmailOtp("chal-2", "player@example.invalid", "000000") }.code)
        assertFalse(repository.authenticated); assertNull(storage.value); assertNull(repository.snapshots.value)
    }
    @Test fun socialButtonsUseRealPkceEvenInLocalModeAndNeverDevelopmentLogin() = runBlocking {
        val requests = mutableListOf<ApiHttpRequest>(); val storage = Storage()
        val repository = BackendRepository("https://api.example.invalid", "local", transport = { request ->
            requests += request
            when {
                request.url.endsWith("/oauth/start") -> response(value = apiPayload("flowId" to "flow", "clientSecret" to "secret", "url" to "https://auth.example.invalid/authorize"))
                request.url.endsWith("/oauth/finish") -> response(value = session)
                else -> response(value = apiPayload("userId" to "user"))
            }
        }, persistence = storage)
        repository.socialLogin("Google") { url -> assertEquals("https://auth.example.invalid/authorize", url); "matchora://auth/callback?flow=flow&code=provider-code" }
        assertTrue(repository.authenticated); assertFalse(requests.any { it.url.endsWith("/dev") })
        assertEquals("google", Json.parseToJsonElement(requests.first().body!!.decodeToString()).jsonObject.s("provider"))
    }
    @Test fun aSignInTheProviderRefusedIsReportedButACancelledOneStaysSilent() = runBlocking {
        fun repository() = BackendRepository("https://api.example.invalid", "production", transport = {
            response(value = apiPayload("flowId" to "flow", "clientSecret" to "private", "url" to "https://auth.example.invalid/authorize"))
        }, persistence = Storage())
        val refused = assertFailsWith<BackendFailure> {
            repository().socialLogin("X") { "matchora://auth/callback?flow=flow&error=server_error&error_code=unexpected_failure&error_description=Error+getting+user+email+from+external+provider" }
        }
        assertEquals("PROVIDER_REJECTED", refused.code); assertEquals("Giriş tamamlanamadı. Tekrar dene.", refused.message)
        assertEquals("AUTH_CANCELLED", assertFailsWith<BackendFailure> { repository().socialLogin("X") { "matchora://auth/callback?flow=flow&error=access_denied" } }.code)
        assertEquals("AUTH_CANCELLED", assertFailsWith<BackendFailure> { repository().socialLogin("X") { "matchora://auth/callback?flow=flow" } }.code)
    }
    @Test fun aBrowserSignInCountsAsAbandonedOnlyAfterTheAppHasStayedInFrontAgain() {
        val watch = BrowserReturnWatch(graceMillis = 1500)
        // The app is in front when the browser is opened; that alone is not a return.
        watch.resumed(0); assertFalse(watch.abandoned(10_000))
        watch.paused(); assertFalse(watch.abandoned(60_000))
        watch.resumed(100_000)
        assertFalse(watch.abandoned(101_499)); assertTrue(watch.abandoned(101_500))
    }
    @Test fun aBriefReturnWhileTheBrowserIsStillOpeningIsNotAbandonment() {
        val watch = BrowserReturnWatch(graceMillis = 1500)
        watch.paused(); watch.resumed(1_000); watch.paused()
        assertFalse(watch.abandoned(30_000))
        watch.resumed(40_000); assertTrue(watch.abandoned(41_500))
    }
    @Test fun anUnrelatedBrowserCallbackCannotCompleteSignIn() = runBlocking {
        var finished = false
        val repository = BackendRepository("https://api.example.invalid", "production", transport = { request ->
            if (request.url.endsWith("/oauth/finish")) finished = true
            response(value = apiPayload("flowId" to "expected", "clientSecret" to "private", "url" to "https://auth.example.invalid/authorize"))
        }, persistence = Storage())
        assertEquals("OAUTH_STATE", assertFailsWith<BackendFailure> { repository.socialLogin("Apple") { "matchora://auth/callback?flow=wrong&code=provider-code" } }.code)
        assertFalse(finished); assertFalse(repository.authenticated)
    }
}
