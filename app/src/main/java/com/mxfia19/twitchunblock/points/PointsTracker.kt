package com.mxfia19.twitchunblock.points

import androidx.compose.runtime.mutableStateListOf
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.int
import com.mxfia19.twitchunblock.core.long
import com.mxfia19.twitchunblock.core.objects
import com.mxfia19.twitchunblock.core.parseJsonArray
import com.mxfia19.twitchunblock.core.str
import org.json.JSONArray
import org.json.JSONObject

/**
 * Suivi des points de chaîne (Réglages → Points de chaîne) : par chaîne, les
 * minutes que Twitch a comptées, les points gagnés en regardant et les
 * coffres réclamés. Gardé sur l'appareil. Comme PointsTracker (iOS).
 */
object PointsTracker {
    data class Stat(val login: String, val minutes: Int, val points: Int, val chests: Int, val last: Long)
    /** Ce que rapporte une chaîne regardée en ce moment, depuis son ouverture. */
    data class Session(val login: String, val start: Long, val minutes: Int = 0, val points: Int = 0)

    /** Les chaînes, la plus récente d'abord. Fil principal. */
    val stats = mutableStateListOf<Stat>()
    /** Chaînes qui rapportent en ce moment (plusieurs en multi-live), dans
     *  l'ordre d'ouverture. Pas gardées sur l'appareil. */
    val sessions = mutableStateListOf<Session>()

    /** Gain de prédiction attendu par chaîne (points, fin de validité) : pas
     *  des points gagnés en regardant. Comme payouts (iOS). */
    private val payouts = HashMap<String, Pair<Int, Long>>()

    fun init() {
        stats.clear()
        parseJsonArray(AppState.prefs.getString("points_tracker", null))?.objects()?.forEach { o ->
            val login = o.str("login") ?: return@forEach
            stats += Stat(login, o.int("m") ?: 0, o.int("p") ?: 0, o.int("c") ?: 0, o.long("t") ?: 0L)
        }
    }

    /** Présence lancée sur une chaîne : sa séance repart de zéro. */
    fun begin(login: String) {
        val l = login.lowercase()
        if (l.isEmpty()) return
        sessions.removeAll { it.login == l }
        sessions += Session(l, System.currentTimeMillis())
        touch(l) { it }
    }

    /** Chat de la chaîne fermé : plus de séance en cours. Les minutes et les
     *  gains, eux, sont gardés dès qu'ils arrivent. */
    fun end(login: String) {
        val l = login.lowercase()
        sessions.removeAll { it.login == l }
    }

    fun addMinute(login: String) {
        touch(login) { it.copy(minutes = it.minutes + 1) }
        session(login) { it.copy(minutes = it.minutes + 1) }
    }

    /** Dernière hausse comptée par chaîne (montant, heure) : un gain de
     *  prédiction annoncé juste après en est retiré (voir expectPayout). */
    private val lastGain = HashMap<String, Pair<Int, Long>>()

    /** Hausse du solde : comptée, moins un gain de prédiction attendu. Seul
     *  le montant couvert est retiré ; le reste attend la hausse suivante
     *  (avant : tout le gain attendu partait, ou effaçait de vrais gains). */
    fun addGain(points: Int, login: String) {
        if (points <= 0) return
        val l = login.lowercase()
        var gain = points
        payouts[l]?.let { (expected, until) ->
            if (until > System.currentTimeMillis()) {
                val covered = minOf(points, expected)
                gain = points - covered
                if (expected > covered) payouts[l] = Pair(expected - covered, until) else payouts.remove(l)
            } else {
                payouts.remove(l)
            }
        }
        if (gain > 0) {
            lastGain[l] = Pair(gain, System.currentTimeMillis())
            touch(l) { it.copy(points = it.points + gain) }
            session(l) { it.copy(points = it.points + gain) }
        }
    }

    private fun session(login: String, change: (Session) -> Session) {
        val l = login.lowercase()
        val i = sessions.indexOfFirst { it.login == l }
        if (i >= 0) sessions[i] = change(sessions[i])
    }

    /** Prédiction gagnée (ou annulée, mise rendue) sur cette chaîne : retiré
     *  de la prochaine hausse du solde dans les 3 min. */
    fun expectPayout(points: Int, login: String) {
        val l = login.lowercase()
        if (points <= 0 || l.isEmpty()) return
        // Solde relu avant l'annonce du résultat : le gain est déjà dans la
        // dernière hausse (moins de 30 s avant), il en est retiré après coup.
        val recent = lastGain[l]
        if (recent != null && System.currentTimeMillis() - recent.second < 30_000 && recent.first >= points) {
            lastGain.remove(l)
            touch(l) { it.copy(points = maxOf(0, it.points - points)) }
            session(l) { it.copy(points = maxOf(0, it.points - points)) }
            return
        }
        payouts[l] = Pair(points, System.currentTimeMillis() + 180_000)
    }

    fun addChest(login: String) = touch(login) { it.copy(chests = it.chests + 1) }

    val totalMinutes: Int get() = stats.sumOf { it.minutes }
    val totalPoints: Int get() = stats.sumOf { it.points }

    fun clear() {
        Logger.info("POINTS", "Suivi des points effacé", "${stats.size} chaînes")
        stats.clear()
        AppState.prefs.edit().remove("points_tracker").apply()
    }

    private fun touch(login: String, change: (Stat) -> Stat) {
        val l = login.lowercase()
        if (l.isEmpty()) return
        val i = stats.indexOfFirst { it.login == l }
        val old = if (i >= 0) stats.removeAt(i) else Stat(l, 0, 0, 0, 0L)
        stats.add(0, change(old).copy(last = System.currentTimeMillis()))
        while (stats.size > 100) stats.removeAt(stats.lastIndex)
        val arr = JSONArray()
        for (s in stats) {
            arr.put(JSONObject().put("login", s.login).put("m", s.minutes).put("p", s.points).put("c", s.chests).put("t", s.last))
        }
        AppState.prefs.edit().putString("points_tracker", arr.toString()).apply()
    }
}
