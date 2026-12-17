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
//  D'abord l'autre source du direct (Twitch officiel, ou le premier relais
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
//  aussi, rien ne change (bandeau, son coupé) et la recherche reprend toutes
//  les 20 s tant que la pause dure. Comme l'iPhone (MainTabView,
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
    private var lastTry = 0L
    /** Dernière recherche pour une pub sur le flux de secours (onBackupAd). */
    private var lastBackupTry = 0L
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
        lastTry = 0L
        lastBackupTry = 0L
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
        if (!Features.adBackup.value || busy) return
        // Pub sur l'autre source ou le flux autoplay eux-mêmes.
        if (onBackup) return onBackupAd(left)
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
        scope.launch {
            val found = adFree(login, src, quality, alternate = true, autoplay = true)
            if (g != gen) return@launch
            busy = false
            if (found == null) return@launch
            // Pause finie pendant la recherche, ou lecture changée entre-temps.
            val stillLeft = session.adBreaks.remaining
            if (stillLeft == null || session.currentMaster !== main || session.source == "account" || session.vertical.on ||
                !session.player.playWhenReady || onBackup || !Features.adBackup.value) return@launch
            // Pub revenue moins de 30 s après un retour : la pause n'était pas
            // finie, ou Twitch en remet (fin d'heure, pubs enchaînées). Le
            // séjour s'allonge (show) : chaque bascule recharge l'image.
            val t = SystemClock.elapsedRealtime()
            quickAds = if (lastReturn != 0L && t - lastReturn < QUICK_AD_MS) quickAds + 1 else 0
            show(found, Before(main, src, quality), stillLeft)
        }
    }

    /** Flux sans pub pour une pause : l'autre source dans la qualité jouée
     *  (`alternate`), sinon le flux autoplay, 360p au plus (`autoplay`) ; avec
     *  le nom de l'autre source (null : autoplay). Chacun seulement si le bord
     *  de sa playlist est sans pub ; null si aucun ne l'est. */
    private suspend fun adFree(login: String, src: String?, quality: String?, alternate: Boolean,
                               autoplay: Boolean): Pair<Master, String?>? {
        val g = gen
        val lowLatency = AppState.lowLatency
        if (alternate) {
            val other = LiveApi.alternate(login, src, lowLatency)
            if (g != gen) return null
            if (other != null) {
                val w = edgeWait(other.first, quality)
                when {
                    w == 0 -> return Pair(other.first, other.second)
                    w == null -> Logger.warn("PUB", "Autre source injoignable", other.second)
                    else -> Logger.info("PUB", "Pub aussi sur l'autre source", other.second)
                }
            }
        }
        if (!autoplay || g != gen) return null
        val set = LiveApi.autoplay(login, lowLatency)
        val w = if (set.isEmpty) null else edgeWait(set, null)
        when {
            w == 0 -> return Pair(set, null)
            w == null -> Logger.warn("PUB", "Flux autoplay injoignable", "pub gardée")
            else -> Logger.info("PUB", "Pub aussi sur le flux autoplay", "pub gardée")
        }
        return null
    }

    /** Secondes de pub au bord de la playlist (0 : sans pub, null : injoignable). */
    private suspend fun edgeWait(m: Master, quality: String?): Int? =
        edgeLink(m, quality)?.let { u -> AdBreakWatcher.edgeAdWait(Http.get(u, timeout = 3)?.takeIf { it.ok }?.body, edgeWindow()) }

    /** Passage au flux sans pub `found` (adFree) ; `from` : la source à retrouver. */
    private fun show(found: Pair<Master, String?>, from: Before, left: Int) {
        forget()
        before = from
        alt = found.second
        val other = found.second
        if (other != null) {
            // L'autre source, dans la qualité jouée ; son nom dans le menu
            // des sources et les pubs de /stats, le temps de la pause.
            session.swapMaster(found.first, other, prefer = from.quality)
            backup = session.currentMaster
            notice("ad_alt_on", AppState.t("ad_alt_on").replace("{s}", sourceLabel(other)))
            Logger.info("PUB", "Pause pub : autre source", "$other · ${label()} · $left s")
        } else {
            // Son seul (arrière-plan) : gardé, le flux autoplay l'a aussi.
            session.swapMaster(found.first, from.source, prefer = from.quality?.takeIf { Quality.isAudio(it) })
            backup = session.currentMaster
            val q = label()
            notice("hq_ad_fallback", AppState.t("hq_ad_fallback").replace("{q}", q))
            Logger.info("PUB", "Pause pub : flux autoplay de Twitch", "$q · $left s")
        }
        // Pubs revenues juste après un retour : une minute de plus à chaque
        // fois, cinq au plus. Avant, la deuxième arrêtait ce secours jusqu'à
        // la fin du direct.
        scheduleReturn(maxOf((left + 2) * 1000L, minOf(quickAds * STAY_MS, STAY_MAX_MS)))
    }

    /** Pub sur le flux de secours lui-même (aux heures chargées, Twitch en met
     *  partout) : la source d'avant si elle n'en a plus, sinon l'autre flux de
     *  secours. Rien sans pub : elle reste, et le retour suit son cours. Une
     *  recherche toutes les 20 s au plus. */
    private fun onBackupAd(left: Int) {
        val from = before ?: return
        val played = backup ?: return
        if (!session.player.playWhenReady) return
        val login = session.channelLogin?.lowercase() ?: return
        val now = SystemClock.elapsedRealtime()
        if (lastBackupTry != 0L && now - lastBackupTry < RETRY_MS) return
        busy = true
        lastBackupTry = now
        val g = gen
        val onAlt = alt != null
        val quality = session.quality
        scope.launch {
            // Pub qui finit : rien à faire.
            val own = edgeWait(played, quality) ?: 0
            val free = own > 0 && g == gen && edgeWait(from.master, from.quality) == 0
            val next = if (own > 0 && !free && g == gen) adFree(login, from.source, from.quality, alternate = !onAlt, autoplay = onAlt) else null
            if (g != gen) return@launch
            busy = false
            if (own == 0 || !onBackup || backup !== played || !session.player.playWhenReady) return@launch
            Logger.info("PUB", "Pub sur le flux de secours aussi",
                        if (free) "retour à la source d'avant" else if (next == null) "pub gardée" else "autre flux de secours")
            if (free) back() else if (next != null) show(next, from, session.adBreaks.remaining ?: left)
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
        private const val STAY_MS = 60_000L
        private const val STAY_MAX_MS = 300_000L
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
