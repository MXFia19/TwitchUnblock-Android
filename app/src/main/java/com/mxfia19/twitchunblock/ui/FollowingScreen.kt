package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.core.ChannelBrief
import com.mxfia19.twitchunblock.core.Hidden
import com.mxfia19.twitchunblock.core.Pins
import com.mxfia19.twitchunblock.core.Recommendations
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Chaînes suivies (compte Twitch et appareil) : en direct d'abord, puis
 *  hors ligne de la plus récente à la plus ancienne. Partagé avec la TV. */
class FollowingModel(private val scope: CoroutineScope) {
    var channels by mutableStateOf<List<ChannelBrief>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var loadedAt = 0L
    private var loadedFor: String? = null

    val isEmptySetup: Boolean get() = AppState.user == null && AppState.localFollows.isEmpty()

    /** « Chaînes live pour toi » (Recommendations), telles que Twitch les
     *  donne ; à afficher avec forYouShown(). Vide : section cachée. */
    var forYou by mutableStateOf<List<ChannelBrief>>(emptyList())
        private set
    private var forYouJob: Job? = null

    /** Recommandations relues avec les suivies (gardées 5 min par
     *  Recommendations) ; sans réponse, l'ancienne liste reste. */
    fun loadForYou() {
        if (!Recommendations.enabled) {
            forYou = emptyList()
            return
        }
        if (forYouJob?.isActive == true) return
        forYouJob = scope.launch { Recommendations.forYou()?.let { forYou = it } }
    }

    /** Rien à lister : ni compte ni suivi sur l'appareil, ou aucune chaîne
     *  suivie (pas pendant un chargement ni après une panne). */
    val showsMessage: Boolean get() = isEmptySetup || (channels.isEmpty() && !loading && !failed)

    /** Pour toi, sans les chaînes suivies (compte, appareil, épinglées) ni
     *  ce qui est masqué. */
    fun forYouShown(): List<ChannelBrief> =
        Recommendations.shown(forYou, channels.map { it.login.lowercase() }.toSet(), followed = true)

    fun load(force: Boolean = false) {
        loadForYou()
        val who = (AppState.user?.id ?: "") + "|" + AppState.localFollows.joinToString(",")
        if (!force && who == loadedFor && System.currentTimeMillis() - loadedAt < 120_000) return
        if (loading) return
        if (force) Logger.trace("FOLLOWING", "Actualisation demandée")
        loading = true
        failed = false
        scope.launch {
            // Suivis du compte pas lus (réseau, jeton refusé) : un échec, pas
            // « aucune chaîne suivie » avec les seuls suivis de l'appareil.
            val account = if (AppState.user != null) BrowseApi.followedLogins() else emptyList()
            val briefs = account?.let { BrowseApi.channelsByLogins((AppState.localFollows + it.map { l -> l.lowercase() }).distinct()) }
            // Compte (ou suivis de l'appareil) changé pendant le chargement :
            // la liste n'est plus la bonne, relue pour le compte d'à présent
            // (la demande faite entre-temps avait été ignorée).
            val now = (AppState.user?.id ?: "") + "|" + AppState.localFollows.joinToString(",")
            if (now != who) {
                loading = false
                load(force = true)
                return@launch
            }
            if (briefs == null) {
                // Liste d'un autre compte : pas gardée.
                if (loadedFor?.substringBefore("|") != (AppState.user?.id ?: "")) channels = emptyList()
                failed = channels.isEmpty()
                Logger.warn("FOLLOWING", "Chaînes suivies non chargées",
                    (if (account == null) "suivis du compte illisibles" else "fiches des chaînes illisibles") +
                        (if (failed) "" else " · ancienne liste gardée"))
            } else {
                if (briefs.isEmpty()) Logger.info("FOLLOWING", "Aucune chaîne suivie", if (AppState.user != null) "compte et appareil" else "appareil")
                channels = briefs.distinctBy { it.login }.sortedWith(compareByDescending<ChannelBrief> { it.stream != null }
                    .thenByDescending { it.stream?.viewers ?: 0 }
                    .thenByDescending { it.lastEnd ?: 0L })
                loadedAt = System.currentTimeMillis()
                loadedFor = who
            }
            loading = false
        }
    }
}

