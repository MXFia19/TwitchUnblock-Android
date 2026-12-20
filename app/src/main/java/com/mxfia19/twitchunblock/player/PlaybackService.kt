package com.mxfia19.twitchunblock.player

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.ui.MainActivity

/**
 * Lecture principale du téléphone : celle que suivent la notification, l'écran
 * verrouillé, le casque et l'image dans l'image. Une seule à la fois (les
 * tuiles du multi-live n'en sont pas).
 */
object PlayerHolder {
    var current by mutableStateOf<PlaybackSession?>(null)
        private set
    private var controller: ListenableFuture<MediaController>? = null

    fun attach(context: Context, session: PlaybackSession) {
        current = session
        Logger.trace("SERVICE", "Lecture principale attachée", if (PlaybackService.instance != null) "service déjà là" else "service à créer")
        PlaybackService.instance?.setPlayer(session.player)
        if (controller == null) {
            // Se connecter au service le crée : il porte la session média.
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            controller = future
            // Journal seulement : connexion au service (notification, écran
            // verrouillé) réussie ou non ; annulée par detach, rien à noter.
            future.addListener({
                if (future.isCancelled) return@addListener
                try {
                    future.get()
                    Logger.trace("SERVICE", "Contrôleur de la session média connecté")
                } catch (e: Exception) {
                    Logger.warn("SERVICE", "Contrôleur de la session média non connecté", "${e.javaClass.simpleName}: ${e.message}")
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun detach(session: PlaybackSession) {
        if (current !== session) return
        Logger.trace("SERVICE", "Lecture principale détachée")
        current = null
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
        PlaybackService.instance?.end()
    }
}

/** Service de la session média : notification de lecture et commandes du
 *  système (écran verrouillé, casque, image dans l'image). */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Logger.info("SERVICE", "Service de lecture créé", if (PlayerHolder.current != null) "lecture en cours" else "sans lecture")
        PlayerHolder.current?.let { setPlayer(it.player) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Logger.info("SERVICE", "Service de lecture démarré",
                    if (intent == null) "relancé par Android" else (intent.action?.substringAfterLast('.') ?: "sans action") + " · n° $startId")
        return super.onStartCommand(intent, flags, startId)
    }

    fun setPlayer(player: Player) {
        val s = session
        if (s == null) {
            val open = PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session = MediaSession.Builder(this, player).setSessionActivity(open).build()
            Logger.info("PLAYER", "Session média créée")
        } else if (s.player !== player) {
            s.player = player
            Logger.trace("SERVICE", "Session média : autre lecteur")
        }
    }

    /** Plus de lecture : la session et la notification disparaissent. */
    fun end() {
        Logger.info("SERVICE", "Fin de la lecture : session média retirée", if (session != null) "service arrêté" else "pas de session")
        session?.release()
        session = null
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** App balayée des récentes : on s'arrête si rien ne joue. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        val stop = p == null || !p.playWhenReady || p.mediaItemCount == 0
        Logger.info("SERVICE", "App retirée des récentes",
                    (if (p == null) "pas de lecteur" else "état ${playerStateName(p.playbackState)} · " +
                        (if (p.playWhenReady) "lecture demandée" else "en pause") + " · ${p.mediaItemCount} élément(s)") +
                        if (stop) " · service arrêté" else " · lecture gardée")
        if (stop) end()
    }

    override fun onDestroy() {
        Logger.info("SERVICE", "Service de lecture détruit")
        session?.release()
        session = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: PlaybackService? = null
            private set
    }
}
