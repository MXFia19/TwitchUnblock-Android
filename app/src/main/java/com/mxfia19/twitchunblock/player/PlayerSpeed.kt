package com.mxfia19.twitchunblock.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Lang
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.PlayerPrefs
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Vitesse de la lecture principale du téléphone, comme l'iPhone : 0,25× à 2×
 * sur les VODs (retenue d'une VOD à l'autre) et les clips (repartent à 1×).
 * Un direct joue à 1×, sauf pour rattraper le bord après un recul voulu
 * (double-tap, barre) : la vitesse retenue jusqu'au bord, puis 1×.
 * L'enregistrement d'un direct en cours lu en accéléré repasse à 1× près de
 * son bord, et retrouve sa vitesse une fois la lecture reculée.
 * Ni la TV ni le multi-live : seul PlayerAddons (lecteur du téléphone) l'appelle.
 */
object PlayerSpeed {
    /** Même liste que l'iPhone et le site ; 2× au plus. */
    val all = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

    private enum class Kind { LIVE, VOD, CLIP }

    private var kind = Kind.LIVE

    /** Vitesse telle qu'elle joue (affichée avec les commandes). */
    var current by mutableStateOf(1f)
        private set

    /** Direct reculé en train d'être rattrapé en accéléré. */
    var catchingUp by mutableStateOf(false)
        private set

    /** Appui long sur l'image en cours : 2× le temps de l'appui (beginBoost). */
    var boosting by mutableStateOf(false)
        private set

    private var clipSpeed = 1f
    /** Bord d'un enregistrement en cours rattrapé : 1× jusqu'à ce que la lecture s'en éloigne. */
    private var edgeHeld = false
    /** Direct reculé exprès : le bord est à rattraper. */
    private var liveHeld = false
    /** Lecture à laquelle la vitesse a été posée : l'écran du lecteur recomposé
     *  (retour d'une fiche chaîne) ne la remet pas à zéro. */
    private var lastRequest: PlayRequest? = null
    private var lastPlayer: WeakReference<Player>? = null
    /** Lecture dont la vitesse a été annoncée au lancement. */
    private var announced: PlayRequest? = null

    /** Vitesse retenue des VODs (réglage), aussi celle du rattrapage d'un direct. */
    val vodSpeed: Float get() = nearest(PlayerPrefs.vodSpeed.value / 100f)

    fun nearest(v: Float): Float = if (!v.isFinite() || v <= 0f) 1f else all.minBy { abs(it - v) }

    /** « 1,5× » : virgule en français, espagnol, russe et italien ; point en
     *  anglais, en japonais et en chinois. */
    fun label(v: Float): String {
        val s = if (v % 1f == 0f) v.toInt().toString() else v.toString()
        val dot = AppState.lang == Lang.EN || AppState.lang == Lang.JA || AppState.lang == Lang.ZH_HANT
        return (if (dot) s else s.replace('.', ',')) + "×"
    }

    /** Nom dans le menu : « Normale » pour 1×. */
    fun name(v: Float): String = if (v == 1f) AppState.t("speed_normal") else label(v)

    /** « Vitesse 1,5× », annoncé au changement. */
    fun flashText(v: Float): String = AppState.t("speed") + " " + name(v)

    /** Vitesses du menu : en direct, de 1× à 2× (rattrapage). */
    fun choices(live: Boolean): List<Float> = if (live) all.filter { it >= 1f } else all

    /** Vitesse cochée dans le menu. */
    val selected: Float
        get() = when (kind) {
            Kind.CLIP -> clipSpeed
            Kind.LIVE -> vodSpeed
            Kind.VOD -> if (edgeHeld) 1f else vodSpeed
        }

    /** Nouvelle lecture (ou la même, l'écran recomposé) : la vitesse qui lui revient. */
    fun onOpen(player: Player, req: PlayRequest) {
        if (req === lastRequest && player === lastPlayer?.get()) {
            apply(player, wanted())
            return
        }
        lastRequest = req
        lastPlayer = WeakReference(player)
        kind = when (req) {
            is PlayRequest.Live -> Kind.LIVE
            is PlayRequest.Clip -> Kind.CLIP
            else -> Kind.VOD
        }
        clipSpeed = 1f
        edgeHeld = false
        liveHeld = false
        catchingUp = false
        boosting = false
        apply(player, wanted())
    }

    /** Lecture lancée (image là) à une autre vitesse que 1× : texte à annoncer,
     *  une fois par lecture ; null sinon. Comme l'iPhone. */
    fun launchNotice(req: PlayRequest): String? {
        if (req === announced || req is PlayRequest.Live || current == 1f) return null
        announced = req
        return flashText(current)
    }

