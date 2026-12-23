package com.mxfia19.twitchunblock.ui

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.mxfia19.twitchunblock.chat.ChatClient
import com.mxfia19.twitchunblock.chat.ChatPrefs
import com.mxfia19.twitchunblock.chat.VodChat
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Format
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NetworkStatus
import com.mxfia19.twitchunblock.core.PlayerPrefs
import com.mxfia19.twitchunblock.core.Quality
import com.mxfia19.twitchunblock.download.Downloads
import com.mxfia19.twitchunblock.core.Features
import com.mxfia19.twitchunblock.events.LiveEvents
import com.mxfia19.twitchunblock.events.PinnedWatcher
import com.mxfia19.twitchunblock.events.RaidWatcher
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.player.PlaybackSession
import com.mxfia19.twitchunblock.points.ChannelPoints
import com.mxfia19.twitchunblock.web.ClipCreator
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Image du lecteur (PlayerView de Media3 et ses commandes), avec les gestes
 *  du lecteur : double-tap ±10 s, zoom, remplir l'écran (PlayerGestures.kt). */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(session: PlaybackSession, modifier: Modifier = Modifier, onFullscreen: (() -> Unit)? = null,
                 focusOnStart: Boolean = false, controls: Boolean = true) {
    // Chat posé sur l'image (paysage) : les commandes s'en écartent (ChatLayout.kt).
    val chatInset = LocalChatOverlayInset.current
    // Remplir l'écran : en paysage seulement, et pas l'image verticale (9:16
    // étirée à la largeur, il n'en restait qu'un quart). Passages coupés de la VOD sur la barre.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fill = PlayerPrefs.fillScreen.value && landscape && !session.vertical.on
    // Fond flou au lieu des bandes noires (AmbientBlur.kt) : plein écran
    // (paysage) avec les commandes, donc ni image dans l'image ni
    // mini-lecteur ; inutile avec « Remplir l'écran » ; jamais sur la TV.
    val context = LocalContext.current
    val tv = remember { isTelevision(context) }
    val ambient = PlayerPrefs.ambientBlur.value && controls && landscape && !fill && !PipState.active && !tv
    val muted = PlayerUi.markers?.takeIf { it.id == session.vodId }?.muted.orEmpty()
    AndroidView(
        factory = { ctx ->
            GesturePlayerView(ctx).apply {
                // Sans la vitesse dans la roue dentée : le menu ⋮ seul la règle (PlayerGestures.kt).
                usePlayer(session.player)
                setShowNextButton(false)
                setShowPreviousButton(false)
                setBackgroundColor(android.graphics.Color.BLACK)
                if (onFullscreen != null) setFullscreenButtonClickListener { onFullscreen() }
                if (focusOnStart) {
                    isFocusable = true
                    post { requestFocus() }
                }
            }
        },
        update = { view ->
            view.usePlayer(session.player)
            // Écran allumé pendant la lecture seulement (pas en pause, à la fin
            // ni sur une erreur) ; relu à chaque changement.
            view.keepScreenOn = session.isPlaying
            if (view.useController != controls) {
                view.useController = controls
                if (!controls) view.hideController()
            }
            view.bind(session, gestures = controls, fill = fill, muted = muted)
            view.setAmbient(ambient)
            view.insetControls(chatInset)
            // Série 6 : chapitres sur la barre (PlayerControls.kt), glissé vers
            // le bas pour réduire le lecteur (MiniPlayer.kt).
            view.showChapterMarks(if (controls) session.chapters else emptyList())
            view.onPullDown = if (controls) PlayerLeave.action else null
            // Glissé vers le haut : plein écran (l'image verticale l'est déjà presque).
            view.onPullUp = onFullscreen.takeIf { controls && !session.vertical.on }
        },
        // La session survit à l'écran : la vue retirée lâche le lecteur.
        onRelease = { view -> view.usePlayer(null) },
        modifier = modifier.background(Color.Black),
    )
}

