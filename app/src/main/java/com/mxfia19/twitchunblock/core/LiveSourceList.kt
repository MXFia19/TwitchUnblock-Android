package com.mxfia19.twitchunblock.core

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Sources du direct, données par le Worker (/api/sources), comme l'iPhone et
 * le site : demandées au démarrage, comme l'annonce, pour qu'un relais ajouté,
 * rangé ou coupé depuis le tableau de bord du site arrive sans mise à jour de
 * l'app. La dernière liste reçue est gardée ; jamais reçue, ou Worker muet :
 * celle d'origine (SourceRules.BUILT_IN).
 */
object LiveSourceList {
    private const val KEY = "live_source_list"

    var items by mutableStateOf(SourceRules.BUILT_IN)
        private set
    @Volatile private var askedAt = 0L

    /** Ordre automatique. */
    val ids: List<String> get() = items.map { it.id }

    /** Adresse du relais d'une source ; null pour Twitch officiel ou une autre. */
    fun relay(id: String): String? = items.firstOrNull { it.id == id }?.url

    /** Nom donné par la liste : le pays, dans la langue de l'app, ou le texte ;
     *  null : la source a son nom dans les traductions (« src_bg »). */
    fun name(id: String): String? {
        val item = items.firstOrNull { it.id == id } ?: return null
        if (item.country == null) return item.name
        return Locale("", item.country).getDisplayCountry(Locale.forLanguageTag(AppState.lang.code)).takeIf { it.isNotBlank() } ?: item.name
    }

    /** Au démarrage (AppState.init) : dernière liste reçue. */
    fun init() {
        parse(parseJsonArray(AppState.prefs.getString(KEY, null)))?.let { items = it }
    }

    /** Relit la liste : à chaque lancement, puis 10 min au moins après la
     *  dernière lecture. `force` : un relais vient de ne pas répondre, il a pu
     *  être remplacé (2 min au moins). */
    suspend fun refresh(force: Boolean = false) {
        if (QuotaPause.active) return
        val now = SystemClock.elapsedRealtime()
        if (askedAt != 0L && now - askedAt < (if (force) 2 else 10) * 60_000L) return
        askedAt = now
        val r = Http.get("${CustomWorker.base}/api/sources", timeout = 10)
        QuotaPause.note(r)
        if (r?.code == 200 && parseJson(r.body)?.arr("sources") == null) {
            Logger.warn("LIVE", "Liste des sources illisible", "${r.body.length} caractères · liste gardée")
        }
        val list = (if (r?.code == 200) parseJson(r.body) else null)?.arr("sources")?.let { parse(it) } ?: return
        if (list == items) {
            Logger.trace("LIVE", "Sources du direct inchangées", list.joinToString(", ") { it.id })
            return
        }
        val saved = JSONArray()
        for (s in list) saved.put(JSONObject().put("id", s.id).put("url", s.url).put("country", s.country).put("name", s.name))
        AppState.prefs.edit().putString(KEY, saved.toString()).apply()
        withContext(Dispatchers.Main) { items = list }
        Logger.info("LIVE", "Sources du direct reçues", list.joinToString(", ") { it.id })
    }

    private fun parse(a: JSONArray?): List<LiveSourceItem>? =
        a?.objects()?.map { LiveSourceItem(it.str("id") ?: "", it.str("url"), it.str("country"), it.str("name")) }?.let { SourceRules.clean(it) }
}
