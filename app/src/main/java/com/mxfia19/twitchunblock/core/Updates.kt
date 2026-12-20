package com.mxfia19.twitchunblock.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mxfia19.twitchunblock.BuildConfig

/**
 * Nouvelle version sur GitHub Releases : la dernière du même canal (« TU
 * Test » : pré-versions test-N ; sinon vX.Y.N), comparée au numéro de build
 * (N, le même que versionCode). Vérifiée au lancement, au plus toutes les 6 h.
 */
object Updates {
    data class Update(val name: String, val code: Int, val notes: String, val apkUrl: String, val page: String)

    var available by mutableStateOf<Update?>(null)
        private set
    var checking by mutableStateOf(false)
        private set

    private const val LAST = "update_last_check"
    private const val SKIPPED = "update_skipped"
    /** Dernière version trouvée : gardée, l'avis revient après un
     *  redémarrage dans les 6 h (elle était oubliée). */
    private const val FOUND = "update_found"

    /** Dernière vérification ratée (hors ligne, limite de GitHub) : on ne dit
     *  pas « l'app est à jour ». */
    var failed by mutableStateOf(false)
        private set

    private fun saveFound(u: Update?) {
        val edit = AppState.prefs.edit()
        if (u == null) edit.remove(FOUND)
        else edit.putString(FOUND, org.json.JSONObject().put("name", u.name).put("code", u.code).put("notes", u.notes)
            .put("apk", u.apkUrl).put("page", u.page).toString())
        edit.apply()
    }

    private fun savedFound(): Update? {
        val o = parseJson(AppState.prefs.getString(FOUND, null)) ?: return null
        val code = o.optInt("code", 0)
        val apk = o.str("apk") ?: return null
        if (code <= BuildConfig.VERSION_CODE) return null
        return Update(o.str("name") ?: "", code, o.str("notes") ?: "", apk, o.str("page") ?: apk)
    }

    suspend fun check(force: Boolean = false): Update? {
        val last = AppState.prefs.getLong(LAST, 0L)
        if (!force && System.currentTimeMillis() - last < 6 * 3_600_000L) {
            if (available == null) available = savedFound()
            return available
        }
        checking = true
        val r = try {
            Http.get("https://api.github.com/repos/${Config.REPO}/releases?per_page=20",
                     mapOf("Accept" to "application/vnd.github+json"), timeout = 15)
        } finally {
            // Annulée (réglages quittés pendant la requête) : le bouton ne
            // reste pas grisé jusqu'au redémarrage.
            checking = false
        }
        val list = parseJsonArray(r?.body)?.objects()
        if (list == null) {
            Logger.warn("UPDATE", "Versions illisibles", "HTTP ${r?.code ?: "réseau"}")
            failed = true
            return null
        }
        failed = false
        AppState.prefs.edit().putLong(LAST, System.currentTimeMillis()).apply()
        val test = BuildConfig.CHANNEL == "test"
        val best = list.asSequence()
            .filter { it.bool("draft") != true && (it.bool("prerelease") == true) == test }
            .mapNotNull { rel ->
                val tag = rel.str("tag_name") ?: return@mapNotNull null
                val code = Regex("(\\d+)$").find(tag)?.value?.toIntOrNull() ?: return@mapNotNull null
                val apk = rel.arr("assets")?.objects()?.firstOrNull { it.str("name")?.endsWith(".apk") == true }
                    ?.str("browser_download_url") ?: return@mapNotNull null
                Update(rel.str("name") ?: tag, code, rel.str("body") ?: "", apk, rel.str("html_url") ?: apk)
            }
            .maxByOrNull { it.code }
        val newer = best?.takeIf { it.code > BuildConfig.VERSION_CODE }
        available = newer
        saveFound(newer)
        if (newer != null) Logger.info("UPDATE", "Nouvelle version", newer.name)
        else Logger.debug("UPDATE", "Aucune version plus récente", "build ${BuildConfig.VERSION_CODE} · ${BuildConfig.CHANNEL}")
        return newer
    }

    /** Une version publiée, pour le journal des modifications. */
    data class Release(val name: String, val code: Int, val date: Long?, val items: List<String>)

    /** Journal des modifications : les versions publiées du même canal (TU
     *  Test : pré-versions test-N ; sinon vX.Y.N), la plus récente d'abord,
     *  avec leurs nouveautés (lignes des notes). null : illisibles. Comme
     *  UpdateChecker.history (iOS), qui lit apps.json. */
    suspend fun history(): List<Release>? {
        val r = Http.get("https://api.github.com/repos/${Config.REPO}/releases?per_page=100",
                         mapOf("Accept" to "application/vnd.github+json"), timeout = 20)
        val list = parseJsonArray(r?.body)?.objects()
        if (list == null) {
            Logger.warn("UPDATE", "Versions illisibles", "HTTP ${r?.code ?: "réseau"}")
            return null
        }
        val test = BuildConfig.CHANNEL == "test"
        return list.asSequence()
            .filter { it.bool("draft") != true && (it.bool("prerelease") == true) == test }
            .mapNotNull { rel ->
                val tag = rel.str("tag_name") ?: return@mapNotNull null
                val code = Regex("(\\d+)$").find(tag)?.value?.toIntOrNull() ?: return@mapNotNull null
                // Notes en liste (« - … ») : une nouveauté par ligne.
                val items = (rel.str("body") ?: "").lines()
                    .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ").trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                Release(rel.str("name") ?: tag, code, Format.parseDate(rel.str("published_at")), items)
            }
            .distinctBy { it.code }
            .sortedByDescending { it.code }
            .toList()
    }

    /** « Plus tard » : cette version n'est plus proposée d'elle-même. */
    fun skip(update: Update) {
        AppState.prefs.edit().putInt(SKIPPED, update.code).apply()
        Logger.info("UPDATE", "Version mise de côté", update.name)
    }

    fun skipped(update: Update): Boolean = AppState.prefs.getInt(SKIPPED, 0) >= update.code
}