@Composable
fun FollowingScreen(model: FollowingModel, nav: Navigator) {
    LaunchedEffect(AppState.user?.id, AppState.localFollows.size) { model.load() }
    // Réglage, langue ou session web changés : les recommandations suivent.
    LaunchedEffect(Recommendations.enabled, AppState.lang, WebSession.active) { model.loadForYou() }
    val recs = model.forYouShown()
    // Aucune suivie : un message à leur place, les recommandations dessous.
    val message = model.showsMessage
    // Tirer pour relire la liste (sinon gardée 2 min), messages compris.
    RefreshBox(loading = model.loading, onRefresh = { model.load(force = true) }) {
        when {
            message && recs.isEmpty() -> PullableBox { FollowingMessage(model, nav) }
            !message && model.loading && model.channels.isEmpty() -> LoadingBox()
            model.failed -> PullableBox {
                MessageBox(AppState.t("err_network"), action = AppState.t("retry")) { model.load(force = true) }
            }
            else -> {
                // Épinglées en tête (en direct, puis hors ligne) ; deux colonnes sur tablette.
                // « Chaînes live pour toi » entre les directs et les chaînes hors ligne,
                // comme la colonne de Twitch.
                val sorted = Pins.sortBriefs(model.channels)
                val live = sorted.filter { it.stream != null }
                val offline = sorted.filter { it.stream == null }
                val grid = rememberLazyGridState()
                TabTop.Listen(Screen.Following) { grid.animateScrollToItem(0) }
                LazyVerticalGrid(columns = BrowseGrid.rows, state = grid, modifier = Modifier.fillMaxSize()) {
                    if (message) item(key = "message", span = FullSpan) { FollowingMessage(model, nav) }
                    items(live, key = { it.login }) { b -> PinnableChannelRow(b, nav) }
                    if (recs.isNotEmpty()) {
                        item(key = "fy-title", span = FullSpan) { SectionTitle(AppState.t("reco_for_you")) }
                        items(recs, key = { "fy-" + it.login }) { b -> RecommendedRow(b, nav) }
                        if (offline.isNotEmpty()) {
                            item(key = "off-title", span = FullSpan) { SectionTitle(AppState.t("offline_channels")) }
                        }
                    }
                    items(offline, key = { it.login }) { b -> PinnableChannelRow(b, nav) }
                }
            }
        }
    }
}

/** Aucune chaîne suivie à montrer, ou pas de quoi en avoir. */
@Composable
private fun FollowingMessage(model: FollowingModel, nav: Navigator) {
    when {
        // « Sans compte Twitch » : seulement les suivis de l'appareil.
        model.isEmptySetup && com.mxfia19.twitchunblock.core.NoAccount.active ->
            MessageBox(AppState.t("ap_following_empty_local"))
        model.isEmptySetup -> MessageBox(AppState.t("following_empty"), action = AppState.t("tv_login")) { nav.push(Screen.Login) }
        else -> MessageBox(AppState.t("following_none"))
    }
}

/** Direct recommandé par Twitch (pour toi, regardent aussi) : un toucher
 *  ouvre le direct ; appui long : voir la chaîne, ou la masquer (elle sort
 *  des recommandations et des listes). `onOpen` : avant d'ouvrir (fiche du
 *  lecteur à fermer). */
@Composable
fun RecommendedRow(b: ChannelBrief, nav: Navigator, onOpen: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ChannelRow(b, onLongClick = { menu = true }) {
            Logger.trace("RECO", "Direct recommandé ouvert", b.login)
            onOpen()
            nav.play(PlayRequest.Live(b.login))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(AppState.t("see_channel")) }, onClick = {
                menu = false
                onOpen()
                nav.push(Screen.Channel(b.login))
            })
            DropdownMenuItem(text = { Text(AppState.t("hide_channel")) }, onClick = {
                menu = false
                Hidden.hideChannel(b.login, b.name)
                Logger.info("MASQUÉS", "Chaîne masquée", b.login)
            })
        }
    }
}

/** Chaîne suivie : appui long pour l'épingler en tête des suivies, ou l'en retirer. */
@Composable
private fun PinnableChannelRow(b: ChannelBrief, nav: Navigator) {
    var menu by remember { mutableStateOf(false) }
    val pinned = Pins.isPinned(b.login)
    Box {
        ChannelRow(b, pinned = pinned, onLongClick = { menu = true }) { nav.push(Screen.Channel(b.login)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(AppState.t(if (pinned) "unpin_streamer" else "pin_streamer")) },
                             onClick = { menu = false; Pins.toggle(b.login) })
        }
    }
}
