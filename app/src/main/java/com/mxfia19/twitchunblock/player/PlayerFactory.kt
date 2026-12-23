package com.mxfia19.twitchunblock.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.mxfia19.twitchunblock.core.Config
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.MyProxy
import com.mxfia19.twitchunblock.core.PlayerPrefs
import com.mxfia19.twitchunblock.download.Downloads
import java.io.ByteArrayOutputStream

object PlayerFactory {
    /** Réseau du lecteur et des téléchargements : navigateur de bureau comme
     *  User-Agent, playlists réécrites (passages coupés des VODs), redirections
     *  contrôlées quand l'adresse porte le jeton du proxy (TokenDataSource). */
    @OptIn(UnstableApi::class)
    fun upstream(context: Context): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Config.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(20_000)
        val guarded = TokenDataSource.Factory(http, Http.playerClient, Config.USER_AGENT)
        return RewritingFactory(DefaultDataSource.Factory(context, guarded))
    }

    /** Audio spatial « Désactivé » (PlayerPrefs.spatialAudio) : la sortie son
     *  refuse la spatialisation d'Android 12L et plus (suivi de la tête
     *  compris) ; « Automatique » : choix d'Android. Comme l'iPhone. */
    @OptIn(UnstableApi::class)
    private fun audio(): AudioAttributes =
        AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setSpatializationBehavior(if (PlayerPrefs.spatialAudio.value == "off") C.SPATIALIZATION_BEHAVIOR_NEVER
                                       else C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()

    /** Lecteurs créés ici et leur focus audio voulu (fil principal) : l'audio
     *  spatial changé leur est appliqué tout de suite. */
    private val players = java.util.WeakHashMap<ExoPlayer, Boolean>()
    /** Focus audio vraiment demandé : le voulu, seulement si le lecteur a du son. */
    private val applied = java.util.WeakHashMap<ExoPlayer, Boolean>()

    /** Lecteur : lit d'abord les VODs téléchargées (cache des téléchargements,
     *  sans y écrire), focus audio, pause au débranchement du casque, et
     *  processeur et Wi-Fi éveillés pendant la lecture (écran éteint).
     *  `audioFocus` faux : tuiles du multi-live (chacune le prenait aux
     *  autres, qui s'arrêtaient). */
    @OptIn(UnstableApi::class)
    fun build(context: Context, audioFocus: Boolean = true): ExoPlayer {
        val source = CacheDataSource.Factory()
            .setCache(Downloads.cache)
            .setUpstreamDataSourceFactory(upstream(context))
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        // Renderers par défaut, compresseur audio en plus dans la sortie son (AudioCompressor.kt).
        return ExoPlayer.Builder(context, AudioCompressor.renderers(context))
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setAudioAttributes(audio(), audioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            // Journal détaillé : ce que dit le lecteur (rien réglage coupé).
            .also { player ->
                player.addAnalyticsListener(PlayerTrace(if (audioFocus) "lecteur" else "tuile"))
                players[player] = audioFocus
                applied[player] = audioFocus
                // Son coupé (bouton du lecteur, pause pub, volume d'une tuile) :
                // le focus audio est rendu, une vidéo d'une autre app joue avec
                // son pendant que celle-ci tourne muette (PiP) ; le son remis,
                // il est repris. Comme l'iPhone (« vrai muet », retour du 08/12).
                player.addListener(object : Player.Listener {
                    override fun onVolumeChanged(volume: Float) = applyFocus(player)
                })
            }
    }

    /** Focus audio voulu (pause quand une autre app le prend) ou rendu. */
    fun setAudioFocus(player: ExoPlayer, on: Boolean) {
        players[player] = on
        applyFocus(player)
    }

    /** Focus pris si voulu ET si le lecteur a du son ; reposé seulement quand
     *  il change. */
    @OptIn(UnstableApi::class)
    private fun applyFocus(player: ExoPlayer) {
        val want = (players[player] ?: return) && player.volume > 0f
        if (applied[player] == want) return
        applied[player] = want
        player.setAudioAttributes(audio(), want)
        if (players[player] == true) {
            Logger.info("PLAYER", if (want) "Son remis : focus audio repris" else "Son coupé : focus audio rendu aux autres apps")
        }
    }

    /** Audio spatial changé : chaque lecteur garde son focus audio (un
     *  lecteur libéré ignore l'appel). */
    @OptIn(UnstableApi::class)
    fun applySpatialAudio() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            for (player in players.keys.toList()) player.setAudioAttributes(audio(), applied[player] ?: false)
        }
    }
}

