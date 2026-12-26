package com.mxfia19.twitchunblock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.BrowsePrefs
import com.mxfia19.twitchunblock.core.Category
import com.mxfia19.twitchunblock.core.Config
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.player.PlaybackSession
import com.mxfia19.twitchunblock.player.PlayerHolder
import kotlinx.coroutines.CoroutineScope

/** Écrans du téléphone. Les quatre onglets, puis les pages empilées. */
sealed class Screen {
    object Home : Screen()
    object Discover : Screen()
    object Search : Screen()
    object Following : Screen()
    object Library : Screen()
    object Settings : Screen()
    object Login : Screen()
    object Logs : Screen()
    object Feedback : Screen()
    object WebLogin : Screen()
    object Drops : Screen()
    object PointsTracker : Screen()
    /** Rétrospective Twitch (session web), comme l'iPhone et le site. */
    object Recap : Screen()
    object Hidden : Screen()
    /** Personnaliser l'app : onglets, accueil (SettingsBrowse). */
    object Customize : Screen()
    data class FeedbackThread(val id: String) : Screen()
    data class Channel(val login: String) : Screen()
    data class CategoryPage(val category: Category) : Screen()
    data class Player(val request: PlayRequest) : Screen()
    /** Multi-live, avec une première chaîne (ou vide). */
    data class MultiLive(val first: String?) : Screen()
}

class Navigator {
    // Onglet au lancement : Personnaliser l'app (l'accueil par défaut).
    val stack = mutableStateListOf<Screen>(BrowseTabs.startScreen())
    val current: Screen get() = stack.last()
    /** Série 6 : lecteur réduit (mini-lecteur), sorti de la pile ; sa lecture
     *  continue sous les pages et les onglets (MiniPlayer.kt). */
    private val miniState = androidx.compose.runtime.mutableStateOf<Screen.Player?>(null)
    var mini: Screen.Player?
        get() = miniState.value
        set(v) { miniState.value = v }
    /** Taille de la pile où le lecteur, réduit par une page ouverte depuis
     *  lui, revient en grand (MiniPlayer.kt). */
    var reopenAt: Int? = null

    fun push(s: Screen) {
        minimizeUnder(s)
        stack.add(s)
        Logger.trace("NAV", "Page ouverte", "${navName(s)} · pile ${stack.size}")
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val gone = stack.removeAt(stack.lastIndex)
        reopenAfterPop()
        Logger.trace("NAV", "Page fermée", "${navName(gone)} → ${navName(current)} · pile ${stack.size}")
        return true
    }

    fun tab(s: Screen) {
        keepPlaying()
        stack.clear()
        stack.add(s)
        Logger.trace("NAV", "Onglet", navName(s) + if (mini != null) " · mini-lecteur" else "")
    }

    /** Une lecture remplace celle en cours (un seul lecteur à la fois). */
    fun play(request: PlayRequest) {
        val replaced = stack.lastOrNull { it is Screen.Player || it is Screen.MultiLive } ?: mini
        Logger.info("NAV", "Lecture demandée", playName(request) + (replaced?.let { " · remplace ${navName(it)}" } ?: ""))
        dropMini()
        stack.removeAll { it is Screen.Player || it is Screen.MultiLive }
        stack.add(Screen.Player(request))
        // Même lecture redemandée (notification, widget) : la session reste la
        // même et rien ne la relance ; en erreur ou finie, elle repart.
        val session = PlayerHolder.current
        if (session != null && session.request == request &&
            (session.state is PlaybackSession.State.Error || session.player.playbackState == androidx.media3.common.Player.STATE_ENDED)) {
            session.retry()
        }
        // Le même direct, rembobiné (son enregistrement joue à sa place) :
        // retour au direct, c'est lui qu'on demande.
        val rewound = session?.request as? PlayRequest.Vod
        if (session != null && request is PlayRequest.Live && rewound?.rewind == true &&
            session.channelLogin.equals(request.login, ignoreCase = true)) {
            session.open(request)
        }
    }

    /** Multi-live à la place de la lecture en cours. */
    fun multi(first: String?) {
        Logger.info("NAV", "Multi-live ouvert", first?.let { "@$it" } ?: "vide")
        dropMini()
        stack.removeAll { it is Screen.Player || it is Screen.MultiLive }
        stack.add(Screen.MultiLive(first))
    }
}