/** Chargement (source essayée) ou erreur, par-dessus l'image. */
@Composable
fun PlayerOverlay(session: PlaybackSession, modifier: Modifier = Modifier) {
    when (val s = session.state) {
        is PlaybackSession.State.Loading -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = TU.primary)
            val step = s.step
            if (step != null) {
                Text(AppState.t("loading_source").replace("{s}", sourceName(step)), color = TU.muted, fontSize = 13.sp,
                     modifier = Modifier.padding(top = 8.dp))
            }
        }
        is PlaybackSession.State.Error -> Column(modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(AppState.t(s.key), color = TU.text, fontSize = 15.sp)
            Button(onClick = { session.retry() }, colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                   modifier = Modifier.padding(top = 10.dp)) { Text(AppState.t("retry")) }
        }
        PlaybackSession.State.Ready -> {}
    }
}

/** Nom d'une source dans la langue de l'app (src_as, src_twitch…, comme
 *  l'iPhone) ; l'identifiant faute de texte. */
fun sourceName(id: String): String {
    // Ma source et Mon proxy suivants : numérotés (« Mon proxy 2 »).
    com.mxfia19.twitchunblock.core.StreamPrefs.customSlot(id)?.takeIf { it > 1 }?.let { return AppState.t("src_custom") + " $it" }
    com.mxfia19.twitchunblock.core.MyProxy.slotOf(id)?.takeIf { it > 1 }?.let { return AppState.t("src_proxy") + " $it" }
    // Relais ajouté à distance : le nom de son pays.
    com.mxfia19.twitchunblock.core.LiveSourceList.name(id)?.let { return it }
    val key = "src_$id"
    val name = AppState.t(key)
    return if (name == key) id else name
}

/** Minuterie : libellés des durées proposées (minutes). */
val sleepChoices = listOf(15, 30, 45, 60, 120)

fun sleepLabel(minutes: Int): String = when (minutes) {
    60 -> AppState.t("sleep_hour")
    120 -> AppState.t("sleep_2hours")
    else -> "$minutes ${AppState.t("sleep_minutes")}"
}

/** Chat rejoué d'une VOD, ou d'un clip (sa VOD d'origine) : suit la position
 *  de lecture (ChatReplay.kt). */
@Composable
fun rememberVodChat(session: PlaybackSession, show: Boolean): VodChat? = rememberReplayChat(session, show)

/** Messages du chat rejoué (ChatReplay.kt) : la TV passe ses tailles. */
@Composable
fun VodChatList(chat: VodChat, modifier: Modifier = Modifier, emoteSize: Int? = null, fontSize: Int? = null,
                background: Color = TU.bg) = ReplayChatList(chat, modifier, emoteSize, fontSize, background)

/** Écran du lecteur ; la session est portée par PhoneApp (elle survit à un
 *  écran ouvert par-dessus). */
