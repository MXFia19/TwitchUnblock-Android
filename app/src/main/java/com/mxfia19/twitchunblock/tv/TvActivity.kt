package com.mxfia19.twitchunblock.tv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.mxfia19.twitchunblock.core.Auth
import com.mxfia19.twitchunblock.core.Links
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.ui.TUTheme
import kotlinx.coroutines.launch

/** Touches de la télécommande pour le lecteur : ↑ (commandes masquées),
 *  Menu, Réglages ou Infos ouvrent le menu qualité et chat. */
object TvKeys {
    /** Lecteur à l'écran : appelé pour ouvrir son menu. */
    var onPlayerMenu: (() -> Unit)? = null
    /** Commandes du lecteur visibles (↑ leur sert alors). */
    @Volatile
    var controllerVisible = false
    /** Menu du lecteur ouvert : les touches vont au menu. */
    @Volatile
    var menuOpen = false
}

/** Pile d'écrans gardée quand Android recrée l'activité (langue, affichage),
 *  comme NavHolder sur le téléphone. */
class TvNavHolder : ViewModel() {
    val nav = TvNav()
}

class TvActivity : ComponentActivity() {
    private val nav: TvNav by lazy { ViewModelProvider(this)[TvNavHolder::class.java].nav }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Logger.info("TV", "Interface TV ouverte", if (savedInstanceState != null) "recréée par Android" else null)
        lifecycleScope.launch { Auth.restore() }
        // Lien reçu au lancement seulement : recréée, elle rouvrait le direct
        // de la notification.
        if (savedInstanceState == null) handleLink(intent)
        setContent { TUTheme { TvApp(nav) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Logger.trace("TV", "Nouvelle intention reçue", intent.action ?: "sans action")
        handleLink(intent)
    }

    /** twitchunblock://live/<chaîne> (notification), passé par MainActivity. */
    private fun handleLink(intent: Intent?) {
        val login = Links.liveLink(intent?.data) ?: return
        Logger.info("TV", "Lien d'un direct ouvert sur la TV", login)
        nav.push(TvScreen.Player(PlayRequest.Live(login)))
    }

    override fun onStop() {
        Logger.trace("TV", "Interface TV en arrière-plan")
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        Logger.trace("TV", "Interface TV au premier plan")
        // Sources du direct : relais ajoutés ou coupés à distance.
        lifecycleScope.launch { com.mxfia19.twitchunblock.core.LiveSourceList.refresh() }
        // Annonce et sondage gardés : affichés tout de suite, redemandés au plus toutes les 30 min.
        com.mxfia19.twitchunblock.core.News.restore()
        lifecycleScope.launch {
            com.mxfia19.twitchunblock.core.Updates.check()
            com.mxfia19.twitchunblock.core.News.refresh()
            com.mxfia19.twitchunblock.core.Usage.ping(this@TvActivity)
            // Historique et reprise vus ailleurs (téléphone, iPhone, site) :
            // relus au retour, comme MainActivity.
            com.mxfia19.twitchunblock.core.CloudSync.syncNow()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val menu = TvKeys.onPlayerMenu
        if (menu != null && !TvKeys.menuOpen && event.action == KeyEvent.ACTION_DOWN) {
            val code = event.keyCode
            val opens = code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_SETTINGS || code == KeyEvent.KEYCODE_INFO ||
                (code == KeyEvent.KEYCODE_DPAD_UP && !TvKeys.controllerVisible)
            if (opens) {
                Logger.trace("TV", "Menu du lecteur ouvert à la télécommande", KeyEvent.keyCodeToString(code))
                menu()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
