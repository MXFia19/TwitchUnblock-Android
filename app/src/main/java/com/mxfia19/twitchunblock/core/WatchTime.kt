package com.mxfia19.twitchunblock.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow

/**
 * Temps regardé par chaîne, sur cet appareil seulement : de quoi ranger les
 * chaînes suivies par « Les plus regardées » (Réglages → Personnaliser).
 * Chaque minute de lecture d'un direct ou d'une VOD compte pour sa chaîne
 * (PlaybackSession) ; le score perd la moitié de sa valeur tous les 30 jours,
 * 300 chaînes au plus. Même calcul et même format que le site
 * (tu_watch_time : secondes, date en ms) ; ni synchronisé ni dans la
 * sauvegarde.
 */
object WatchTime {
    private const val KEY = "watch_time"
    private const val HALF_LIFE_MS = 30 * 86_400_000.0
    private const val MAX = 300

    /** Score de chaque chaîne (pseudo en minuscules), en secondes, à l'instant `now`. */
    fun scores(now: Long = System.currentTimeMillis()): Map<String, Double> {
        val raw = AppState.prefs.getString(KEY, null) ?: return emptyMap()
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: run {
            Logger.trace("APP", "Temps regardé illisible", "${raw.length} caractères")
            return emptyMap()
        }
        val out = HashMap<String, Double>()
        for (login in o.keys()) {
            val v = o.optJSONArray(login) ?: continue
            val score = v.optDouble(0, Double.NaN)
            val at = v.optDouble(1, Double.NaN)
            if (!score.isFinite() || !at.isFinite()) continue
            out[login] = score * 0.5.pow(maxOf(0.0, now - at) / HALF_LIFE_MS)
        }
        return out
    }

    /** Ajoute `seconds` au score de la chaîne ; les plus petits scores partent
     *  au-delà de 300 chaînes. */
    fun add(login: String, seconds: Double) {
        val l = login.lowercase()
        if (seconds <= 0 || !Links.isValidLogin(l)) return
        val now = System.currentTimeMillis()
        val all = scores(now).toMutableMap()
        all[l] = (all[l] ?: 0.0) + seconds
        val o = JSONObject()
        all.entries.filter { it.value >= 1 }.sortedByDescending { it.value }.take(MAX)
            .forEach { (k, v) -> o.put(k, JSONArray().put(Math.round(v)).put(now)) }
        AppState.prefs.edit().putString(KEY, o.toString()).apply()
    }
}