@OptIn(UnstableApi::class)
class RewritingFactory(private val upstream: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = PlaylistRewritingDataSource(upstream.createDataSource())
}

/**
 * Les playlists du CDN des VODs listent les passages coupés (droits d'auteur)
 * en « N-unmuted.ts », que le CDN refuse (403) : la lecture s'arrêtait au
 * premier. Chaque playlist .m3u8 est lue en entier puis réécrite par
 * VodUnmute : son d'origine « N.ts » tant que le CDN le sert, sinon
 * « N-muted.ts » (son coupé) ; en fMP4, « -unmuted.mp4 » est servi avec le son.
 * Les playlists d'un direct servi par Mon proxy sont lues par lui (MyProxy.kt).
 */
@OptIn(UnstableApi::class)
private class PlaylistRewritingDataSource(private val upstream: DataSource) : DataSource {
    private var buffer: ByteArray? = null
    private var position = 0
    private var uri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        val path = dataSpec.uri.path ?: ""
        if (!path.endsWith(".m3u8") || dataSpec.position != 0L) {
            buffer = null
            return upstream.open(dataSpec)
        }
        // Fragment d'un téléchargement (« #tu=… », DownloadPart) : pour nous seuls.
        val address = dataSpec.uri.toString().substringBefore('#')
        val began = android.os.SystemClock.elapsedRealtime()
        // Source « Mon proxy » : ses playlists passent par lui, les segments restent en direct.
        val original = try {
            try {
                MyProxy.fetchPlaylist(address)
            } catch (e: MyProxy.Refused) {
                // Le même refus que sans proxy : la fin du direct se reconnaît
                // à lui (DeadPlaylistGuard, PlaybackSession.httpError).
                throw HttpDataSource.InvalidResponseCodeException(e.code, e.message, e, emptyMap(), dataSpec, ByteArray(0))
            } ?: readUpstream(dataSpec, address)
        } catch (e: java.io.IOException) {
            Logger.trace("PLAYER", "Playlist en échec", "${dataSpec.uri.host ?: "?"} · ${android.os.SystemClock.elapsedRealtime() - began} ms · ${e.javaClass.simpleName}")
            throw e
        }
        val text = String(original, Charsets.UTF_8)
        if (Logger.detailed) {
            val segments = text.lineSequence().count { it.startsWith("#EXTINF") }
            Logger.trace("PLAYER", if (segments == 0) "Liste maîtresse lue" else "Playlist lue",
                "${dataSpec.uri.host ?: "?"} · $segments segments · ${original.size / 1024} Ko · ${android.os.SystemClock.elapsedRealtime() - began} ms")
        }
        // Pubs cousues dans une VOD (certains pays) retirées d'abord : VodAds.kt.
        // Puis passages coupés (son d'origine tant que le CDN l'a) et partie
        // d'une VOD : VodUnmute.kt, sur la playlist sans pub (minutes justes).
        val rewritten = VodUnmute.rewrite(VodAds.clean(dataSpec.uri, text), dataSpec.uri)
        val bytes = if (rewritten !== text) rewritten.toByteArray(Charsets.UTF_8) else original
        buffer = bytes
        position = 0
        return bytes.size.toLong()
    }

    /** Playlist lue en entier par le réseau du lecteur. */
    private fun readUpstream(dataSpec: DataSpec, address: String): ByteArray {
        val out = ByteArrayOutputStream()
        try {
            upstream.open(if (dataSpec.uri.fragment == null) dataSpec
                          else dataSpec.buildUpon().setUri(Uri.parse(address)).build())
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val n = upstream.read(chunk, 0, chunk.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(chunk, 0, n)
            }
        } finally {
            upstream.close()
        }
        return out.toByteArray()
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        val b = buffer ?: return upstream.read(target, offset, length)
        if (length == 0) return 0
        if (position >= b.size) return C.RESULT_END_OF_INPUT
        val n = minOf(length, b.size - position)
        System.arraycopy(b, position, target, offset, n)
        position += n
        return n
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        if (buffer == null) upstream.responseHeaders else emptyMap()

    override fun close() {
        if (buffer != null) buffer = null else upstream.close()
    }
}