    /** Appui long sur l'image, comme l'iPhone (fb_mx2aancv) : 2× tant que le
     *  doigt reste posé, puis la vitesse d'avant. VOD, clip, ou direct reculé
     *  (rattrapé en 2× jusqu'au bord) ; pas en pause, pas déjà à 2×, pas au
     *  bord d'un enregistrement en cours. La vitesse retenue ne change pas. */
    fun beginBoost(player: Player): Boolean {
        if (boosting || player !== lastPlayer?.get() || !player.isPlaying || current >= 2f) return false
        when (kind) {
            Kind.LIVE -> { val behind = liveBehindMs(player) ?: return false; if (behind <= 3_000) return false }
            Kind.VOD -> if (edgeHeld || nearGrowingEdge(player)) return false
            Kind.CLIP -> {}
        }
        boosting = true
        apply(player, 2f)
        Logger.info("PLAYER", "Appui long : lecture en 2×", "×$current")
        return true
    }

    /** Doigt levé, ou appui arrêté (bord, écran quitté) : la vitesse d'avant. */
    fun endBoost(player: Player) {
        if (!boosting) return
        boosting = false
        if (player === lastPlayer?.get()) apply(player, wanted())
    }

    /** Enregistrement d'un direct en cours lu à moins de 20 s de son bord. */
    private fun nearGrowingEdge(player: Player): Boolean {
        val d = player.duration
        if (!player.isCurrentMediaItemDynamic || d == C.TIME_UNSET || d <= 0) return false
        return d - player.currentPosition < 20_000
    }

    private fun wanted(): Float = when (kind) {
        Kind.LIVE -> if (catchingUp) vodSpeed else 1f
        Kind.CLIP -> clipSpeed
        Kind.VOD -> if (edgeHeld) 1f else vodSpeed
    }

    private fun apply(player: Player, v: Float) {
        current = v
        if (player.playbackParameters.speed != v) player.setPlaybackSpeed(v)
    }

    /** Vitesse choisie dans le menu ⋮ ; vrai si elle s'applique tout de suite
     *  (à annoncer) : en direct, seulement pendant un rattrapage. */
    fun choose(player: Player, v: Float): Boolean {
        boosting = false
        val s = nearest(v)
        if (kind == Kind.CLIP) {
            clipSpeed = s
        } else {
            edgeHeld = false
            if (s != vodSpeed) {
                PlayerPrefs.vodSpeed.set((s * 100).roundToInt())
                Logger.info("PLAYER", "Vitesse des VODs", "×$s")
            }
        }
        // Direct : ramenée à 1×, le rattrapage s'arrête là.
        if (kind == Kind.LIVE && catchingUp && s <= 1f) catchingUp = false
        apply(player, wanted())
        return kind != Kind.LIVE || catchingUp
    }

    /** Écran du lecteur quitté (fiche chaîne par-dessus) : plus de relevé
     *  toutes les 0,5 s, donc plus rien en accéléré qui finirait au bord. */
    fun onHidden(player: Player) {
        if (player !== lastPlayer?.get()) return
        endBoost(player)
        if (catchingUp) {
            catchingUp = false
            liveHeld = false
            apply(player, 1f)
        } else if (kind == Kind.VOD && !edgeHeld && current > 1f && player.isCurrentMediaItemDynamic) {
            // Rendue par tick() au retour, loin du bord de l'enregistrement.
            edgeHeld = true
            apply(player, 1f)
        }
    }

    /** Saut dans la lecture (barre, double-tap, retour au bord) : un direct
     *  reculé de plus de 3 s l'a été exprès. */
    fun onSeek(player: Player) {
        if (kind != Kind.LIVE) return
        val behind = liveBehindMs(player) ?: return
        liveHeld = behind > 3_000
        // Revenu près du bord : plus rien à rattraper.
        if (!liveHeld && catchingUp) {
            catchingUp = false
            apply(player, 1f)
        }
    }

