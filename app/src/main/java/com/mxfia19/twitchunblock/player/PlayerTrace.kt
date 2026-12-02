package com.mxfia19.twitchunblock.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.mxfia19.twitchunblock.core.Logger
import java.io.IOException
import java.util.Locale

/**
 * Journal détaillé : ce que dit le lecteur Media3 (réglage « Journal
 * détaillé », rien sinon). État, lecture, qualité jouée (définition, images
 * par seconde, débit, codec), décodeur et son temps d'ouverture, première
 * image, débit mesuré (une ligne toutes les 15 s au plus), images perdues,
 * son en manque, erreurs. Serveur seul pour les chargements : le chemin
 * d'une playlist de Twitch porte sa signature. `label` : « lecteur » ou
 * « tuile » du multi-live. Comme les lignes de l'iPhone (PlaybackDiagnostics).
 */
@OptIn(UnstableApi::class)
class PlayerTrace(private val label: String) : AnalyticsListener {
    private var lastBandwidth = 0L

    private fun line(message: String, detail: String? = null) = Logger.trace("PLAYER", "$label · $message", detail)

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        if (!Logger.detailed) return
        line("État : " + when (state) {
            Player.STATE_IDLE -> "à l'arrêt"
            Player.STATE_BUFFERING -> "chargement"
            Player.STATE_READY -> "prêt"
            Player.STATE_ENDED -> "fini"
            else -> "?"
        })
    }

    override fun onIsPlayingChanged(eventTime: AnalyticsListener.EventTime, isPlaying: Boolean) {
        if (Logger.detailed) line(if (isPlaying) "Lecture : en cours" else "Lecture : arrêtée")
    }

    override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
        if (Logger.detailed) line("Erreur du lecteur", "${error.errorCodeName} · ${error.cause?.javaClass?.simpleName ?: "?"}")
    }

    override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format,
                                           decoderReuseEvaluation: DecoderReuseEvaluation?) {
        if (!Logger.detailed) return
        val fps = if (format.frameRate > 0) String.format(Locale.US, "%.0f", format.frameRate) else "?"
        val mbps = if (format.bitrate > 0) String.format(Locale.US, "%.1f", format.bitrate / 1_000_000.0) else "?"
        line("Qualité jouée", "${format.width}×${format.height} · $fps i/s · $mbps Mb/s · ${format.codecs ?: format.sampleMimeType ?: "?"}")
    }

    override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String,
                                           initializedTimestampMs: Long, initializationDurationMs: Long) {
        if (Logger.detailed) line("Décodeur vidéo ouvert", "$decoderName · $initializationDurationMs ms")
    }

    override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
        if (Logger.detailed) line("Première image affichée")
    }

    override fun onBandwidthEstimate(eventTime: AnalyticsListener.EventTime, totalLoadTimeMs: Int,
                                     totalBytesLoaded: Long, bitrateEstimate: Long) {
        if (!Logger.detailed) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastBandwidth < 15_000) return
        lastBandwidth = now
        line("Débit mesuré", String.format(Locale.US, "%.1f Mb/s", bitrateEstimate / 1_000_000.0))
    }

    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
        if (Logger.detailed) line("Images perdues", "$droppedFrames en ${elapsedMs / 1000} s")
    }

    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long,
                                 elapsedSinceLastFeedMs: Long) {
        if (Logger.detailed) line("Son en manque de données", "tampon $bufferSizeMs ms · $elapsedSinceLastFeedMs ms sans données")
    }

    override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
        if (Logger.detailed) line("Erreur du décodeur vidéo", videoCodecError.javaClass.simpleName)
    }

    override fun onLoadError(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
                             mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean) {
        if (Logger.detailed) line("Chargement en échec", "${loadEventInfo.uri.host ?: "?"} · ${error.javaClass.simpleName}${if (wasCanceled) " · annulé" else ""}")
    }
}
