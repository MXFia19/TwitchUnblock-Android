package com.mxfia19.twitchunblock.player

import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Features
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.LiveApi
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.Master
import com.mxfia19.twitchunblock.core.Quality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ═══════════════════════════════════════════════════════════════════════════
//  Pauses pub du direct : l'autre source, sinon le flux autoplay de Twitch,
//  le temps de la pause.
//
//  D'abord l'autre source du direct (Twitch officiel, ou le second relais (Moldavie)
//  si c'est déjà Twitch officiel), dans la qualité jouée : Twitch coud ses
//  pubs par séance, et une pause sur une source manque souvent à l'autre
//  (fb_mxj2xmid). Gardée seulement si le bord de sa playlist est sans pub ;
//  sinon le flux autoplay, comme avant.
//
//  Le lecteur d'aperçu de Twitch (« autoplay » : platform « android », sans
//  Device-ID) ne va pas au-delà de 360p, mais Twitch n'y coud presque jamais
//  de pub : mesuré les 08 et 09/12, il était sans pub pendant 301 des 304
//  pubs d'un jeton « embed » ouvert en même temps (nuit) et 125 sur 125
//  (après-midi). Pendant une pause pub de la source en cours, la lecture
//  passe dessus comme pour l'image verticale (swapMaster : ni recherche des
//  sources ni nouvel écran), puis revient, dans la qualité d'avant, quand le
//  bord de la source d'avant est de nouveau sans pub. S'il a une pub lui
//  aussi, rien ne change (bandeau, son coupé). Comme l'iPhone (MainTabView,
//  startAdBackup) et le site (adbackup.js). Réglage Features.adBackup.
// ═══════════════════════════════════════════════════════════════════════════

/** Une par lecture principale (PlaybackSession), remise à zéro à chaque
 *  ouverture (reset). */
class AdBackup(private val session: PlaybackSession, private val scope: CoroutineScope) {
    /** Source d'avant la pause : sa liste, son nom, sa qualité. */
    private class Before(val master: Master, val source: String?, val quality: String?)

    private var before: Before? = null
    /** Liste de l'autre source ou du flux autoplay jouée (comparée à celle du
     *  lecteur : une autre source, l'image verticale ou un autre direct l'a
     *  peut-être remplacée). */
    private var backup: Master? = null
    /** L'autre source jouée (« twitch », « bg »), null pour le flux autoplay. */
    private var alt: String? = null
    private var busy = false
    /** Plus de flux autoplay pour ce direct (pubs revenues après les retours). */
    private var off = false
    private var lastTry = 0L
    private var lastReturn = 0L
    private var quickAds = 0
    private var returnJob: Job? = null
    private var waitingPlay = false
    /** Lecture : une recherche lancée pour une autre est ignorée à son retour. */
    private var gen = 0

    init {
        // Bandeau de pause pub (secondes restantes, relu chaque seconde). Le
        // veilleur est créé ici, pas dans snapshotFlow : sa création lance son
        // tour de lecture, qui écrit son état (interdit dans l'instantané en
        // lecture seule de snapshotFlow).
        val watcher = session.adBreaks
        scope.launch {
            snapshotFlow { watcher.remaining }.collect { left -> if (left != null && left > 0) onAdBreak(left) }
        }
        // Lecture reprise : retour en attente, ou pause arrivée pendant la pause.
        scope.launch {
            snapshotFlow { session.isPlaying }.collect { playing -> if (playing) onPlay() }
        }
    }

    /** Le lecteur joue-t-il l'autre source ou le flux autoplay ? */
    val onBackup: Boolean
        get() {
            val b = backup ?: return false
            if (session.currentMaster === b) return true
            forget()
            return false
        }

    /** Nouvelle ouverture (autre direct, Réessayer) : tout repart de zéro. */
    fun reset() {
        gen++
        forget()
        busy = false
        off = false
        lastTry = 0L
        lastReturn = 0L
        quickAds = 0
    }

    /** Image verticale demandée pendant la pause : elle prend la place, sans
     *  retour prévu ; rend la source d'avant (celle où revenir), null hors
     *  pause. */
    fun leave(): Pair<Master, String?>? {
        val b = before ?: return null
        val on = onBackup
        forget()
        return if (on) Pair(b.master, b.source) else null
    }