@Composable
fun PhoneApp(nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = remember { HomeModel(scope) }
    val search = remember { SearchModel(scope) }
    val following = remember { FollowingModel(scope) }
    val screen = nav.current
    BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
    // Pages de la pile : défilement, onglet et modèles gardés pendant qu'une
    // autre est ouverte par-dessus (comme la pile de l'iPhone), oubliés quand
    // elles en sortent (une page rouverte repart de zéro).
    val pages = rememberSaveableStateHolder()
    val models = remember { HashMap<String, PageModels>() }
    val keys = nav.stack.mapIndexed { i, s -> pageKey(i, s) }
    val stacked = remember { ArrayList<String>() }
    SideEffect {
        for (k in stacked) if (k !in keys) {
            pages.removeState(k)
            models.remove(k)
        }
        stacked.clear()
        stacked.addAll(keys)
    }

    // Lecture principale, portée ici et non par l'écran du lecteur : elle
    // continue sous une fiche chaîne, la connexion ou la session web, et
    // reprend telle quelle au retour (rembobinage compris). Réduite en
    // mini-lecteur pour un onglet ; arrêtée quand le lecteur est fermé (✕)
    // ou remplacé (autre lecture, multi-live).
    val playing = (nav.stack.filterIsInstance<Screen.Player>().lastOrNull() ?: nav.mini)?.request
    val session = remember(playing != null) { if (playing != null) PlaybackSession(context, scope) else null }
    DisposableEffect(session) { onDispose { session?.release() } }
    // Lecture déjà ouverte par la session (VOD suivante de « Tout lire », lancée
    // même app en arrière-plan) : pas relue.
    LaunchedEffect(session, playing) { if (session != null && playing != null && session.request != playing) session.open(playing) }
    // « Tout lire » : VOD suivante de la playlist à la fin de celle-ci (PlayQueue.kt).
    PlayQueueEffect(session, nav)
    // Multi-live, porté ici aussi : ses tuiles restent (en pause) sous la
    // connexion ouverte depuis son chat, au lieu d'être perdues au retour.
    val multiOpen = nav.stack.any { it is Screen.MultiLive }
    val multi = remember(multiOpen) { if (multiOpen) MultiLiveModel(context, scope) else null }
    DisposableEffect(multi) { onDispose { multi?.release() } }

    UpdatePrompt()
    BrowseEffects()
    // Série 6 (MiniPlayer.kt) : lecteur réduit, minuterie, son seul en
    // arrière-plan, reprise au retour du réseau, fin du direct, faible latence.
    if (MiniPlayerHost(session, nav)) return
    if (screen is Screen.Player && session != null) {
        PlayerScreen(session, nav)
        return
    }
    if (screen is Screen.MultiLive && multi != null) {
        Box(Modifier.fillMaxSize().background(TU.bg).statusBarsPadding()) { MultiLiveScreen(multi, screen.first, nav) }
        return
    }
    val isTab = BrowseTabs.isTab(screen)
    // Écran large (tablette, pliable ouvert, paysage) : onglets en colonne à gauche.
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 700
    Scaffold(
        containerColor = TU.bg,
        topBar = { if (isTab) TopBar(screen, nav) },
        bottomBar = {
          androidx.compose.foundation.layout.Column {
            // Série 6 : lecture réduite, au-dessus des onglets (MiniPlayer.kt).
            if (session != null && nav.mini != null) MiniPlayerBar(session, nav, tabsBelow = isTab && !wide)
            if (isTab && !wide) {
                NavigationBar(containerColor = TU.surface) {
                    // Ordre et onglets masqués : Personnaliser l'app.
                    for (key in com.mxfia19.twitchunblock.core.BrowsePrefs.visibleTabs) {
                        TabItem(BrowseTabs.screen(key), BrowseTabs.icon(key), BrowseTabs.labelKey(key), screen, nav)
                    }
                }
            }
          }
        },
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {
          if (isTab && wide) BrowseTabRail(screen, nav)
          Box(Modifier.weight(1f).fillMaxSize()) {
            val key = keys.last()
            pages.SaveableStateProvider(key) {
            CompositionLocalProvider(LocalPageModels provides models.getOrPut(key) { PageModels(scope) }) {
            when (screen) {
                Screen.Home -> HomeScreen(home, nav)
                Screen.Discover -> DiscoverScreen(nav)
                Screen.Search -> SearchScreen(search, nav)
                Screen.Following -> FollowingScreen(following, nav)
                Screen.Library -> LibraryScreen(nav)
                Screen.Settings -> SettingsScreen(nav)
                Screen.Login -> LoginScreen(nav)
                Screen.Logs -> LogsScreen(nav)
                Screen.Feedback -> FeedbackScreen(nav)
                Screen.WebLogin -> WebLoginScreen(nav)
                Screen.Drops -> DropsScreen(nav)
                Screen.PointsTracker -> PointsTrackerScreen(nav)
                Screen.Recap -> RecapScreen(nav)
                Screen.Hidden -> HiddenScreen(nav)
                Screen.Customize -> CustomizeScreen(nav)
                is Screen.FeedbackThread -> FeedbackThreadScreen(screen.id, nav)
                is Screen.Channel -> ChannelScreen(screen.login, nav)
                is Screen.CategoryPage -> CategoryScreen(screen.category, nav)
                is Screen.Player, is Screen.MultiLive -> {}
            }
            }
            }
            // Multi-live en préparation : « Regarder » (MultiPicks.kt, série 6).
            MultiPickBar(nav, Modifier.align(Alignment.BottomCenter))
          }
        }
    }
}

