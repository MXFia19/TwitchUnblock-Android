package com.mxfia19.twitchunblock.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Réglages, compte et chaînes suivies de l'appareil, gardés dans les
 * préférences de l'app et lus par l'interface (état Compose). À modifier
 * depuis le fil principal.
 */
object AppState {
    private lateinit var sp: SharedPreferences

    /** Préférences de l'app, pour les services qui gardent leurs propres clés. */
    val prefs: SharedPreferences get() = sp

    /** Identifiant aléatoire de l'installation (comptage, sondages, réactions). */
    val installId: String
        get() = sp.getString("install_id", null) ?: java.util.UUID.randomUUID().toString().also {
            sp.edit().putString("install_id", it).apply()
        }

    var lang by mutableStateOf(Lang.EN)
        private set
    /** Qualité préférée (Quality.PREFS). */
    var qualityPref by mutableStateOf("auto")
        private set
    /** Qualité en données mobiles (Quality.CELLULAR_PREFS). */
    var cellularQuality by mutableStateOf("auto")
        private set
    /** Première source du direct essayée (Config.LIVE_SOURCE_CHOICES). */
    var liveSource by mutableStateOf("auto")
        private set
    var lowLatency by mutableStateOf(true)
        private set
    var showChat by mutableStateOf(true)
        private set
    /** Worker personnel (sans « / » final), essayé en premier pour la lecture. */
    var customWorker by mutableStateOf<String?>(null)
        private set
    /** Le son continue quand on quitte l'app ou éteint l'écran (téléphone). */
    var backgroundPlay by mutableStateOf(true)
        private set
    /** Image dans l'image en quittant l'app pendant une lecture. */
    var autoPip by mutableStateOf(true)
        private set
    /** Découvrir : la page affichée joue d'elle-même un aperçu muet. Coupé
     *  (fb_mwx5te0m) : la miniature, et ▶ pour l'aperçu à la demande. */
    var discoverAutoplay by mutableStateOf(true)
        private set
    /** Page d'une chaîne en direct : aperçu muet du direct, comme sur Twitch
     *  (fb_mxui8m4x). Coupé : seulement le titre et Regarder. */
    var channelLivePreview by mutableStateOf(true)
        private set

    var token by mutableStateOf<String?>(null)
        private set
    var user by mutableStateOf<TwitchUser?>(null)
        private set

    /** Chaînes suivies sur cet appareil (sans compte), les plus récentes d'abord. */
    val localFollows = mutableStateListOf<String>()

    fun init(context: Context) {
        sp = context.getSharedPreferences("tu_prefs", Context.MODE_PRIVATE)
        // Réglage « Journal détaillé », surveillance du fil principal.
        Logger.init(context, sp)
        lang = Lang.of(sp.getString("lang", null)) ?: Lang.fromLocale(Locale.getDefault()) ?: Lang.EN
        qualityPref = sp.getString("quality_pref", null)?.takeIf { it in Quality.PREFS } ?: "auto"
        cellularQuality = sp.getString("quality_cellular", null)?.takeIf { it in Quality.CELLULAR_PREFS } ?: "auto"
        // Gardée même coupée par la liste du Worker : elle peut y revenir.
        liveSource = sp.getString("live_source", null)?.takeIf { it.isNotBlank() } ?: "auto"
        lowLatency = sp.getBoolean("low_latency", true)
        showChat = sp.getBoolean("show_chat", true)
        backgroundPlay = sp.getBoolean("background_play", true)
        autoPip = sp.getBoolean("auto_pip", true)
        discoverAutoplay = sp.getBoolean("discover_autoplay", true)
        channelLivePreview = sp.getBoolean("channel_live_preview", true)
        customWorker = sp.getString("custom_worker", null)?.takeIf { it.isNotBlank() }
        LiveSourceList.init()
        // Jetons chiffrés (Keystore) ; ceux des versions d'avant le sont ici.
        Secrets.migrate(sp, "token", "refresh_token", "web_token")
        token = Secrets.read(sp, "token")
        if (token == null && sp.contains("token")) Logger.warn("AUTH", "Jeton du compte illisible au lancement", "compte à reconnecter")
        // Jeton illisible (clé perdue) : compte absent, à reconnecter.
        user = if (token == null) null else parseJson(sp.getString("user", null))?.let {
            TwitchUser(it.str("id") ?: "", it.str("login") ?: "", it.str("name") ?: "", it.str("avatar") ?: "")
        }
        localFollows.clear()
        parseJsonArray(sp.getString("local_follows", null))?.strings()?.let { localFollows.addAll(it) }
    }

