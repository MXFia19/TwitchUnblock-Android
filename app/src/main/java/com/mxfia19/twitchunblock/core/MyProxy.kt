package com.mxfia19.twitchunblock.core

import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * Source « Mon proxy » (série 7) : un proxy HTTP(S) choisi par l'utilisateur
 * (hôte:port, identifiant et mot de passe facultatifs ; le mot de passe est
 * chiffré par le Keystore, comme les jetons du compte). Quand cette source
 * sert, le jeton (GQL), la liste maîtresse (usher) et les playlists de la
 * vidéo passent par lui (Proxy et proxyAuthenticator d'OkHttp) ; les
 * segments restent en direct. Proposée dans l'ordre des sources seulement
 * quand un proxy est réglé, comme Ma source. Propre à l'appareil : ni dans
 * la sauvegarde ni synchronisé, et son adresse n'est jamais écrite au
 * journal (il part avec les signalements).
 *
 * Plusieurs proxys (carte du 30/11) : « Mon proxy » (source « proxy », clés
 * d'avant), puis « Mon proxy 2 » à « Mon proxy 5 » (« proxy2 »…, clés
 * suffixées « _2 »…), chacun une source de l'ordre avec ses identifiants,
 * son client et ses playlists. Comme LiveProxy (iOS).
 */
object MyProxy {
    /** Proxys réglables : 1 (« Mon proxy ») à 5. */
    val SLOTS = 1..5
    /** Playlists retenues au plus par proxy (une par qualité, 4 tuiles du multi-live…). */
    private const val MAX_ROUTES = 120

    /** Un proxy : ses réglages, son client OkHttp, ses playlists. */
    class Slot internal constructor(val slot: Int) {
        private val suffix = if (slot == 1) "" else "_$slot"
        private val passwordKey = "my_proxy_password$suffix"

        /** « hôte:port » (« [IPv6]:port »), vide sans proxy. */
        val address = stringPref("my_proxy_address$suffix", "")
        /** Identifiant, vide sans (le mot de passe ne sert alors pas). */
        val user = stringPref("my_proxy_user$suffix", "")

        @Volatile
        private var pass: String? = null
        private var cachedKey: String? = null
        private var cachedClient: OkHttpClient? = null
        /** Adresses exactes des playlists à lire par ce proxy, les plus anciennes d'abord. */
        private val routed = LinkedHashSet<String>()

        /** Source de ce proxy : « proxy », « proxy2 »… */
        val id: String get() = MyProxy.id(slot)

        val configured: Boolean get() = parse(address.value) != null

        /** Mot de passe en clair pour l'app, vide sans. */
        fun password(): String = pass ?: (Secrets.read(AppState.prefs, passwordKey) ?: "").also { pass = it }

        /** Réglages enregistrés si l'adresse est valable (sinon faux, les anciens
         *  restent) ; adresse vide : proxy retiré, identifiants effacés. */
        fun set(rawAddress: String, rawUser: String, rawPassword: String): Boolean {
            val trimmed = rawAddress.trim()
            val was = address.value
            if (trimmed.isEmpty()) {
                address.set("")
                user.set("")
                savePassword("")
            } else {
                val hp = parse(trimmed) ?: return false
                address.set(format(hp))
                user.set(rawUser.trim().take(200))
                savePassword(if (user.value.isEmpty()) "" else rawPassword.take(200))
            }
            synchronized(this) {
                cachedClient = null
                cachedKey = null
            }
            // Ordre des sources rangé : ce proxy y entre en tête, ou en sort.
            if (address.value != was) LiveSources.onMyProxyChanged(slot)
            return true
        }

        private fun savePassword(value: String) {
            pass = value
            val editor = AppState.prefs.edit()
            if (value.isEmpty()) editor.remove(passwordKey) else Secrets.put(editor, passwordKey, value)
            editor.apply()
        }

        /** Client OkHttp qui passe par ce proxy (identifiants envoyés quand
         *  le proxy les demande, une fois) ; null sans proxy valable. */
        @Synchronized
        fun client(): OkHttpClient? {
            val hp = parse(address.value) ?: return null
            val name = user.value
            val secret = password()
            val key = "${hp.first}|${hp.second}|$name|${secret.hashCode()}"
            cachedClient?.let { if (key == cachedKey) return it }
            val builder = Http.client.newBuilder()
                .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(hp.first, hp.second)))
                .callTimeout(15, TimeUnit.SECONDS)
            if (name.isNotEmpty()) {
                val credential = Credentials.basic(name, secret)
                builder.proxyAuthenticator(object : Authenticator {
                    override fun authenticate(route: Route?, response: Response): Request? {
                        // Déjà refusés avec ces identifiants : on n'insiste pas.
                        if (response.request.header("Proxy-Authorization") != null) {
                            Logger.warn("PROXY", "Mon proxy : identifiants refusés", "HTTP ${response.code}" + (if (slot > 1) " · #$slot" else ""))
                            return null
                        }
                        Logger.trace("PROXY", "Mon proxy demande les identifiants", if (slot > 1) "#$slot" else null)
                        return response.request.newBuilder().header("Proxy-Authorization", credential).build()
                    }
                })
            }
            return builder.build().also {
                cachedClient = it
                cachedKey = key
            }
        }

        /** Playlists de la vidéo d'un direct servi par ce proxy : le lecteur
         *  les lira par lui (fetchPlaylist). */
        fun route(urls: Collection<String>) {
            synchronized(routed) {
                for (u in urls) {
                    routed.remove(u)
                    routed.add(u)
                }
                while (routed.size > MAX_ROUTES) routed.remove(routed.first())
            }
        }

        internal fun routes(url: String): Boolean = synchronized(routed) { url in routed }
    }

    private val all = SLOTS.map { Slot(it) }

    /** Le proxy n (1 à 5). */
    fun of(slot: Int): Slot = all[slot - 1]

    /** Source du proxy n : « proxy », puis « proxy2 »… */
    fun id(slot: Int): String = if (slot == 1) Config.MY_PROXY_SOURCE else "${Config.MY_PROXY_SOURCE}$slot"

    /** Numéro du proxy d'une source (« proxy3 » → 3), null pour une autre. */
    fun slotOf(id: String): Int? {
        if (id == Config.MY_PROXY_SOURCE) return 1
        if (!id.startsWith(Config.MY_PROXY_SOURCE)) return null
        val n = id.removePrefix(Config.MY_PROXY_SOURCE).toIntOrNull() ?: return null
        return n.takeIf { it >= 2 && it in SLOTS }
    }

    /** Sources des proxys réglés, dans l'ordre des réglages. */
    val configuredIds: List<String> get() = all.filter { it.configured }.map { it.id }

    /**
     * (hôte, port) d'une adresse « hôte:port » : un nom de domaine, une IPv4
     * ou une IPv6 entre crochets, et un port de 1 à 65535 ; « http:// » devant
     * est toléré. « https:// » est refusé, comme sur l'iPhone : la connexion
     * au proxy se fait en HTTP (un vrai proxy HTTPS échouait sans un mot, et
     * des identifiants passaient en clair alors qu'on croyait chiffrer).
     * null si elle ne va pas.
     */
    fun parse(raw: String): Pair<String, Int>? {
        var v = raw.trim()
        if (v.isEmpty() || v.length > 200) return null
        if (v.startsWith("https://", ignoreCase = true)) return null
        if (v.startsWith("http://", ignoreCase = true)) v = v.substring("http://".length)
        v = v.trimEnd('/')
        val host: String
        val port: String
        if (v.startsWith("[")) {
            val end = v.indexOf(']')
            if (end < 2 || v.getOrNull(end + 1) != ':') return null
            host = v.substring(1, end)
            port = v.substring(end + 2)
            if (!host.contains(':') ||
                !host.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) return null
        } else {
            val i = v.lastIndexOf(':')
            if (i <= 0) return null
            host = v.substring(0, i)
            port = v.substring(i + 1)
            if (host.length > 253 || host.startsWith('.') || host.endsWith('.') || host.startsWith('-') || host.contains("..")) return null
            if (!host.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '.' }) return null
        }
        if (port.isEmpty() || port.length > 5 || !port.all { it in '0'..'9' }) return null
        val n = port.toInt()
        if (n !in 1..65535) return null
        return Pair(host.lowercase(), n)
    }

    private fun format(hp: Pair<String, Int>): String =
        if (hp.first.contains(':')) "[${hp.first}]:${hp.second}" else "${hp.first}:${hp.second}"

    /** Le proxy a répondu, mais par un refus : `code` (403, 404 : direct terminé…). */
    class Refused(val code: Int) : IOException("Mon proxy : HTTP $code")

    /**
     * Playlist lue par le proxy qui a servi son direct (fil du lecteur,
     * PlaylistRewritingDataSource) ; null si elle n'est pour aucun (lue en
     * direct, comme avant) ou si ce proxy a été retiré entre-temps. Échec :
     * IOException, le lecteur réessaie comme après une coupure ; Refused si
     * le proxy a transmis un refus.
     */
    @Throws(IOException::class)
    fun fetchPlaylist(url: String): ByteArray? {
        val proxy = all.firstOrNull { it.routes(url) } ?: return null
        val c = proxy.client() ?: return null
        val request = try {
            Request.Builder().url(url).header("User-Agent", Config.USER_AGENT).build()
        } catch (e: IllegalArgumentException) {
            Logger.warn("PROXY", "Mon proxy : adresse de playlist invalide", e.javaClass.simpleName)
            return null
        }
        return c.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw Refused(r.code)
            r.body?.bytes() ?: ByteArray(0)
        }
    }
}
