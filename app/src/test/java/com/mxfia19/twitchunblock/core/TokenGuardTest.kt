package com.mxfia19.twitchunblock.core

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Le jeton du proxy ne suit pas une redirection vers un autre serveur. */
class TokenGuardTest {
    private val home = MockWebServer()
    private val sister = MockWebServer()
    private val elsewhere = MockWebServer()
    private val query = "/api/proxy?url=https%3A%2F%2Fcdn.example%2Fx.m3u8&isVod=false"

    @Before fun start() { home.start(); sister.start(); elsewhere.start() }
    @After fun stop() { home.shutdown(); sister.shutdown(); elsewhere.shutdown() }

    /** `ours` : nos serveurs ; les autres sont des Workers personnels. */
    private fun get(url: String, vararg ours: MockWebServer): Int {
        val bases = ours.map { it.url("/") }
        val guard = TokenGuard { u -> bases.any { TokenGuard.sameServer(u, it) } }
        val client = OkHttpClient.Builder().addNetworkInterceptor(guard).build()
        return client.newCall(Request.Builder().url(url).build()).execute().use { it.code }
    }

    private fun MockWebServer.redirect(to: String, code: Int = 307) =
        enqueue(MockResponse().setResponseCode(code).setHeader("Location", to))

    @Test fun notFollowedToAnotherServer() {
        for (code in listOf(301, 302, 303, 307, 308)) {
            home.redirect(elsewhere.url("$query&tu=secret").toString(), code)
            assertEquals(code, get(home.url("$query&tu=secret").toString(), home))
        }
        home.redirect(elsewhere.url("$query&tu=secret").toString())
        assertEquals("Worker personnel", 307, get(home.url("$query&tu=secret").toString()))
        assertEquals(0, elsewhere.requestCount)
    }

    @Test fun followedOnTheSameServer() {
        home.redirect("$query&isVod=true&tu=secret")
        home.enqueue(MockResponse())
        assertEquals(200, get(home.url("$query&tu=secret").toString()))
    }

    @Test fun followedBetweenOurServers() {
        home.redirect(sister.url("$query&tu=secret").toString())
        sister.enqueue(MockResponse())
        assertEquals(200, get(home.url("$query&tu=secret").toString(), home, sister))
    }

    @Test fun secondHopIsCheckedToo() {
        home.redirect("/api/moved")
        home.redirect(elsewhere.url("/x?tu=secret").toString())
        assertEquals(307, get(home.url("$query&tu=secret").toString(), home))
        // Jeton arrivé en chemin seulement.
        home.redirect("$query&tu=secret")
        home.redirect(elsewhere.url("/x?tu=secret").toString())
        assertEquals(307, get(home.url("/api/start").toString(), home))
        assertEquals(0, elsewhere.requestCount)
    }

    @Test fun otherAddressesAreFollowedAsBefore() {
        home.redirect(elsewhere.url("/clip.mp4").toString())
        elsewhere.enqueue(MockResponse())
        assertEquals(200, get(home.url(query).toString(), home))
        assertEquals(1, elsewhere.requestCount)
    }

    @Test fun servers() {
        val ours = listOf("https://main.example", "https://bg.example").map { it.toHttpUrl() }
        val guard = TokenGuard { u -> ours.any { TokenGuard.sameServer(u, it) } }
        fun stays(from: String, to: String) = guard.staysHome(from.toHttpUrl(), to.toHttpUrl())
        assertTrue(stays("https://main.example/a", "https://bg.example/b"))
        assertFalse(stays("https://main.example", "http://main.example"))
        assertFalse(stays("https://main.example", "https://main.example:8443"))
        assertFalse(stays("https://main.example", "https://main.example.evil.example"))
        assertFalse(stays("https://main.example", "https://main.example@evil.example"))
        assertFalse(stays("https://me.example", "https://main.example"))
        assertTrue(stays("http://me.example", "https://me.example"))
        assertFalse(stays("https://me.example", "http://me.example"))
        assertFalse(stays("https://me.example", "https://me.example:9000"))
        assertFalse(stays("https://me.example", "https://x.me.example"))
    }

    @Test fun onlyTheRealParameterCounts() {
        assertTrue(TokenGuard.carriesToken("https://a.example/api/vod-master?id=1&tu=x".toHttpUrl()))
        assertFalse(TokenGuard.carriesToken("https://a.example/api/proxy?url=https%3A%2F%2Fb%2F%3Ftu%3Dx".toHttpUrl()))
        assertFalse(TokenGuard.carriesToken("https://a.example/x.m3u8#tu=0-60".toHttpUrl()))
    }
}
