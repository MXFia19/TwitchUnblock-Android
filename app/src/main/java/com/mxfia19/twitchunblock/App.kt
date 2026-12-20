package com.mxfia19.twitchunblock

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.I18n
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NetworkStatus
import com.mxfia19.twitchunblock.download.Downloads
import com.mxfia19.twitchunblock.core.Usage
import com.mxfia19.twitchunblock.feedback.Feedback
import com.mxfia19.twitchunblock.notify.LiveNotifier
import com.mxfia19.twitchunblock.notify.Ntfy

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // Journal des plantages, avant tout ce qui peut planter (CrashLog).
        com.mxfia19.twitchunblock.core.CrashLog.install(this)
        I18n.load(this)
        Downloads.init(this)
        AppState.init(this)
        com.mxfia19.twitchunblock.core.Features.init()
        // « Wi-Fi seulement » lu : appliqué avant que le service ne relance un téléchargement.
        Downloads.applyWifiOnly()
        com.mxfia19.twitchunblock.web.WebSession.init()
        com.mxfia19.twitchunblock.web.Integrity.init(this)
        com.mxfia19.twitchunblock.core.History.init()
        com.mxfia19.twitchunblock.core.Hidden.init()
        com.mxfia19.twitchunblock.points.PointsTracker.init()
        Usage.init()
        Ntfy.init()
        Feedback.init()
        // Avis internes : premier plan suivi (bandeau ou notification).
        com.mxfia19.twitchunblock.notify.InAppNotices.init(this)
        LiveNotifier.init(this)
        NetworkStatus.start(this)
        Logger.info("APP", "Lancement", "${BuildConfig.VERSION_NAME} (${BuildConfig.CHANNEL}) · Android ${Build.VERSION.RELEASE}")
    }

    /** Images (avatars, miniatures, emotes) : le même client réseau que le
     *  reste, et les emotes animées (GIF, WebP animé dès Android 9). */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(Http.client)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .crossfade(true)
            .build()

    companion object {
        lateinit var instance: App
            private set
    }
}