@Composable
fun PlayerScreen(session: PlaybackSession, nav: Navigator) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            (activity as? MainActivity)?.updatePip()
            // Luminosité réglée en glissant (PlayerGestures.kt) : celle du système hors du lecteur.
            resetPlayerBrightness(activity)
        }
    }
    // Android 12 et plus : passage automatique en image dans l'image tant que ça joue.
    LaunchedEffect(session.isPlaying) { (activity as? MainActivity)?.updatePip() }
    // Format de l'image changé (image verticale, autre flux) : la fenêtre le suit.
    DisposableEffect(session.player) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                (activity as? MainActivity)?.updatePip()
            }
        }
        session.player.addListener(listener)
        onDispose { session.player.removeListener(listener) }
    }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val pip = PipState.active
    // Pliable à moitié ouvert, pli horizontal (FlexMode.kt) : lu ici pour
    // les barres du système, utilisé plus bas (FlexPlayer).
    val flexFold = rememberFlexFold()
    val flex = flexFold != null
    // Plein écran en paysage : barres du système masquées (un glissement les
    // rappelle). En mode flex aussi : l'heure et sa bande poussaient la vidéo
    // vers le bas de la moitié haute (retour d'un testeur, comme YouTube).
    DisposableEffect(landscape, pip, flex) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        Logger.trace("PLAYER", "Orientation", (if (landscape) "paysage" else "portrait") + (if (pip) " · image dans l'image" else "") + if (flex) " · mode flex" else "")
        if (landscape || pip || flex) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Chat de la chaîne demandée dès l'ouverture : pas celui de la chaîne
    // d'avant le temps de la résolution (VOD de X puis direct de Y).
    val chatLogin = (session.request as? PlayRequest.Live)?.login?.lowercase()?.takeIf { it.isNotBlank() }
    val chat = remember(chatLogin) { chatLogin?.let { ChatClient(it, scope) } }
    DisposableEffect(chat) {
        // Identifiant sûr seulement une fois ce direct résolu (une VOD ou un
        // clip ne le change pas) ; sinon le ROOMSTATE de Twitch le donne.
        val resolved = session.state is PlaybackSession.State.Ready && session.channelLogin.equals(chatLogin, ignoreCase = true)
        chat?.start(if (resolved) session.channelId else null)
        onDispose { chat?.stop() }
    }
    // ChatBars.kt : le chat du direct attend l'image (lecteur principal seulement).
    ChatSyncFeeder(session, chat)
    val vodChat = rememberVodChat(session, AppState.showChat)

    // Direct : points de chaîne, événements, message épinglé, raids.
    val points = remember { ChannelPoints(scope) }
    val events = remember { LiveEvents(scope) }
    val pinned = remember { PinnedWatcher(scope) }
    val raids = remember { RaidWatcher(scope) }
    // Refermé au changement de chaîne (raid, autre direct) : le nouveau direct
    // s'ouvrait sur les récompenses de l'ancienne.
    var rewardsOpen by remember(chatLogin) { mutableStateOf(false) }
    val liveLogin = if (session.isLive && session.state is PlaybackSession.State.Ready) session.channelLogin else null
    val liveId = if (liveLogin != null) session.channelId else null
    DisposableEffect(liveLogin, liveId, WebSession.generation) {
        if (liveLogin != null && liveId != null) {
            points.load(liveLogin, liveId)
            events.start(liveLogin, liveId)
            pinned.start(liveId)
            if (Features.enableRaids.value) raids.start(liveId)
        }
        onDispose {
            points.stop()
            events.stop()
            pinned.stop()
            raids.stop()
        }
    }
    // Raid parti : on suit la chaîne raidée.
    LaunchedEffect(raids.joinTarget) {
        val target = raids.joinTarget ?: return@LaunchedEffect
        raids.joinTarget = null
        if (Features.enableRaids.value) nav.play(PlayRequest.Live(target))
    }
    // Clavier ouvert (saisie du chat) : infos sous la vidéo, barre des points
    // et bandeaux repliés, la place va à la barre de saisie et aux messages.
    // Sans ça, sur un petit écran ou avec plusieurs bandeaux, le chat n'avait
    // presque plus de hauteur et le texte tapé n'était plus visible.
    // derivedStateOf : une recomposition à l'ouverture et à la fermeture,
    // pas à chaque image de l'animation du clavier.
    val imeInsets = WindowInsets.ime
    val imeDensity = LocalDensity.current
    val typing by remember(imeInsets, imeDensity) { derivedStateOf { imeInsets.getBottom(imeDensity) > 0 } }
    LaunchedEffect(typing) {
        if (typing) Logger.trace("PLAYER", "Clavier ouvert", "infos et bandeaux repliés")
    }
    // `pointsShown` faux : barre des points masquée avec les infos sous la vidéo
    // (PlayerPrefs.autoHideInfo, portrait) ; bandeaux et épinglé restent.
    val extras: @Composable (Boolean) -> Unit = { pointsShown ->
        if (liveLogin != null && !typing) {
            LiveExtras(points, events, pinned, raids,
                       onJoinRaid = { nav.play(PlayRequest.Live(it)) },
                       onOpenRewards = { rewardsOpen = true; Logger.trace("POINTS", "Récompenses ouvertes", liveLogin) },
                       onWebLogin = { nav.push(Screen.WebLogin) },
                       pointsShown = pointsShown,
                       pointsModifier = Modifier.holdInfoOnTouch())
        }
    }
    // Paysage demandé par le bouton plein écran : Retour revient d'abord en
    // portrait, au lieu de fermer le lecteur.
    var forcedLandscape by remember { mutableStateOf(false) }
    val toggleFullscreen = {
        forcedLandscape = !landscape
        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                         else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        Logger.info("PLAYER", if (landscape) "Plein écran quitté (bouton)" else "Plein écran demandé (bouton)")
    }
    BackHandler(enabled = forcedLandscape && landscape) {
        Logger.trace("PLAYER", "Retour : plein écran quitté")
        forcedLandscape = false
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    // Vitesse, repères de la VOD, fiches du titre et de l'heure (PlayerAddons.kt).
    PlayerAddons(session, nav)

    // Image dans l'image : rien que la vidéo.
    if (pip) {
        VideoSurface(session, Modifier.fillMaxSize(), controls = false)
        return
    }

    // Fenêtre du clip : ici et pas dans le menu ⋮ (portrait seulement), pour
    // rester affichée en paysage au lieu de revenir plus tard sur un autre direct.
    ClipDialog(nav)
    // Téléchargement d'une VOD, son d'origine des passages coupés (MediaMenus.kt).
    MediaPlayerHost(session, nav)

    // Pliable à moitié ouvert, pli horizontal (FlexMode.kt) : la vidéo
    // au-dessus du pli ; dessous, le chat s'il est affiché, sinon les
    // commandes de lecture. Hors de cette pose, rien ne change.
    val flexBelow = when {
        flexFold == null -> null
        rewardsOpen && liveLogin != null -> "récompenses dessous"
        chat != null && AppState.showChat -> "chat dessous"
        vodChat != null -> "chat rejoué dessous"
        else -> "commandes dessous"
    }
    var flexWas by remember { mutableStateOf(false) }
    LaunchedEffect(flexFold, flexBelow) {
        if (flexFold != null) {
            flexWas = true
            Logger.info("PLAYER", "Mode flex activé", "pli à ${flexFold.top} px · $flexBelow")
        } else if (flexWas) {
            flexWas = false
            Logger.info("PLAYER", "Mode flex désactivé")
        }
    }
    if (flexFold != null) {
        FlexPlayer(session, nav, flexFold, chat, vodChat, liveLogin, rewardsOpen, { rewardsOpen = it }, points,
                   raids.raid, extras, toggleFullscreen)
        return
    }

    if (landscape) {
        // ChatLayout.kt : chat en colonne, posé sur l'image ou replié (bouton
        // du chat), largeur réglable à la poignée.
        LandscapePlayer(
            hasChat = (chat != null || vodChat != null) && AppState.showChat,
            // Disposition retenue pour la chaîne (LandscapeChatPrefs).
            login = session.channelLogin,
            video = {
                VideoSurface(session, Modifier.fillMaxSize(), onFullscreen = toggleFullscreen)
                PlayerOverlay(session, Modifier.align(Alignment.Center))
                StreamVideoOverlay(session)
                PlayerVideoOverlay(session)
                PlayerTopOverlay(session, nav, raids.raid)
            },
        ) { chatModifier, overlay ->
            if (chat != null) {
                Column(chatModifier) {
                    // Même condition qu'en portrait : pas de récompenses tant que
                    // le direct n'est pas prêt (celles de l'ancienne chaîne).
                    if (rewardsOpen && liveLogin != null) {
                        RewardsPanel(points, Modifier.weight(1f), chat = chat, onClose = { rewardsOpen = false }) { nav.push(Screen.WebLogin) }
                    } else {
                        extras(true)
                        ChatPanel(chat, Modifier.weight(1f), onOpenChannel = { nav.push(Screen.Channel(it)) }, translucent = overlay) {
                            nav.push(Screen.Login)
                        }
                    }
                }
            } else if (vodChat != null) {
                VodChatList(vodChat, chatModifier, background = if (overlay) Color.Black.copy(alpha = 0.45f) else TU.bg)
            }
        }
        return
    }

    // Carte de dave (21/11) : « Masquer les infos sous la vidéo » — barre de la
    // diffusion, ligne du titre et barre des points partent avec les commandes
    // du lecteur, le chat prend leur place (rememberInfoShown).
    val infoShown = rememberInfoShown(session)
    // Chat coupé (Réglages → Chat) : la vidéo prend la place du chat, centrée.
    val videoOnly = !AppState.showChat && !(rewardsOpen && liveLogin != null)
    Column(Modifier.fillMaxSize().background(TU.bg)) {
        Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()
            .then(if (videoOnly) Modifier.weight(1f) else Modifier.portraitVideoSize(session))) {
            VideoSurface(session, Modifier.fillMaxSize(), onFullscreen = toggleFullscreen)
            PlayerOverlay(session, Modifier.align(Alignment.Center))
            StreamVideoOverlay(session)
            PlayerVideoOverlay(session)
            PlayerTopOverlay(session, nav, raids.raid)
        }
        AnimatedVisibility(infoShown && !typing, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.holdInfoOnTouch()) {
                BroadcastBar(session)
                InfoBar(session, nav)
            }
        }
        when {
            rewardsOpen && liveLogin != null ->
                RewardsPanel(points, Modifier.weight(1f).navigationBarsPadding(), chat = chat, onClose = { rewardsOpen = false }) {
                    nav.push(Screen.WebLogin)
                }
            chat != null && AppState.showChat -> {
                extras(infoShown)
                ChatPanel(chat, Modifier.weight(1f).navigationBarsPadding().imePadding(),
                          onOpenChannel = { nav.push(Screen.Channel(it)) }) { nav.push(Screen.Login) }
            }
            vodChat != null -> VodChatList(vodChat, Modifier.weight(1f).navigationBarsPadding())
            videoOnly -> {
                extras(infoShown)
                Spacer(Modifier.navigationBarsPadding())
            }
            else -> {
                extras(infoShown)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Infos sous la vidéo à montrer en portrait. Toujours, sauf réglage
 *  « Masquer les infos sous la vidéo » : alors avec les commandes du lecteur
 *  (toucher la vidéo), en pause, avant que la lecture soit prête, menu des
 *  qualités ou ⋮ ouvert, et 4 s après un toucher sur elles (holdInfoOnTouch). */
@Composable
private fun rememberInfoShown(session: PlaybackSession): Boolean {
    if (!PlayerPrefs.autoHideInfo.value) return true
    val holdUntil = PlayerUi.infoHoldUntil
    var now by remember { mutableStateOf(SystemClock.uptimeMillis()) }
    // Réveil à la fin du délai : relu pour cacher.
    LaunchedEffect(holdUntil) {
        val wait = holdUntil - SystemClock.uptimeMillis()
        if (wait > 0) delay(wait)
        now = SystemClock.uptimeMillis()
    }
    return PlayerUi.controlsVisible || PlayerUi.qualityMenuOpen || PlayerUi.moreMenuOpen ||
        !session.isPlaying || session.state !is PlaybackSession.State.Ready || now < holdUntil
}

/** Un toucher sur les infos (barre, titre, points) les garde quelques
 *  secondes, sans le prendre aux boutons dessous. */
private fun Modifier.holdInfoOnTouch(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            PlayerUi.holdInfo()
        }
    }
}

