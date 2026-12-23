package com.mxfia19.twitchunblock.player

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import com.mxfia19.twitchunblock.core.TokenGuard
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Les redirections suivies par le lecteur Media3 pendant la lecture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TokenDataSourceTest {
    private val home = MockWebServer()
    private val elsewhere = MockWebServer()
    private val address = "/api/proxy?url=x&isVod=true&tu=secret"

    @Before fun start() { home.start(); elsewhere.start() }
    @After fun stop() { home.shutdown(); elsewhere.shutdown() }

    private val plain = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)

    private fun guarded(): DataSource {
        val guard = TokenGuard { TokenGuard.sameServer(it, home.url("/")) }
        return TokenDataSource.Factory(plain, OkHttpClient.Builder().addNetworkInterceptor(guard).build(), "UA").createDataSource()
    }

    private fun read(source: DataSource, url: String): String {
        try {
            source.open(DataSpec(Uri.parse(url)))
            val buffer = ByteArray(64)
            val out = StringBuilder()
            while (true) {
                val n = source.read(buffer, 0, buffer.size)
                if (n < 0) return out.toString()
                out.append(String(buffer, 0, n))
            }
        } finally {
            source.close()
        }
    }

    private fun MockWebServer.redirect(to: String) =
        enqueue(MockResponse().setResponseCode(302).setHeader("Location", to))

    /** Sans TokenDataSource, le lecteur donne le jeton à l'autre serveur. */
    @Test fun media3AloneFollowsAnywhere() {
        home.redirect(elsewhere.url(address).toString())
        elsewhere.enqueue(MockResponse().setBody("x"))
        read(plain.createDataSource(), home.url(address).toString())
        assertEquals(address, elsewhere.takeRequest().path)
    }

    @Test fun tokenStaysHome() {
        home.redirect(elsewhere.url(address).toString())
        val e = assertThrows(HttpDataSource.InvalidResponseCodeException::class.java) {
            read(guarded(), home.url(address).toString())
        }
        assertEquals(302, e.responseCode)
        assertEquals(0, elsewhere.requestCount)
    }

    @Test fun readsAsBefore() {
        val source = guarded()
        home.enqueue(MockResponse().setBody("#EXTM3U"))
        assertEquals("#EXTM3U", read(source, home.url(address).toString()))
        assertEquals("UA", home.takeRequest().getHeader("User-Agent"))
        home.redirect("/api/proxy?url=y&tu=secret")
        home.enqueue(MockResponse().setBody("inside"))
        assertEquals("inside", read(source, home.url(address).toString()))
        // Sans jeton (CDN, clips) : redirections suivies.
        home.redirect(elsewhere.url("/clip.mp4").toString())
        elsewhere.enqueue(MockResponse().setBody("clip"))
        assertEquals("clip", read(source, home.url("/clip").toString()))
    }
}
