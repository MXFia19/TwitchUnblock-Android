package com.mxfia19.twitchunblock.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Format
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.player.LiveLatency
import com.mxfia19.twitchunblock.player.PlaybackSession
import com.mxfia19.twitchunblock.player.PlayerSpeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.max

/**
 * Pose « flex » d'un pliable (une suggestion venue d'un pliable) : à moitié
 * ouvert, pli horizontal — téléphone à clapet entrouvert, ou pliable posé
 * comme un petit ordinateur. Le lecteur met alors la vidéo au-dessus du pli
 * et, dessous, le chat s'il est affiché, sinon les commandes de lecture
 * (FlexControls). Hors de cette pose, rien ne change. Le pli vient de
 * Jetpack WindowManager ; un appareil sans pli ne donne rien.
 */
data class FlexFold(
    /** Haut et bas du pli, en pixels dans la fenêtre (souvent égaux : pas d'épaisseur). */
    val top: Int,
    val bottom: Int,
)

/** Pli de la pose flex, suivi tant que l'activité est au premier plan ; null hors de cette pose. */
@Composable
fun rememberFlexFold(): FlexFold? {
    val activity = LocalContext.current as? Activity
    val flow = remember(activity) {
        activity?.let { WindowInfoTracker.getOrCreate(it).windowLayoutInfo(it) } ?: emptyFlow<WindowLayoutInfo>()
    }
    val info by flow.collectAsStateWithLifecycle<WindowLayoutInfo?>(initialValue = null)
    val fold = info?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull {
        it.state == FoldingFeature.State.HALF_OPENED && it.orientation == FoldingFeature.Orientation.HORIZONTAL
    }
    return fold?.let { FlexFold(it.bounds.top, it.bounds.bottom) }
}

/**
 * Commandes de lecture sous le pli, quand le chat est coupé ou absent : au
 * milieu, de gros boutons −10 s, lecture/pause, +10 s ; en bas, à portée de
 * doigt d'un appareil posé sur une table, la barre de progression et le
 * temps (VOD, clip) ou « Direct » pour revenir au bord (la barre de toute la
 * diffusion est au-dessus, avec les infos). Elles s'effacent au bout de
 * 3,5 s sans toucher ; toucher la zone noire les fait revenir (retour d'un
 * testeur, comme le lecteur iPhone).
 */