    fun t(key: String): String = I18n.t(key, lang)
    fun tn(key: String, n: Int, abbreviated: Boolean = false): String = I18n.tn(key, n, lang, abbreviated)

    // ── Réglages ──
    // Chaque changement noté au journal (PrefLog, comme les autres réglages).
    fun updateLang(l: Lang) {
        if (l != lang) PrefLog.changed("lang", l.code)
        lang = l; sp.edit().putString("lang", l.code).apply()
    }
    fun updateQualityPref(p: String) {
        if (p != qualityPref) PrefLog.changed("quality_pref", p)
        qualityPref = p; sp.edit().putString("quality_pref", p).apply()
    }
    fun updateCellularQuality(p: String) {
        if (p != cellularQuality) PrefLog.changed("quality_cellular", p)
        cellularQuality = p; sp.edit().putString("quality_cellular", p).apply()
    }
    fun updateLiveSource(s: String) {
        if (s != liveSource) PrefLog.changed("live_source", s)
        liveSource = s; sp.edit().putString("live_source", s).apply()
    }
    fun updateLowLatency(on: Boolean) {
        if (on != lowLatency) PrefLog.changed("low_latency", on.toString())
        lowLatency = on; sp.edit().putBoolean("low_latency", on).apply()
    }
    fun updateShowChat(on: Boolean) {
        if (on != showChat) PrefLog.changed("show_chat", on.toString())
        showChat = on; sp.edit().putBoolean("show_chat", on).apply()
    }
    fun updateBackgroundPlay(on: Boolean) {
        if (on != backgroundPlay) PrefLog.changed("background_play", on.toString())
        backgroundPlay = on; sp.edit().putBoolean("background_play", on).apply()
    }
    fun updateAutoPip(on: Boolean) {
        if (on != autoPip) PrefLog.changed("auto_pip", on.toString())
        autoPip = on; sp.edit().putBoolean("auto_pip", on).apply()
    }
    fun updateDiscoverAutoplay(on: Boolean) {
        if (on != discoverAutoplay) PrefLog.changed("discover_autoplay", on.toString())
        discoverAutoplay = on; sp.edit().putBoolean("discover_autoplay", on).apply()
    }
    fun updateChannelLivePreview(on: Boolean) {
        if (on != channelLivePreview) PrefLog.changed("channel_live_preview", on.toString())
        channelLivePreview = on; sp.edit().putBoolean("channel_live_preview", on).apply()
    }
    fun updateCustomWorker(url: String?) {
        if (url != customWorker) PrefLog.changed("custom_worker", PrefLog.text("custom_worker", url ?: ""))
        customWorker = url
        sp.edit().putString("custom_worker", url).apply()
    }

    /** Ordre des sources du direct (LiveSources, série 6), sans Ma source ;
     *  le Worker en dernier. */
    fun liveSourceSteps(): List<String> = LiveSources.order().filter { StreamPrefs.customSlot(it) == null } + "worker"

    /** Workers pour la lecture : le personnel d'abord, puis le principal et ses secours. */
    val lookupBases: List<String>
        get() = (listOfNotNull(customWorker) + Config.API_URL + Config.API_FALLBACKS).distinct()

    // ── Compte ── (jetons chiffrés : Secrets)
    val refreshToken: String? get() = Secrets.read(sp, "refresh_token")

    fun saveTokens(access: String, refresh: String?) {
        token = access
        val editor = Secrets.put(sp.edit(), "token", access)
        if (refresh != null) Secrets.put(editor, "refresh_token", refresh)
        editor.apply()
    }

    fun updateUser(u: TwitchUser?) {
        // Compte connu après une déconnexion : l'historique d'alors suit son
        // compte, pas celui-ci (déjà fait par Accounts à la connexion).
        if (u != null) Accounts.adoptDetached(u.id)
        val previous = user?.id
        if (u?.id != previous) Logger.info("AUTH", "Compte en place", u?.let { "@${it.login}" } ?: "aucun")
        user = u
        val json = u?.let {
            JSONObject().put("id", it.id).put("login", it.login).put("name", it.displayName).put("avatar", it.avatar).toString()
        }
        sp.edit().putString("user", json).apply()
        // Session web d'un autre compte : retirée (points, drops, prédictions).
        com.mxfia19.twitchunblock.web.WebSession.checkAccount()
        if (u != null) CloudSync.syncNow()
        // Connexion, autre compte : ses signalements signés (site, autre
        // appareil, avant une réinstallation) reviennent dans « Mes signalements ».
        if (u != null && u.id != previous) com.mxfia19.twitchunblock.feedback.Feedback.recoverSoon()
    }