/**
 * Lecteur en pose flex (FlexMode.kt) : la vidéo occupe la moitié au-dessus
 * du pli ; dessous, les infos puis, comme en portrait, le chat (ou le chat
 * rejoué, les récompenses) ; chat coupé ou absent, les commandes de lecture
 * (FlexControls) à la place du vide. Quelle que soit l'orientation : un
 * téléphone à clapet est en portrait, un grand pliable posé en paysage.
 */
@Composable
private fun FlexPlayer(session: PlaybackSession, nav: Navigator, fold: FlexFold, chat: ChatClient?, vodChat: VodChat?,
                       liveLogin: String?, rewardsOpen: Boolean, setRewardsOpen: (Boolean) -> Unit,
                       points: ChannelPoints, raid: com.mxfia19.twitchunblock.events.RaidInfo?,
                       extras: @Composable (Boolean) -> Unit, toggleFullscreen: () -> Unit) {
    val density = LocalDensity.current
    // Haut du lecteur dans la fenêtre : le pli y est donné en coordonnées de la fenêtre.
    var rootTop by remember { mutableStateOf(0) }
    val infoShown = rememberInfoShown(session)
    BoxWithConstraints(Modifier.fillMaxSize().background(TU.bg)
        .onGloballyPositioned { rootTop = it.positionInWindow().y.roundToInt() }) {
        val heightPx = constraints.maxHeight
        // Pli gardé entre 30 et 70 % du cadre : la vidéo et le dessous restent utilisables.
        val topPx = (fold.top - rootTop).coerceIn((heightPx * 0.3f).roundToInt(), (heightPx * 0.7f).roundToInt())
        val hingePx = (fold.bottom - fold.top).coerceIn(0, heightPx / 10)
        val chatBelow = (rewardsOpen && liveLogin != null) || (chat != null && AppState.showChat) || vodChat != null
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(with(density) { topPx.toDp() }).background(Color.Black).statusBarsPadding()) {
                VideoSurface(session, Modifier.fillMaxSize(), onFullscreen = toggleFullscreen)
                PlayerOverlay(session, Modifier.align(Alignment.Center))
                StreamVideoOverlay(session)
                PlayerVideoOverlay(session)
                PlayerTopOverlay(session, nav, raid)
            }
            if (hingePx > 0) Spacer(Modifier.fillMaxWidth().height(with(density) { hingePx.toDp() }).background(Color.Black))
            // Sans chat, la place ne manque pas : les infos restent.
            AnimatedVisibility(infoShown || !chatBelow, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.holdInfoOnTouch()) {
                    BroadcastBar(session)
                    // Un chat à montrer (direct, ou VOD : son chat rejoué) : le
                    // bouton du chat l'allume (il prend la place des commandes
                    // sous le pli) ou le coupe (les commandes reviennent).
                    InfoBar(session, nav, onChat = if (chat != null || !session.isLive) {
                        {
                            val on = !AppState.showChat
                            AppState.updateShowChat(on)
                            Logger.info("PLAYER", if (on) "Mode flex : chat affiché" else "Mode flex : chat coupé")
                            PlayerUi.flash(AppState.t(if (on) "chat_mode_shown" else "chat_mode_hidden"))
                        }
                    } else null)
                }
            }
            when {
                rewardsOpen && liveLogin != null ->
                    RewardsPanel(points, Modifier.weight(1f).navigationBarsPadding(), chat = chat, onClose = { setRewardsOpen(false) }) {
                        nav.push(Screen.WebLogin)
                    }
                chat != null && AppState.showChat -> {
                    extras(infoShown)
                    ChatPanel(chat, Modifier.weight(1f).navigationBarsPadding().imePadding(),
                              onOpenChannel = { nav.push(Screen.Channel(it)) }) { nav.push(Screen.Login) }
                }
                vodChat != null -> VodChatList(vodChat, Modifier.weight(1f).navigationBarsPadding())
                else -> {
                    extras(true)
                    FlexControls(session, Modifier.weight(1f).navigationBarsPadding())
                }
            }
        }
    }
}

