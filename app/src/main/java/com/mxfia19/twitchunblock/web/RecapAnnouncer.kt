package com.mxfia19.twitchunblock.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NetFail
import com.mxfia19.twitchunblock.core.StringPref
import com.mxfia19.twitchunblock.core.stringPref
import java.util.Calendar
import java.util.TimeZone

/**
 * « Ta rétrospective Twitch <année> est disponible » en haut de l'accueil, une
 * fois par an : en décembre pour l'année en cours, en janvier encore pour
 * celle d'avant, dès que Twitch l'a pour ce compte (avec des chiffres).
 * Vérifié seulement ces deux mois, avec la session web, au plus toutes les
 * 6 h ; plus rien pour l'année une fois la carte fermée, « Voir » touché ou la
 * rétrospective de cette année ouverte. Comme RecapAnnouncer (iOS) et le site.
 */
object RecapAnnouncer {
    private const val CHECK_EVERY_MS = 6 * 3_600_000L
    private val seen = stringPref("recap_announce_seen", "0")
    private val ready = stringPref("recap_announce_ready", "0")
    private val checked = stringPref("recap_announce_checked", "0")
    private var running = false

    /** Année à annoncer (null : rien à annoncer), lue par l'accueil. */
    var year by mutableStateOf(pending())
        private set

    /** En décembre l'année en cours, en janvier celle d'avant ; null le reste
     *  de l'année (aucune requête alors). */
    private fun target(): Int? {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        return when (c.get(Calendar.MONTH)) {
            Calendar.DECEMBER -> c.get(Calendar.YEAR)
            Calendar.JANUARY -> c.get(Calendar.YEAR) - 1
            else -> null
        }
    }

    private fun num(p: StringPref): Long = p.value.toLongOrNull() ?: 0L

    /** Année trouvée disponible et pas encore vue. */
    private fun pending(): Int? {
        val t = target() ?: return null
        val r = num(ready)
        return if (r == t.toLong() && r > num(seen)) t else null
    }

    suspend fun refresh() {
        year = pending()
        val t = target() ?: return
        if (year != null || running || t < AnnualRecap.FIRST_YEAR || t <= num(seen) || !WebSession.active) return
        if (System.currentTimeMillis() - num(checked) < CHECK_EVERY_MS) return
        // Noté avant : un échec (session refusée, réseau) attend lui aussi 6 h.
        checked.set(System.currentTimeMillis().toString())
        running = true
        try {
            val page = AnnualRecap.load(t)
            val r = page.recap
            if (page.year == t && r != null && (r.viewer?.hasContent == true || r.creator?.hasContent == true)) {
                ready.set(t.toString())
                Logger.info("RECAP", "Rétrospective disponible, annoncée sur l'accueil", t.toString())
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Session refusée ou réseau : nouvel essai dans 6 h.
            Logger.warn("RECAP", "Annonce de la rétrospective : vérification échouée", "$t · ${NetFail.describe(e)} · nouvel essai dans 6 h")
        } finally {
            running = false
        }
        year = pending()
    }

    /** Carte fermée, « Voir » touché, ou cette année ouverte : plus d'annonce pour elle. */
    fun markSeen(y: Int) {
        if (y <= num(seen)) return
        seen.set(y.toString())
        Logger.debug("RECAP", "Annonce de la rétrospective vue", y.toString())
        year = pending()
    }
}