    fun clearAuth() {
        // Ce qui est ici est au compte qui s'en va (copie), pas au suivant.
        Accounts.detach()
        token = null
        user = null
        sp.edit().remove("token").remove("refresh_token").remove("user").apply()
    }

    // ── Suivis de l'appareil ──
    fun isFollowedLocally(login: String) = localFollows.contains(login.lowercase())

    /** Chaîne du compte connecté : pas de bouton Suivre (Twitch refuse qu'un
     *  compte se suive lui-même ; vu dans le journal de fb_mxjlla9z). */
    fun isOwnChannel(login: String): Boolean =
        user?.login?.takeIf { it.isNotEmpty() }?.equals(login, ignoreCase = true) == true

    fun toggleLocalFollow(login: String) {
        val l = login.lowercase()
        // Détaillé : un import de sauvegarde en ajoute jusqu'à 300 d'un coup (résumé noté par Backup).
        Logger.trace("FOLLOW", if (localFollows.contains(l)) "Plus suivie sur l'appareil" else "Suivie sur l'appareil", l)
        if (localFollows.contains(l)) localFollows.remove(l) else localFollows.add(0, l)
        sp.edit().putString("local_follows", JSONArray(localFollows.toList()).toString()).apply()
    }

    // ── Reprise des VODs ──
    private const val RECOVERED = "recovered-"

    /** Clé de reprise d'une VOD retirée ou non listée (vodPosition,
     *  saveVodPosition) : gardée à part, sur cet appareil ; la synchro et les
     *  sauvegardes ne connaissent que les VODs de Twitch. */
    fun recoveredKey(streamId: String): String = RECOVERED + streamId

    private fun progressPref(id: String): String =
        if (id.startsWith(RECOVERED)) "recovered_progress" else "vod_progress"

    /** Position gardée d'une VOD (ms), 0 sans reprise (« Reprendre les VODs »
     *  coupé : aucune, VodResume). */
    fun vodPosition(id: String): Long =
        if (!VodResume.enabled) 0L else parseJson(sp.getString(progressPref(id), null))?.long(id) ?: 0L

    /** Toutes les positions gardées (ms), pour la synchronisation. */
    fun vodPositions(): Map<String, Long> {
        if (!VodResume.enabled) return emptyMap()
        val all = parseJson(sp.getString("vod_progress", null)) ?: return emptyMap()
        val out = HashMap<String, Long>()
        val keys = all.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            all.long(k)?.let { out[k] = it }
        }
        return out
    }

    /** Positions après une fusion avec le serveur (300 VODs au plus, les plus récentes). */
    fun replaceVodPositions(positions: Map<String, Long>) {
        if (!VodResume.enabled) return
        val all = JSONObject()
        positions.entries.sortedByDescending { it.key.toLongOrNull() ?: 0L }.take(300).forEach { all.put(it.key, it.value) }
        sp.edit().putString("vod_progress", all.toString()).apply()
    }

    /** « Reprendre les VODs » coupé : les positions d'ici s'effacent. */
    fun clearVodPositions() {
        sp.edit().remove("vod_progress").remove("recovered_progress").apply()
    }

    /** Garde la position (300 VODs au plus) ; effacée près de la fin, et
     *  avant 30 s (revue depuis le début : l'ancienne position ne sert plus). */
    fun saveVodPosition(id: String, positionMs: Long, durationMs: Long) {
        if (!VodResume.enabled) return
        val pref = progressPref(id)
        val all = parseJson(sp.getString(pref, null)) ?: JSONObject()
        if (durationMs > 0 && positionMs > durationMs - 60_000) all.remove(id)
        else if (positionMs > 30_000) all.put(id, positionMs)
        else all.remove(id)
        // Au-delà de 300 : la VOD la plus ancienne (plus petit identifiant)
        // part, jamais celle qu'on vient de regarder. La première clé, après
        // une synchro, était la plus récente (et la synchro y voyait un retrait).
        while (all.length() > 300) {
            val oldest = all.keys().asSequence().filter { it != id }
                .minByOrNull { it.removePrefix(RECOVERED).toLongOrNull() ?: Long.MAX_VALUE } ?: break
            all.remove(oldest)
        }
        sp.edit().putString(pref, all.toString()).apply()
    }
}