/** Écran pour le journal : son nom et ce qu'il montre (chaîne, catégorie,
 *  VOD), jamais de donnée perso. */
internal fun navName(s: Screen): String = when (s) {
    is Screen.Channel -> "Channel @" + s.login
    is Screen.CategoryPage -> "CategoryPage " + s.category.name + " (" + s.category.id + ")"
    is Screen.FeedbackThread -> "FeedbackThread " + s.id
    is Screen.Player -> "Player " + playName(s.request)
    is Screen.MultiLive -> "MultiLive" + (s.first?.let { " @$it" } ?: "")
    else -> s.javaClass.simpleName
}

/** Lecture pour le journal : type, chaîne, identifiant de VOD ou de clip. */
internal fun playName(r: PlayRequest): String = when (r) {
    is PlayRequest.Live -> "Live @" + r.login
    is PlayRequest.Vod -> "Vod " + r.id + (r.channel?.let { " @$it" } ?: "") +
        (if (r.startMs >= 0) " · départ ${r.startMs / 1000} s" else "") + (if (r.rewind) " · rembobinage" else "")
    is PlayRequest.Clip -> "Clip " + r.slug
    is PlayRequest.Download -> "Download " + r.vodId
    is PlayRequest.Recovered -> "Recovered " + r.stream.streamId + " @" + r.stream.login
}

/** Clé d'une page de la pile : sa place et ce qu'elle montre (texte simple,
 *  gardé dans l'état sauvegardé de l'activité). */
private fun pageKey(index: Int, s: Screen): String = "$index:" + when (s) {
    is Screen.Channel -> "channel:" + s.login
    is Screen.CategoryPage -> "category:" + s.category.id
    is Screen.FeedbackThread -> "thread:" + s.id
    else -> s.javaClass.name
}

/** Modèles d'une page de la pile (chaîne, catégorie), gardés tant qu'elle y
 *  reste : au retour d'un live ou d'un clip, rien n'est relu. Portée de
 *  l'app : un chargement n'est pas coupé quand une page passe dessous. */
class PageModels(val scope: CoroutineScope) {
    val map = HashMap<String, Any>()
}

val LocalPageModels = staticCompositionLocalOf<PageModels?> { null }

