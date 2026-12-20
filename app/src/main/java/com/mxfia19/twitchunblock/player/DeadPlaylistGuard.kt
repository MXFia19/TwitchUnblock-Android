package com.mxfia19.twitchunblock.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException

/**
 * Playlist refusée en boucle (403, 404, 410) : typiquement un direct terminé.
 * Media3 relit une playlist refusée sans fin, toutes les 5 s au plus, tant
 * que l'erreur ne remonte pas au lecteur : lecteur en pause (aperçu de
 * l'app en arrière-plan, direct mis en pause), ou encore de la vidéo en
 * mémoire. Vu sur un relais : une playlist morte redemandée toutes les 5 s
 * pendant des heures.
 *
 * Ici : `limit` refus d'affilée d'une playlist, sans chargement réussi entre
 * deux, appellent `onDead` (puis encore après `limit` autres refus, si le
 * lecteur n'a pas été arrêté). Une coupure du réseau (pas de réponse HTTP)
 * ne compte pas : Media3 a raison d'y réessayer. Rappels sur le fil
 * principal (ceux du lecteur).
 */
@OptIn(UnstableApi::class)
class DeadPlaylistGuard(private val limit: Int = 3, private val onDead: (code: Int) -> Unit) : AnalyticsListener {
    private var refusals = 0

    fun reset() {
        refusals = 0
    }

    override fun onMediaItemTransition(eventTime: AnalyticsListener.EventTime, mediaItem: MediaItem?, reason: Int) {
        refusals = 0
    }

    override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
                                 mediaLoadData: MediaLoadData) {
        if (mediaLoadData.dataType == C.DATA_TYPE_MANIFEST) refusals = 0
    }

    override fun onLoadError(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
                             mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean) {
        if (wasCanceled || mediaLoadData.dataType != C.DATA_TYPE_MANIFEST) return
        val code = responseCode(error) ?: return
        if (code !in REFUSED) return
        if (++refusals < limit) return
        refusals = 0
        onDead(code)
    }

    companion object {
        private val REFUSED = setOf(403, 404, 410)

        /** Code HTTP de l'erreur ou de ses causes ; null : pas de réponse. */
        private fun responseCode(error: Throwable): Int? {
            var e: Throwable? = error
            var depth = 0
            while (e != null && depth++ < 8) {
                if (e is HttpDataSource.InvalidResponseCodeException) return e.responseCode
                e = e.cause
            }
            return null
        }
    }
}