@Composable
private fun InfoBar(session: PlaybackSession, nav: Navigator, onChat: (() -> Unit)? = null) {
    var quality by remember { mutableStateOf(false) }
    // Menu ouvert : les infos ne partent pas avec les commandes (rememberInfoShown).
    DisposableEffect(quality) {
        PlayerUi.qualityMenuOpen = quality
        onDispose { PlayerUi.qualityMenuOpen = false }
    }
    Row(Modifier.fillMaxWidth().background(TU.surface).padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Avatar(session.avatar, 36.dp, Modifier.focusCard({ session.channelLogin?.let { nav.push(Screen.Channel(it)) } }))
        Spacer(Modifier.width(10.dp))
        // Titre souvent coupé : le toucher ouvre sa fiche (titre en entier…).
        Column(Modifier.weight(1f).clickable { PlayerUi.infoOpen = true }) {
            Text(session.title.ifEmpty { session.channelName ?: "" }, color = TU.text, fontSize = 14.sp,
                 fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val parts = mutableListOf<String>()
            session.channelName?.let { parts += it }
            if (session.isLive) {
                if (session.game.isNotEmpty()) parts += session.game
                parts += "● " + Format.viewers(session.viewers)
                Format.uptime(session.startedAt)?.let { parts += it }
            }
            // Relu chaque seconde : le compte à rebours avance (PlayerAddons.kt).
            sleepLeft(session)?.let { parts += "⏾ " + Format.clock(it) }
            Text(parts.joinToString(" · "), color = TU.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            TextButton(onClick = { quality = true }, enabled = session.qualities.isNotEmpty()) {
                Text(session.quality?.let { Quality.label(it, AppState.lang, session.currentMaster.variants) } ?: "—", color = TU.text, fontSize = 13.sp)
            }
            DropdownMenu(expanded = quality, onDismissRequest = { quality = false }) {
                for (q in session.qualities) {
                    DropdownMenuItem(
                        text = { Text(Quality.label(q, AppState.lang, session.currentMaster.variants) + if (q == session.quality) "  ✓" else "") },
                        onClick = {
                            quality = false
                            session.selectQuality(q)
                        },
                    )
                }
                // Sous les qualités d'un direct : délai mis par la chaîne, qualité
                // unique (chaîne sans transcodage), comme le site et l'iPhone.
                if (session.isLive) {
                    val delaySec = com.mxfia19.twitchunblock.player.LiveLatency.channelDelay(session.player)
                    if (delaySec > 0) {
                        DropdownMenuItem(text = { Text(AppState.t("channel_delay_note").replace("{s}", "$delaySec"), color = TU.muted, fontSize = 12.sp) },
                                         onClick = {}, enabled = false)
                    }
                    if (session.qualities.count { !it.contains("audio", ignoreCase = true) && !it.equals("auto", ignoreCase = true) } == 1) {
                        DropdownMenuItem(text = { Text(AppState.t("q_source_only"), color = TU.muted, fontSize = 12.sp) },
                                         onClick = {}, enabled = false)
                    }
                }
                // Source du direct, à choisir (MediaMenus.kt, série 6).
                LiveSourceMenuItems(session) { quality = false }
            }
        }
        // Mode flex : afficher ou couper le chat (FlexPlayer).
        if (onChat != null) {
            val shown = AppState.showChat
            IconButton(onClick = onChat) {
                Icon(MediaIcons.chat, contentDescription = AppState.t(if (shown) "chat_mode_hidden" else "chat_mode_shown"),
                     tint = if (shown) TU.primary else TU.text, modifier = Modifier.size(22.dp))
            }
        }
        MoreMenu(session, nav)
        IconButton(onClick = { nav.pop() }) {
            Icon(Icons.Filled.Close, contentDescription = AppState.t("close"), tint = TU.text)
        }
    }
}

/** Menu ⋮ : partager, créer un clip (direct), minuterie, téléchargement
 *  (VOD), multi-live (direct). */
@Composable
private fun MoreMenu(session: PlaybackSession, nav: Navigator) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var open by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(0) }   // 0 : menu, 1 : minuterie, 3 : chapitres, 4 : vitesse
    DisposableEffect(open) {
        PlayerUi.moreMenuOpen = open
        onDispose { PlayerUi.moreMenuOpen = false }
    }
    Box {
        IconButton(onClick = { page = 0; open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = null, tint = TU.text)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            when (page) {
                // Série 6 (SleepTimer.kt) : durées, autre durée, temps restant, +15 min.
                1 -> SleepMenuItems(SessionSleep(session)) { open = false }
                4 -> SpeedMenuPage(session) { open = false }
                3 -> {
                    for (c in session.chapters) {
                        DropdownMenuItem(
                            text = { Text(Format.clock(c.start.toLong()) + "  " + c.title.ifEmpty { "—" }) },
                            onClick = {
                                open = false
                                Logger.trace("PLAYER", "Chapitre choisi", Format.clock(c.start.toLong()))
                                session.seekTo((c.start * 1000).toLong())
                            },
                        )
                    }
                }
                else -> {
                    // Partager : la VOD à la position en cours, la chaîne, le clip.
                    if (shareUrl(session) != null) {
                        val at = if (session.request is PlayRequest.Vod) "  " + Format.clock(shareSeconds(session)) else ""
                        DropdownMenuItem(text = { Text(AppState.t("share") + at) }, onClick = {
                            open = false
                            shareUrl(session)?.let { shareViaSheet(context, it) }
                        })
                    }
                    // Direct (pas son rembobinage) : un clip de l'image affichée.
                    val live = session.request as? PlayRequest.Live
                    if (live != null && session.state is PlaybackSession.State.Ready &&
                        !com.mxfia19.twitchunblock.core.NoAccount.active) {
                        DropdownMenuItem(text = { Text(AppState.t("clip_create")) }, onClick = {
                            open = false
                            ClipCreator.start(live.login, System.currentTimeMillis() - liveLatency(session))
                        })
                    }
                    DropdownMenuItem(
                        text = { Text(AppState.t("sleep_timer") + (session.sleepAt?.let { "  ✓" } ?: "")) },
                        onClick = { page = 1 },
                    )
                    // Vitesse, aller à une heure, compresseur audio (PlayerAddons.kt).
                    PlayerMenuExtras(session, onSpeed = { page = 4 }) { open = false }
                    ClipMenuItems(session, nav) { open = false }
                    val vod = session.vodId
                    if (vod != null && !session.isOffline && session.state is PlaybackSession.State.Ready) {
                        val saved = Downloads.find(vod)
                        // Enregistrement d'un direct encore en cours (playlist sans
                        // fin) : la copie serait partielle, lue hors ligne comme un direct figé.
                        val p = session.player
                        if (saved == null && p.isCurrentMediaItemDynamic && p.duration != C.TIME_UNSET) {
                            DropdownMenuItem(text = { Text(AppState.t("fl_dl_after_live"), color = TU.muted, fontSize = 13.sp) },
                                             onClick = {}, enabled = false)
                        } else DropdownMenuItem(
                            text = { Text(if (saved != null) AppState.t("dl_section") + "  ✓" else AppState.t("dl_download")) },
                            // Qualité, partie, son d'origine, chat : DownloadDialog (série 6).
                            onClick = {
                                open = false
                                if (saved != null) nav.tab(Screen.Library) else MediaUi.downloadOpen = true
                                if (saved == null) Logger.trace("DOWNLOAD", "Fenêtre de téléchargement ouverte", vod)
                            },
                        )
                    }
                    if (session.chapters.isNotEmpty()) {
                        DropdownMenuItem(text = { Text(AppState.t("chapters") + " (${session.chapters.size})") }, onClick = { page = 3 })
                    }
                    val dvr = session.dvrVideoId
                    if (session.isLive && dvr != null) {
                        DropdownMenuItem(text = { Text(AppState.t("rewind")) }, onClick = {
                            open = false
                            Logger.info("PLAYER", "Rembobinage du direct", "${session.channelLogin} · VOD $dvr")
                            session.open(PlayRequest.Vod(dvr, session.title, session.channelLogin, rewind = true))
                        })
                    }
                    val rewound = session.request as? PlayRequest.Vod
                    val back = rewound?.channel
                    if (rewound != null && rewound.rewind && back != null) {
                        DropdownMenuItem(text = { Text(AppState.t("rewind_back")) }, onClick = {
                            open = false
                            Logger.info("PLAYER", "Rembobinage quitté : retour au direct", back)
                            session.open(PlayRequest.Live(back))
                        })
                    }
                    // Multi-live : le direct, ou la VOD (série 6, reprise à sa position).
                    if (session.isLive || session.request is PlayRequest.Vod) {
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text(AppState.t("multi_add")) },
                                         onClick = { open = false; nav.multi(if (session.isLive) session.channelLogin else session.vodId) })
                    }
                    // Chromecast (CastUi.kt) : choisir un appareil, ou arrêter la diffusion.
                    if (session.isLive && session.state is PlaybackSession.State.Ready) {
                        val casting = com.mxfia19.twitchunblock.cast.CastManager.device != null
                        DropdownMenuItem(text = { Text(AppState.t(if (casting) "st_cast_stop" else "st_cast")) }, onClick = {
                            open = false
                            if (casting) com.mxfia19.twitchunblock.cast.CastManager.stop()
                            else {
                                Logger.trace("CAST", "Choix d'un appareil", session.channelLogin)
                                com.mxfia19.twitchunblock.cast.CastManager.openPicker(context)
                            }
                        })
                    }
                    // Autre lecteur et lien du flux (ShareClip.kt), comme « Ouvrir
                    // dans VLC / Infuse » et « Copier le lien » de l'iPhone et du site.
                    externalStreamUrl(session)?.let { url ->
                        DropdownMenuItem(text = { Text(AppState.t("open_other_player")) }, onClick = {
                            open = false
                            openInOtherPlayer(context, url, session.title.ifEmpty { session.channelName ?: "TwitchUnblock" })
                        })
                        DropdownMenuItem(text = { Text(AppState.t("copy_stream_link")) }, onClick = {
                            open = false
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(url))
                            Logger.trace("PLAYER", "Lien du flux copié", session.channelLogin ?: session.vodId)
                            PlayerUi.flash(AppState.t("copied"), 2_000)
                        })
                    }
                    // Signaler un bug ou une idée depuis le lecteur, comme l'iPhone ; il reste dessous.
                    DropdownMenuItem(text = { Text(AppState.t("feedback")) }, onClick = { open = false; nav.push(Screen.Feedback) })
                }
            }
        }
    }
}

/** Retard de l'image affichée sur le direct (ms) : mesuré par le lecteur,
 *  sinon 5 s, celui d'un direct ordinaire. */
private fun liveLatency(session: PlaybackSession): Long {
    val offset = session.player.currentLiveOffset
    return if (offset != C.TIME_UNSET && offset > 0) offset else 5_000L
}