    private fun onAdBreak(left: Int) {
        if (!Features.adBackup.value || busy || off || onBackup) return
        if (!session.isLive || session.state !is PlaybackSession.State.Ready) return
        // Flux du compte (abonné, Turbo : pas de pub) et image verticale : sans.
        if (session.source == "account" || session.vertical.on) return
        // En pause : la reprise s'en charge (onPlay).
        if (!session.player.playWhenReady) return
        val login = session.channelLogin?.lowercase() ?: return
        val now = SystemClock.elapsedRealtime()
        // Une recherche toutes les 20 s au plus : une pause sans flux propre ne
        // relance pas une demande à chaque seconde du compte à rebours.
        if (lastTry != 0L && now - lastTry < RETRY_MS) return
        busy = true
        lastTry = now
        val g = gen
        val main = session.currentMaster
        val src = session.source
        val quality = session.quality
        val lowLatency = AppState.lowLatency
        scope.launch {
            var set = Master()
            var altSrc: String? = null
            var wait: Int? = null
            // 1. L'autre source, dans la qualité jouée.
            val other = LiveApi.alternate(login, src, lowLatency)
            if (g != gen) return@launch
            if (other != null) {
                val w = edgeLink(other.first, quality)?.let { u -> AdBreakWatcher.edgeAdWait(Http.get(u, timeout = 3)?.takeIf { it.ok }?.body, edgeWindow()) }
                when {
                    w == 0 -> {
                        set = other.first
                        altSrc = other.second
                        wait = 0
                    }
                    w == null -> Logger.warn("PUB", "Autre source injoignable", other.second)
                    else -> Logger.info("PUB", "Pub aussi sur l'autre source", other.second)
                }
            }
            // 2. Sinon le flux autoplay, 360p au plus.
            if (altSrc == null && g == gen) {
                set = LiveApi.autoplay(login, lowLatency)
                val url = if (set.isEmpty) null else edgeLink(set, null)
                wait = url?.let { u -> AdBreakWatcher.edgeAdWait(Http.get(u, timeout = 3)?.takeIf { it.ok }?.body, edgeWindow()) }
            }
            if (g != gen) return@launch
            busy = false
            if (wait == null) {
                Logger.warn("PUB", "Flux autoplay injoignable", "pub gardée")
                return@launch
            }
            if (wait > 0) {
                Logger.info("PUB", "Pub aussi sur le flux autoplay", "pub gardée")
                return@launch
            }
            // Pause finie pendant la recherche, ou lecture changée entre-temps.
            val stillLeft = session.adBreaks.remaining
            if (stillLeft == null || session.currentMaster !== main || session.source == "account" || session.vertical.on ||
                !session.player.playWhenReady || onBackup || !Features.adBackup.value) return@launch
            // Pub revenue moins de 30 s après un retour : la pause n'était pas
            // finie, ou Twitch en remet. Deux fois de suite : plus de flux
            // autoplay pour ce direct (chaque bascule recharge l'image).
            val t = SystemClock.elapsedRealtime()
            if (lastReturn != 0L && t - lastReturn < QUICK_AD_MS) {
                if (++quickAds >= 2) {
                    off = true
                    Logger.warn("PUB", "Pubs répétées après le retour", "plus de flux autoplay pour ce direct")
                    return@launch
                }
            } else {
                quickAds = 0
            }
            before = Before(main, src, quality)
            alt = altSrc
            if (altSrc != null) {
                // L'autre source, dans la qualité jouée ; son nom dans le menu
                // des sources et les pubs de /stats, le temps de la pause.
                session.swapMaster(set, altSrc, prefer = quality)
                backup = session.currentMaster
                notice("ad_alt_on", AppState.t("ad_alt_on").replace("{s}", sourceLabel(altSrc)))
                Logger.info("PUB", "Pause pub : autre source", "$altSrc · ${label()} · $stillLeft s")
            } else {
                // Son seul (arrière-plan) : gardé, le flux autoplay l'a aussi.
                session.swapMaster(set, src, prefer = quality?.takeIf { Quality.isAudio(it) })
                backup = session.currentMaster
                val q = label()
                notice("hq_ad_fallback", AppState.t("hq_ad_fallback").replace("{q}", q))
                Logger.info("PUB", "Pause pub : flux autoplay de Twitch", "$q · $stillLeft s")
            }
            scheduleReturn((stillLeft + 2) * 1000L)
        }
    }

    private fun onPlay() {
        if (onBackup) {
            if (waitingPlay) {
                waitingPlay = false
                scheduleReturn(1_000L)
            }
            return
        }
        val left = session.adBreaks.remaining
        if (left != null && left > 0) onAdBreak(left)
    }

