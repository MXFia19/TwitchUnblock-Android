package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Relais et Workers en panne : quand les écarter, quand passer au suivant. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FallbackTest {
    private val first = MockWebServer()
    private val second = MockWebServer()

    @Before fun start() { first.start(); second.start() }
    @After fun stop() { first.shutdown(); second.shutdown() }

    private fun MockWebServer.base() = url("/").toString().trimEnd('/')

    // ── Relais ──

    @Test fun relayKeptWhenThePhoneIsOffline() = runBlocking {
        val h = RelayHealth({ 0 }) { false }
        assertFalse(h.failed("r", 0))
        assertFalse(h.isDown("r"))
    }

    @Test fun relayKeptWhenTheNetworkChanged() = runBlocking {
        val h = RelayHealth({ 1 }) { true }
        assertFalse(h.failed("r", 0))
        assertFalse(h.isDown("r"))
    }

    @Test fun deadRelayIsSetAside() = runBlocking {
        val h = RelayHealth({ 0 }) { true }
        assertTrue(h.failed("r", 0))
        assertTrue(h.isDown("r"))
        assertFalse(h.isDown("autre"))
        h.forget()
        assertFalse(h.isDown("r"))
    }

    // ── Workers ──

    /** Réponse de `first` (Worker personnel), puis de `second`. */
    private fun ask(code: Int, body: String, refused: (String) -> Unit = {}) = runBlocking {
        AppState.init(RuntimeEnvironment.getApplication())
        AppState.updateCustomWorker(first.base())
        first.enqueue(MockResponse().setResponseCode(code).setBody(body))
        second.enqueue(MockResponse().setBody("""{"links":{}}"""))
        Workers.json("/api/x", listOf(first.base(), second.base()), refused)
    }

    @Test fun serverErrorsGoToTheNextWorker() {
        for (code in listOf(500, 503, 520, 522, 530)) assertNotNull("HTTP $code", ask(code, "error code: 1101"))
        assertEquals(5, second.requestCount)
    }

    @Test fun personalAddressThatIsNotAWorker() {
        assertNotNull(ask(404, "<html>nothing here</html>"))
        assertNotNull(ask(200, "<html>une page</html>"))
    }

    @Test fun realRefusalStopsThere() {
        var said: String? = null
        assertNull(ask(404, """{"error":"offline"}""") { said = it })
        assertEquals("""{"error":"offline"}""", said)
        assertEquals(0, second.requestCount)
    }
}