    /** Toutes les 0,5 s (PlayerAddons) : rattrapage d'un direct, bord d'un
     *  enregistrement en cours. Renvoie le texte à annoncer, sinon null. */
    fun tick(player: Player): String? {
        // Appui long (2×) : rien d'autre ne touche à la vitesse ; il s'arrête
        // au bord du direct ou de l'enregistrement en cours.
        if (boosting) {
            if (kind == Kind.LIVE) {
                val behind = liveBehindMs(player)
                if (behind != null && behind <= 1_500) {
                    boosting = false
                    catchingUp = false
                    liveHeld = false
                    apply(player, 1f)
                    backToLive(player)
                    Logger.info("PLAYER", "Direct rattrapé : vitesse normale")
                    return AppState.t("speed_caught_up")
                }
            } else if (kind == Kind.VOD && nearGrowingEdge(player)) {
                endBoost(player)
            }
            return null
        }
        when (kind) {
            Kind.LIVE -> {
                val behind = liveBehindMs(player)
                if (catchingUp) {
                    if (behind != null && behind <= 1_500) {
                        catchingUp = false
                        liveHeld = false
                        apply(player, 1f)
                        // Retard normal du direct repris : celui du recul n'est
                        // plus tenu par le lecteur.
                        backToLive(player)
                        Logger.info("PLAYER", "Direct rattrapé : vitesse normale")
                        return AppState.t("speed_caught_up")
                    }
                } else if (liveHeld && vodSpeed > 1f && player.isPlaying && behind != null && behind > 6_000) {
                    catchingUp = true
                    apply(player, vodSpeed)
                    Logger.info("PLAYER", "Direct reculé : rattrapage en accéléré", "×$vodSpeed")
                    return flashText(vodSpeed)
                }
            }
            Kind.VOD -> {
                // Enregistrement d'un direct en cours (playlist sans fin) : en
                // accéléré, on finit par rattraper son bord.
                val d = player.duration
                val growing = player.isCurrentMediaItemDynamic && d != C.TIME_UNSET && d > 0
                val left = if (growing) d - player.currentPosition else Long.MAX_VALUE
                if (!edgeHeld && growing && vodSpeed > 1f && left < 20_000) {
                    edgeHeld = true
                    apply(player, 1f)
                    Logger.info("PLAYER", "Bord de l'enregistrement rattrapé : vitesse normale")
                    return AppState.t("speed_caught_up")
                }
                // Écart avec le seuil d'au-dessus : pas d'oscillation près du bord.
                if (edgeHeld && left > 45_000) {
                    edgeHeld = false
                    apply(player, vodSpeed)
                    return flashText(vodSpeed)
                }
            }
            Kind.CLIP -> {}
        }
        return null
    }

    /** Faible latence (LiveLatency) qui tient ce lecteur : son contrôleur. */
    private fun lowLatencyOf(player: Player): LiveLatency.Controller? =
        LiveLatency.active?.takeIf { it.player === player }

    /** Retour à la position normale du direct : celle de la faible latence
     *  quand elle tient le lecteur (le point par défaut d'ExoPlayer est plus
     *  loin du bord, on y reculait d'une dizaine de secondes), sinon le point
     *  par défaut. */
    private fun backToLive(player: Player) {
        if (lowLatencyOf(player)?.goLive() != true) player.seekToDefaultPosition()
    }

    /** Position (ms) à `behindMs` derrière la position normale du direct,
     *  même base que liveBehindMs ; null hors direct (PlaybackSession.keepLiveDelay). */
    fun livePositionBehind(player: Player, behindMs: Long): Long? {
        if (!player.isCurrentMediaItemLive) return null
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        val w = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
        val normal = lowLatencyOf(player)?.liveBehind()
        val dur = w.durationMs
        if (normal != null && dur != C.TIME_UNSET && dur > 0) return maxOf(0L, dur - normal - behindMs)
        val edge = w.defaultPositionMs
        return if (edge == C.TIME_UNSET) null else maxOf(0L, edge - behindMs)
    }

    /** Retard sur le bord du direct au-delà du retard normal (ms) ; null hors direct.
     *  Faible latence active : par rapport à SA position normale (fin de la
     *  fenêtre moins LiveLatency.liveBehind), pas à la cible d'ExoPlayer, plus
     *  loin du bord : il fallait reculer de ~15 s pour que le rattrapage et la
     *  mémoire du recul se déclenchent (AN-50, analyse du 29/11). */
    fun liveBehindMs(player: Player): Long? {
        if (!player.isCurrentMediaItemLive) return null
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        val w = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
        val normal = lowLatencyOf(player)?.liveBehind()
        val dur = w.durationMs
        if (normal != null && dur != C.TIME_UNSET && dur > 0) return (dur - player.currentPosition) - normal
        val target = w.liveConfiguration?.targetOffsetMs ?: C.TIME_UNSET
        val offset = player.currentLiveOffset
        if (offset != C.TIME_UNSET && target != C.TIME_UNSET) return offset - target
        val edge = w.defaultPositionMs
        return if (edge == C.TIME_UNSET) null else edge - player.currentPosition
    }

    /** Bord du direct dans la fenêtre (ms), là où le lecteur le tient ; null hors direct. */
    fun liveEdgeMs(player: Player): Long? {
        if (!player.isCurrentMediaItemLive) return null
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        val edge = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window()).defaultPositionMs
        return if (edge == C.TIME_UNSET) null else edge
    }
}
