package com.mxfia19.twitchunblock.ui

import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.Auth
import com.mxfia19.twitchunblock.core.Links
import com.mxfia19.twitchunblock.core.News
import com.mxfia19.twitchunblock.core.Updates
import com.mxfia19.twitchunblock.core.Usage
import com.mxfia19.twitchunblock.feedback.Feedback
import com.mxfia19.twitchunblock.notify.LiveNotifier
import com.mxfia19.twitchunblock.notify.Ntfy
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.player.PlayerHolder
import com.mxfia19.twitchunblock.tv.TvActivity
import kotlinx.coroutines.launch

fun isTelevision(context: Context): Boolean {
    val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature("android.software.leanback_only")
}

/** Image dans l'image en cours : le lecteur n'affiche que l'image. */
object PipState {
    var active by mutableStateOf(false)
}

/** Pile de navigation gardée quand l'activité est recréée (langue ou taille
 *  du texte changées : absentes de configChanges). */
class NavHolder : ViewModel() {
    val navigator = Navigator()
}

class MainActivity : ComponentActivity() {
    private val navigator: Navigator by lazy { ViewModelProvider(this)[NavHolder::class.java].navigator }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Lancée sur une TV (lanceur qui ignore la catégorie TV) : l'interface
        // TV, avec le lien reçu (notification) au lieu de le perdre.
        if (isTelevision(this)) {
            startActivity(Intent(this, TvActivity::class.java).setData(intent?.data))
            finish()
            return
        }
        // L'app n'a que des fonds sombres : icônes claires et barre de
        // navigation sans voile, même avec le téléphone en thème clair.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        lifecycleScope.launch { Auth.restore() }
        // « Enregistrer sous » ouvert quand l'activité a été recréée (langue,
        // taille du texte) : sa réponse arrive ici, sous la même clé (AN-41).
        com.mxfia19.twitchunblock.download.MediaFiles.reattach(this)
        // Session web vérifiée une fois au lancement (WebSessionCheck).
        com.mxfia19.twitchunblock.web.WebSession.checkSoon()
        // Lien reçu au lancement seulement : une activité recréée (Récents
        // après la fin du processus, langue changée) ne le rejoue pas.
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            TUTheme {
                val nav = remember { navigator }
                PhoneApp(nav)
                // Bandeau des avis internes et visite guidée, par-dessus (AppOverlays.kt).
                AppOverlays(nav)
                // Réglages envoyés par l'autre app (TU Test ↔ TwitchUnblock).
                TransferDialogs()
            }
        }
    }

    /** À chaque retour dans l'app : ntfy d'une version d'avant retiré, mise
     *  à jour, comptage, annonce, réponses aux signalements ; au premier, les
     *  téléchargements interrompus reprennent. */
    override fun onStart() {
        super.onStart()
        // ntfy d'une version d'avant : désabonné, avis une fois (Ntfy.retire).
        Ntfy.retire()
        com.mxfia19.twitchunblock.download.Downloads.resumePending(this)
        // Sources du direct : relais ajoutés ou coupés à distance.
        lifecycleScope.launch { com.mxfia19.twitchunblock.core.LiveSourceList.refresh() }
        // Annonce et sondage gardés : affichés tout de suite, redemandés au plus toutes les 30 min.
        News.restore()
        lifecycleScope.launch {
            Updates.check()
            News.refresh()
            // Signalements signés avec le compte ailleurs (site, autre
            // appareil, avant une réinstallation) : ajoutés d'abord (au plus
            // toutes les 10 min).
            Feedback.recoverFromAccount()
            Feedback.refresh()
            Usage.ping(this@MainActivity)
            // Historique et reprise des VODs, partagés avec l'iPhone et le site.
            com.mxfia19.twitchunblock.core.CloudSync.syncNow()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    /** twitchunblock://live/<chaîne> (notification touchée) ; pseudo validé.
     *  twitchunblock://import-settings : réglages envoyés par l'autre app. */
    private fun handleLink(intent: Intent?) {
        // Avis touché (réponse à un signalement, drop) : sa page.
        if (openFromNotice(intent, navigator)) return
        if (com.mxfia19.twitchunblock.core.SettingsTransfer.receive(this, intent, lifecycleScope)) return
        val login = Links.liveLink(intent?.data) ?: return
        Logger.info("NAV", "Lien reçu : direct", login)
        // « Regarder » ne ferme pas la notification d'elle-même.
        NotificationManagerCompat.from(this).cancel(LiveNotifier.notificationId(login))
        navigator.play(PlayRequest.Live(login))
    }

    // ── Image dans l'image ──
    /** Une lecture est à l'écran et joue : quitter l'app la passe en image dans l'image. */
    private fun pipWanted(): Boolean {
        val session = PlayerHolder.current ?: return false
        // Série 6 : le mini-lecteur aussi (MiniPlayer.kt).
        return AppState.autoPip && session.state is com.mxfia19.twitchunblock.player.PlaybackSession.State.Ready &&
            session.player.playWhenReady && (navigator.current is Screen.Player || navigator.mini != null)
    }

    /** À appeler quand la lecture démarre ou s'arrête (Android 12 et plus :
     *  passage automatique en image dans l'image). */
    fun updatePip() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            setPictureInPictureParams(pipParams())
        } catch (e: Exception) {
            // Image dans l'image coupée par le système pour l'app.
            Logger.trace("PLAYER", "Réglages de l'image dans l'image refusés", "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** Format de l'image lue (9:16 pour l'image verticale), borné aux limites
     *  d'Android (de 1:2,39 à 2,39:1) ; 16:9 tant qu'il est inconnu. */
    private fun pipRatio(): Rational {
        val v = PlayerHolder.current?.player?.videoSize
        val w = if (v != null) (v.width * v.pixelWidthHeightRatio).toInt() else 0
        val h = v?.height ?: 0
        if (w <= 0 || h <= 0) return Rational(16, 9)
        return when {
            w > h * 2.38f -> Rational(238, 100)
            h > w * 2.38f -> Rational(100, 238)
            else -> Rational(w, h)
        }
    }

    @RequiresApi(26)
    private fun pipParams(): PictureInPictureParams {
        val b = PictureInPictureParams.Builder().setAspectRatio(pipRatio())
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(pipWanted())
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Avant Android 12 : passage manuel en quittant l'app.
        if (Build.VERSION.SDK_INT in 26..30 && pipWanted()) {
            try {
                enterPictureInPictureMode(pipParams())
            } catch (e: Exception) {
                // Refusé par le système.
                Logger.warn("PLAYER", "Image dans l'image refusée en quittant l'app", "${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    /** Série 6 : « PiP en quittant le lecteur » (MiniPlayer.kt) ; faux si le système refuse. */
    fun enterPipNow(): Boolean {
        if (Build.VERSION.SDK_INT < 26) return false
        return try {
            enterPictureInPictureMode(pipParams())
        } catch (e: Exception) {
            Logger.warn("PLAYER", "Image dans l'image refusée", "${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        Logger.info("PLAYER", if (isInPictureInPictureMode) "Image dans l'image ouverte" else "Image dans l'image fermée",
            if (navigator.mini != null) "mini-lecteur" else navName(navigator.current))
        PipState.active = isInPictureInPictureMode
        // Série 6 : fenêtre agrandie, le lecteur réduit revient en grand sur la même lecture (MiniPlayer.kt).
        if (!isInPictureInPictureMode && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) navigator.expand()
        // Fenêtre fermée (glissée hors de l'écran) : l'activité reste arrêtée,
        // la lecture s'arrête aussi.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            PlayerHolder.current?.player?.pause()
        }
    }

    override fun onStop() {
        super.onStop()
        // Lecture en arrière-plan coupée dans les réglages : pause en quittant
        // l'app (sauf image dans l'image).
        if (!AppState.backgroundPlay && !isInPictureInPictureMode && !isChangingConfigurations) {
            PlayerHolder.current?.player?.pause()
        }
    }
}