/** Modèle d'une page : celui gardé pour sa place dans la pile (téléphone),
 *  sinon créé avec la portée de l'écran (TV). */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T : Any> rememberPageModel(name: String, create: (CoroutineScope) -> T): T {
    val page = LocalPageModels.current
    val own = rememberCoroutineScope()
    return remember(page, name) {
        if (page != null) page.map.getOrPut(name) { create(page.scope) } as T else create(own)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(
    target: Screen, icon: ImageVector, key: String, current: Screen, nav: Navigator,
) {
    NavigationBarItem(
        selected = current == target,
        // Onglet déjà affiché : sa liste remonte en haut.
        onClick = { if (current != target) nav.tab(target) else TabTop.request(target) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(AppState.t(key)) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = TU.primary, selectedTextColor = TU.primary,
            indicatorColor = TU.primaryDim, unselectedIconColor = TU.muted, unselectedTextColor = TU.muted,
        ),
    )
}

@Composable
private fun TopBar(screen: Screen, nav: Navigator) {
    val title = when (screen) {
        Screen.Discover -> AppState.t("tab_discover")
        Screen.Search -> AppState.t("tv_search")
        Screen.Following -> AppState.t("tv_following")
        Screen.Library -> AppState.t("dl_section")
        else -> AppState.t("tab_home")
    }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = TU.text, fontSize = 24.sp, fontWeight = FontWeight.Bold,
             maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        // Discord et Ko-fi à côté de « Signaler un bug », comme l'iPhone et le site.
        // Confirmation avant d'ouvrir : un toucher par mégarde (boutons collés
        // au bouton bug) n'ouvre plus rien.
        val uri = rememberSafeUriHandler()
        var confirmLink by remember { mutableStateOf<Pair<String, String>?>(null) }
        // Chacun masquable (Réglages → Personnaliser → En-tête) ; ils restent dans les Réglages.
        if (BrowsePrefs.showsHeader("discord")) {
            IconButton(onClick = { confirmLink = "Discord" to Config.DISCORD_URL }) {
                Icon(TopBarIcons.discord, contentDescription = AppState.t("discord_join"), tint = TU.text)
            }
        }
        if (BrowsePrefs.showsHeader("kofi")) {
            IconButton(onClick = { confirmLink = "Ko-fi" to Config.KOFI_URL }) {
                Icon(TopBarIcons.coffee, contentDescription = AppState.t("kofi_support"), tint = TU.text)
            }
        }
        confirmLink?.let { (name, url) ->
            AlertDialog(
                onDismissRequest = { confirmLink = null },
                title = { Text(AppState.t("open_link_confirm").replace("{c}", name)) },
                // Où mène le lien (discord.gg/…, ko-fi.com/…).
                text = { Text(url.removePrefix("https://")) },
                confirmButton = {
                    TextButton(onClick = { confirmLink = null; uri.openUri(url) }) {
                        Text(AppState.t("open_link_go"), color = TU.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmLink = null }) { Text(AppState.t("cancel"), color = TU.text) }
                },
                containerColor = TU.surface,
                titleContentColor = TU.text,
                textContentColor = TU.muted,
            )
        }
        // Signaler un bug ou proposer une idée ; pastille : réponse non lue.
        if (BrowsePrefs.showsHeader("feedback")) Box {
            IconButton(onClick = { nav.push(Screen.Feedback) }) {
                Icon(Icons.Filled.Create, contentDescription = AppState.t("feedback"), tint = TU.text)
            }
            if (com.mxfia19.twitchunblock.feedback.Feedback.unreadCount > 0) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape).background(TU.live))
            }
        }
        val user = AppState.user
        if (user != null) {
            Avatar(user.avatar, 32.dp, Modifier.clickable { nav.push(Screen.Settings) })
            Spacer(Modifier.width(8.dp))
        } else {
            IconButton(onClick = { nav.push(Screen.Settings) }) {
                Icon(Icons.Filled.Settings, contentDescription = AppState.t("settings"), tint = TU.text)
            }
        }
    }
}

/** Icônes de la barre du haut : Discord au trait (même dessin que le site et
 *  l'iPhone), Ko-fi = tasse (« local_cafe » de Material, absent du jeu de base). */
private object TopBarIcons {
    val discord by lazy {
        ImageVector.Builder("discord", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                addPathNodes("M8.5 7.5c2.3-.7 4.7-.7 7 0M7.5 16.5c2.8 1 6.2 1 9 0" +
                    "M15.5 17.5l1 2c2.5-.8 4-2 5-3.5 0-4-1-7.5-3-10.5-1.3-.6-2.6-1-4-1.2l-.6 1.2" +
                    "M8.5 17.5l-1 2c-2.5-.8-4-2-5-3.5 0-4 1-7.5 3-10.5 1.3-.6 2.6-1 4-1.2l.6 1.2"),
                stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
            // Les yeux (ronds de 1,2 tracés en 2 sur le site : 2,2 de rayon).
            .addPath(
                addPathNodes("M9 10.3a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4z" +
                    "M15 10.3a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4z"),
                fill = SolidColor(Color.Black),
            )
            .build()
    }
    val coffee by lazy {
        ImageVector.Builder("coffee", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                addPathNodes("M20,3H4v10c0,2.21 1.79,4 4,4h6c2.21,0 4,-1.79 4,-4v-3h2c1.11,0 2,-0.9 2,-2V5" +
                    "c0,-1.11 -0.89,-2 -2,-2zM20,8h-2V5h2v3zM4,19h16v2H4z"),
                fill = SolidColor(Color.Black),
            )
            .build()
    }
}

/** En-tête des pages empilées : retour et titre. */
@Composable
fun PageHeader(title: String, nav: Navigator, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { nav.pop() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppState.t("back"), tint = TU.text)
        }
        Text(title, color = TU.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
             modifier = Modifier.weight(1f))
        actions()
    }
}
