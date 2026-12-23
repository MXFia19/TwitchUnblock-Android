package com.mxfia19.twitchunblock.core

import android.os.SystemClock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Jeton de séance du proxy (« tu », 20/12/2026) : donné par le Worker et nos
 * relais dans les réponses de /api/get-live, /api/get-m3u8 et
 * /api/recover-resolve (champs `tu` et `tuExp`, millisecondes depuis 1970),
 * ou par GET /api/token ; valable 24 h, une seule clé pour tous nos serveurs.
 * Les liens de ces réponses le portent déjà, et les playlists réécrites par
 * /api/proxy aussi : le lecteur n'a rien à faire. Seules les adresses
 * /api/proxy que l'app fabrique elle-même le reçoivent ici
 * (Workers.proxiedPlaylist). Sans jeton, l'adresse part sans : rien ne casse
 * tant que le serveur ne l'exige pas. Jamais vers un autre serveur (pas même
 * le Worker personnel, qui a sa propre clé), redirections comprises, à
 * l'envoi (TokenGuard) comme à la réception (note) ; jamais écrit dans le journal.
 * Comme le site et l'iPhone.
 */
object ProxyToken {
    private const val KEY = "proxy_token"
    private const val KEY_EXP = "proxy_token_exp"
    /** Renouvelé quand il reste moins d'une heure. */
    private const val RENEW_MS = 60 * 60_000L
    /** /api/token sans réponse ou coupé (404) : pas redemandé à ce serveur avant 10 min. */
    private const val RETRY_MS = 10 * 60_000L
    /** Valeur opaque, passée telle quelle. */
    private val FORMAT = Regex("[A-Za-z0-9._-]{1,80}")

    @Volatile private var value: String? = null
    @Volatile private var expires = 0L
    @Volatile private var loaded = false
    /** Dernière demande de /api/token, par serveur (horloge du démarrage). */
    private val askedAt = ConcurrentHashMap<String, Long>()

    /** Dernier jeton gardé (préférences), lu au premier besoin. */
    @Synchronized
    private fun load() {
        if (loaded) return
        val prefs = try { AppState.prefs } catch (e: Exception) {
            Logger.trace("PROXY", "Jeton de séance : préférences pas encore ouvertes", e.javaClass.simpleName)
            return
        }
        loaded = true
        val v = prefs.getString(KEY, null)
        val exp = prefs.getLong(KEY_EXP, 0L)
        if (v != null && FORMAT.matches(v) && exp > expires) {
            value = v
            expires = exp
        }
    }

    /** Jeton encore valable, ou null. */
    fun current(): String? {
        load()
        val v = value ?: return null
        return if (expires > System.currentTimeMillis()) v else null
    }

    private fun needsRenewal() = current() == null || expires - System.currentTimeMillis() < RENEW_MS

    /** Nos serveurs : les Workers officiels et nos relais (liste des sources,
     *  adresses de twitchunblock.tech seulement, SourceRules). */
    private fun ourBases(): List<String> =
        (listOf(Config.API_URL) + Config.API_FALLBACKS +
            (LiveSourceList.items + SourceRules.BUILT_IN).mapNotNull { it.url })
            .map { it.trimEnd('/') }
            .distinct()

    private fun isOurs(base: String) = base.trimEnd('/') in ourBases()

    /** Adresse d'un de nos serveurs (protocole, hôte et port). */
    fun isOurs(url: HttpUrl): Boolean =
        ourBases().any { base -> base.toHttpUrlOrNull()?.let { TokenGuard.sameServer(url, it) } == true }

    /** Jeton d'une réponse JSON de `base` : rien sans `tu` (serveur ancien,
     *  fonction coupée) ni d'un serveur qui n'est pas à nous. `answered` :
     *  l'adresse qui a vraiment répondu (HttpResult.url) ; une redirection
     *  vers un autre serveur ne remplace pas notre jeton. */
    fun note(json: JSONObject?, base: String, answered: HttpUrl?) {
        if (json == null || !isOurs(base) || answered == null || !isOurs(answered)) return
        val v = json.str("tu") ?: return
        val exp = json.long("tuExp") ?: return
        keep(v, exp)
    }

    /** Gardé s'il est valable et dure plus longtemps que celui d'avant. */
    @Synchronized
    private fun keep(v: String, exp: Long) {
        if (!FORMAT.matches(v) || exp <= System.currentTimeMillis()) return
        load()
        val had = current() != null
        if (had && exp <= expires) return
        value = v
        expires = exp
        // Jamais la valeur : seulement sa durée.
        val minutes = (exp - System.currentTimeMillis()) / 60_000
        if (had) Logger.trace("PROXY", "Jeton de séance renouvelé", "valable $minutes min")
        else Logger.info("PROXY", "Jeton de séance reçu", "valable $minutes min")
        try {
            AppState.prefs.edit().putString(KEY, v).putLong(KEY_EXP, exp).apply()
        } catch (e: Exception) {
            Logger.warn("PROXY", "Jeton de séance non enregistré", NetFail.describe(e))
        }
    }

    /** Avant de fabriquer une adresse /api/proxy de `base` : sans jeton
     *  valable (ou à moins d'une heure de sa fin), GET /api/token, 4 s, une
     *  fois ; sans réponse ou 404, l'adresse part sans (celui d'avant s'il
     *  vaut encore), et ce serveur n'est pas redemandé avant 10 min. */
    suspend fun ensure(base: String) {
        if (!needsRenewal() || !isOurs(base)) return
        val root = base.trimEnd('/')
        val now = SystemClock.elapsedRealtime()
        val last = askedAt[root]
        if (last != null && now - last < RETRY_MS) return
        askedAt[root] = now
        val r = Http.get("$root/api/token", timeout = 4)
        val json = if (r?.code == 200) parseJson(r.body) else null
        note(json, root, r?.url)
        if (json?.str("tu") == null) Logger.trace("PROXY", "Jeton de séance indisponible", "${r?.code ?: "réseau"} · $root")
    }

    /** `url` avec `&tu=` si c'est une adresse /api/proxy de nos serveurs qui
     *  n'en a pas et qu'un jeton valable est connu ; sinon telle quelle. Le
     *  fragment (« #tu=… » des parties de VOD téléchargées, VodUnmute) n'est
     *  pas la requête : il reste à la fin, intact. */
    fun withToken(url: String): String {
        if (ourBases().none { url.startsWith("$it/api/proxy?") }) return url
        val t = current() ?: return url
        val cut = url.indexOf('#')
        val head = if (cut >= 0) url.substring(0, cut) else url
        val query = head.substringAfter('?', "")
        if (query.split('&').any { it == "tu" || it.startsWith("tu=") }) return url
        return head + "&tu=" + Http.encode(t) + (if (cut >= 0) url.substring(cut) else "")
    }
}