    /** Retour à la source d'avant, `delayMs` plus tard, quand le bord de sa
     *  playlist est sans pub (fin de la pause, et pas de pub annoncée après
     *  coup). Vingt vérifications au plus, puis retour quand même : la pub
     *  restante y est annoncée et son son coupé, comme sans ce réglage. En
     *  pause : plus de vérification, la reprise les relance (onPlay). */
    private fun scheduleReturn(delayMs: Long) {
        returnJob?.cancel()
        val g = gen
        returnJob = scope.launch {
            delay(delayMs)
            var checks = 0
            while (g == gen && onBackup) {
                if (!session.player.playWhenReady) {
                    waitingPlay = true
                    return@launch
                }
                if (++checks > MAX_CHECKS) {
                    Logger.warn("PUB", "Pub toujours là après 20 vérifications", "retour à la source d'avant")
                    back()
                    return@launch
                }
                val b = before ?: return@launch
                val url = edgeLink(b.master, b.quality)
                val wait = url?.let { u -> AdBreakWatcher.edgeAdWait(Http.get(u, timeout = 4)?.takeIf { it.ok }?.body, edgeWindow()) }
                if (g != gen || !onBackup) return@launch
                when {
                    wait == null -> delay(UNREADABLE_MS)
                    wait > 0 -> {
                        val s = minOf(wait + 1, 30)
                        Logger.info("PUB", "Pub encore au bord de la source d'avant", "nouvel essai dans $s s")
                        delay(s * 1000L)
                    }
                    else -> {
                        back()
                        return@launch
                    }
                }
            }
        }
    }

    /** Fin de la pause pub : la source d'avant, dans sa qualité. */
    private fun back() {
        val b = before ?: return
        val wasAlt = alt != null
        before = null
        backup = null
        alt = null
        waitingPlay = false
        lastReturn = SystemClock.elapsedRealtime()
        session.swapMaster(b.master, b.source, prefer = b.quality)
        if (wasAlt) b.source?.let { notice("ad_alt_back", AppState.t("ad_alt_back").replace("{s}", sourceLabel(it))) }
        else notice("hq_ad_back", AppState.t("hq_ad_back").replace("{q}", label()))
        Logger.info("PUB", "Fin de la pause pub : retour à la source d'avant")
    }

    private fun forget() {
        returnJob?.cancel()
        returnJob = null
        before = null
        backup = null
        alt = null
        waitingPlay = false
    }

    /** Nom d'une source pour les avis, sans sa précision entre parenthèses
     *  (« Twitch officiel », pas « Twitch officiel (pubs) »). */
    private fun sourceLabel(id: String): String =
        com.mxfia19.twitchunblock.ui.sourceName(id).replace(Regex("\\s*\\([^)]*\\)$"), "")

    /** Qualité jouée, pour les avis : son nom des menus (« 360p », « Auto »). */
    private fun label(): String {
        val key = session.quality ?: return ""
        return Quality.label(key, AppState.lang, session.currentMaster.variants)
    }

    /** Avis bref sur l'image (celui de l'image verticale), une fois chacun par
     *  lancement de l'app : on sait ensuite ce qu'ils disent. */
    private fun notice(key: String, text: String) {
        if (!shown.add(key)) return
        session.vertical.showNotice(text)
    }

    companion object {
        private const val RETRY_MS = 20_000L
        private const val QUICK_AD_MS = 30_000L
        private const val MAX_CHECKS = 20
        private const val UNREADABLE_MS = 5_000L
        private val shown = HashSet<String>()

        /** Fin de playlist qui doit être sans pub : le lecteur part de
         *  quelques secondes avant le bord (plus loin sans faible latence). */
        private fun edgeWindow(): Int = if (AppState.lowLatency) 10 else 20

        /** Adresse de la playlist d'une qualité (les pubs cousues sont les
         *  mêmes dans toutes) : `prefer` si c'en est une vidéo, sinon la plus haute. */
        fun edgeLink(m: Master, prefer: String?): String? {
            if (prefer != null && !Quality.isAuto(prefer) && !Quality.isAudio(prefer)) m.links[prefer]?.let { return it }
            val key = m.links.keys.filter { !Quality.isAuto(it) && !Quality.isAudio(it) }
                .maxByOrNull { m.variants[it]?.height ?: 0 } ?: return null
            return m.links[key]
        }
    }
}