@Composable
fun FlexControls(session: PlaybackSession, modifier: Modifier = Modifier) {
    val player = session.player
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var ended by remember { mutableStateOf(false) }
    var lateMs by remember { mutableStateOf(0L) }
    LaunchedEffect(player, session.openCount) {
        while (true) {
            position = maxOf(0L, player.currentPosition)
            duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            ended = player.playbackState == Player.STATE_ENDED
            lateMs = if (session.isLive) LiveLatency.status(player)?.lateMs ?: 0L else 0L
            delay(500)
        }
    }
    // Affichées, et dernier toucher : chaque toucher relance les 3,5 s.
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val poke = { shown = true; touched = System.nanoTime() }
    LaunchedEffect(shown, touched, scrub != null) {
        if (shown && scrub == null) {
            delay(3_500)
            shown = false
        }
    }
    val ready = session.state is PlaybackSession.State.Ready
    val muted = rememberMuted(player)
    Box(modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (shown) shown = false else poke()
            }) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Grandes tuiles sur toute la hauteur libre : −10 s, lecture/pause (plus large), +10 s.
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlexTile(Modifier.weight(0.29f).fillMaxHeight(), AppState.t("multi_back10"), ready, { poke(); flexSeek(session, -1) }) {
                        Text("−10", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    val playing = session.isPlaying
                    val label = if (ended) "multi_replay" else if (playing) "multi_pause" else "multi_play"
                    FlexTile(Modifier.weight(0.42f).fillMaxHeight(), AppState.t(label), ready, { poke(); flexPlayPause(session, ended) }) {
                        Icon(if (ended) Icons.Filled.Refresh else if (playing) MediaIcons.pause else Icons.Filled.PlayArrow,
                             contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp))
                    }
                    FlexTile(Modifier.weight(0.29f).fillMaxHeight(), AppState.t("multi_fwd10"), ready, { poke(); flexSeek(session, 1) }) {
                        Text("+10", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                // Carte de progression (VOD, clip) ou « Direct » ; à droite, le son.
                Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(FlexTileBg)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!session.isLive && duration > 0) {
                            val at = scrub?.let { (it * duration).toLong() } ?: position
                            Text(Format.clock(at / 1000), color = TU.text, fontSize = 13.sp)
                            Slider(
                                value = scrub ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                                onValueChange = { scrub = it; poke() },
                                onValueChangeFinished = {
                                    scrub?.let {
                                        val target = (it * duration).toLong()
                                        Logger.trace("PLAYER", "Mode flex : barre de progression", Format.clock(target / 1000))
                                        player.seekTo(target)
                                    }
                                    scrub = null
                                    poke()
                                },
                                enabled = ready,
                                colors = SliderDefaults.colors(thumbColor = TU.primary, activeTrackColor = TU.primary, inactiveTrackColor = TU.line),
                                modifier = Modifier.weight(1f),
                            )
                            Text(Format.clock(duration / 1000), color = TU.muted, fontSize = 13.sp)
                        } else if (session.isLive && ready) {
                            // Au bord : pastille rouge ; en retard ou en pause, un toucher y ramène.
                            val behind = lateMs > 3_000 || !session.isPlaying
                            Text("● " + AppState.t("back_to_live"), color = if (behind) TU.muted else TU.live, fontSize = 15.sp,
                                 fontWeight = FontWeight.SemiBold,
                                 modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                     .clickable {
                                         poke()
                                         Logger.info("PLAYER", "Retour au direct", "mode flex · ${lateMs / 1000} s de retard")
                                         LiveLatency.goLive(player)
                                     }
                                     .padding(horizontal = 6.dp, vertical = 6.dp))
                            if (behind && lateMs > 3_000) {
                                Text("−" + Format.clock(lateMs / 1000), color = TU.muted, fontSize = 13.sp)
                            }
                        }
                    }
                    FlexTile(Modifier.size(58.dp), AppState.t("pb_mute"), true, {
                        poke()
                        player.volume = if (muted) 1f else 0f
                        Logger.trace("PLAYER", if (muted) "Son rendu (mode flex)" else "Son coupé (mode flex)")
                        PlayerUi.flash(AppState.t(if (muted) "player_unmuted" else "player_muted"))
                    }) {
                        Icon(if (muted) BrowseIcons.volumeOff else BrowseIcons.volumeUp, contentDescription = null,
                             tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

/** Gris des tuiles du mode flex, sur le noir du dessous du pli. */
private val FlexTileBg = Color.White.copy(alpha = 0.11f)

/** Tuile du mode flex : rectangle arrondi gris qui prend la place qu'on lui donne. */
@Composable
private fun FlexTile(modifier: Modifier, description: String, enabled: Boolean, onClick: () -> Unit,
                     content: @Composable () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(FlexTileBg).clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center) { content() }
}

/** Lecture ou pause ; une VOD finie repart du début. */
private fun flexPlayPause(session: PlaybackSession, ended: Boolean) {
    val p = session.player
    when {
        ended -> {
            p.seekTo(0)
            p.play()
        }
        p.isPlaying -> p.pause()
        else -> p.play()
    }
    Logger.trace("PLAYER", "Mode flex : lecture/pause", if (ended) "revoir depuis le début" else if (p.playWhenReady) "lecture demandée" else "pause demandée")
}

/** ±10 s, comme le double-toucher sur l'image (PlayerGestures.kt) : un
 *  direct recule au plus jusqu'au plus ancien instant qui tient et avance au
 *  plus jusqu'au bord ; une VOD reste entre le début et la fin. */
private fun flexSeek(session: PlaybackSession, side: Int) {
    val p = session.player
    val pos = p.currentPosition
    if (p.isCurrentMediaItemLive) {
        val edge = PlayerSpeed.liveEdgeMs(p) ?: return
        if (side < 0) {
            if (!p.isCurrentMediaItemSeekable) return
            // Enregistrement en cours (lu comme un direct) : rien ne disparaît, jusqu'au début.
            val floor = if (session.isLive) LiveLatency.oldestSafeMs(p) ?: 0L else 0L
            val target = max(floor, pos - 10_000)
            if (pos - target < 1_000) return
            p.seekTo(target)
        } else {
            if (pos >= edge - 1_000) return
            val target = pos + 10_000
            if (target >= edge - 1_500) LiveLatency.goLive(p) else p.seekTo(target)
        }
    } else {
        val d = p.duration
        if (d == C.TIME_UNSET || d <= 0) return
        val target = (pos + side * 10_000L).coerceIn(0L, max(0L, d - 500))
        if (kotlin.math.abs(target - pos) < 500) return
        p.seekTo(target)
    }
    PlayerUi.seekFlash(side * 10)
}
