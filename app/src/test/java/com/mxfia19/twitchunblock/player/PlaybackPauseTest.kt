package com.mxfia19.twitchunblock.player

import android.net.Uri
import android.os.Looper
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Master
import com.mxfia19.twitchunblock.core.MyProxy
import com.mxfia19.twitchunblock.download.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.time.Duration

/** Une pause reste une pause, et les passages coupés sont redemandés. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackPauseTest {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var session: PlaybackSession
    private val live = PlayRequest.Live("chaine")

    @Before fun start() {
        val app = RuntimeEnvironment.getApplication()
        AppState.init(app)
        Downloads.init(app)
        session = PlaybackSession(app, scope, main = false)
    }

    @After fun stop() {
        session.release()
        scope.cancel()
    }

    /** Sources trouvées : la suite de open(), sans réseau. */
    private fun loaded() {
        val links = mapOf("1080p" to "http://127.0.0.1:1/a.m3u8", "720p" to "http://127.0.0.1:1/b.m3u8")
        PlaybackSession::class.java.getDeclaredMethod("start", Master::class.java, java.lang.Long.TYPE, String::class.java)
            .apply { isAccessible = true }.invoke(session, Master(links), -1L, "1080p")
    }

    @Test fun playsOnceLoaded() {
        session.open(live)
        loaded()
        assertTrue(session.player.playWhenReady)
    }

    @Test fun pauseDuringLoadingHolds() {
        session.open(live)
        session.player.pause()
        loaded()
        assertFalse(session.player.playWhenReady)
    }

    @Test fun pauseSurvivesAQualityChange() {
        session.open(live)
        loaded()
        session.selectQuality("720p", remember = false)
        assertTrue(session.player.playWhenReady)
        session.player.pause()
        session.selectQuality("1080p", remember = false)
        assertFalse(session.player.playWhenReady)
    }

    @Test fun pauseSurvivesAnError() {
        session.open(live)
        loaded()
        session.player.pause()
        PlaybackSession::class.java.getDeclaredMethod("onError", PlaybackException::class.java).apply { isAccessible = true }
            .invoke(session, PlaybackException("x", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertFalse(session.player.playWhenReady)
    }

    @Test fun onlyThePersonRestartsAPausedVideo() {
        session.open(live)
        session.player.pause()
        session.retryQuietly()
        assertFalse(session.player.playWhenReady)
        session.retry()
        assertTrue(session.player.playWhenReady)
    }

    // ── Passages coupés ──

    private val muted = "#EXTM3U\n" + (0 until 10).joinToString("") { "#EXTINF:10.0,\n$it-muted.ts\n" } + "#EXT-X-ENDLIST"

    private fun cdn(port: Int, code: Int) = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(code)
        }
        start(port)
    }

    @Test fun mutedPartsAskedAgainAfterACut() {
        val port = ServerSocket(0).use { it.localPort }
        val uri = Uri.parse("http://127.0.0.1:$port/vod/chunked/index-dvr.m3u8")
        assertTrue(VodUnmute.rewrite(muted, uri).contains("-muted.ts"))
        val server = cdn(port, 200)
        assertFalse(VodUnmute.rewrite(muted, uri).contains("-muted.ts"))
        server.shutdown()
    }

    @Test fun erasedOriginalsAreRemembered() {
        val server = cdn(0, 403)
        val uri = Uri.parse("http://127.0.0.1:${server.port}/efface/chunked/index-dvr.m3u8")
        assertTrue(VodUnmute.rewrite(muted, uri).contains("-muted.ts"))
        assertTrue(VodUnmute.rewrite(muted, uri).contains("-muted.ts"))
        assertEquals("quatre sondes, une fois", 4, server.requestCount)
        server.shutdown()
    }

    // ── Mon proxy ──

    /** Le refus transmis par le proxy arrive au lecteur avec son code : c'est
     *  lui qui dit la fin du direct (DeadPlaylistGuard). */
    @Test fun proxyRefusalKeepsItsCode() {
        val proxy = cdn(0, 404)
        assertTrue(MyProxy.of(1).set("127.0.0.1:${proxy.port}", "", ""))
        val address = "http://video.example/live.m3u8"
        MyProxy.of(1).route(listOf(address))
        val source = RewritingFactory(DefaultHttpDataSource.Factory()).createDataSource()
        val e = assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            source.open(DataSpec(Uri.parse(address)))
        }
        assertEquals(404, e.responseCode)
        assertEquals(1, proxy.requestCount)
        MyProxy.of(1).set("", "", "")
        proxy.shutdown()
    }
}
