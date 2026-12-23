package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Réponse lue : code HTTP et corps (texte) ; `quota` et `retryAfter` :
 *  l'avis de la réserve du quota du Worker (QuotaPause) ; `url` : l'adresse
 *  qui a vraiment répondu, redirections suivies (ProxyToken.note). */
class HttpResult(val code: Int, val body: String, val quota: String? = null, val retryAfter: String? = null,
                 val url: HttpUrl? = null) {
    val ok: Boolean get() = code in 200..299
}

/** Journal détaillé : chaque requête des clients de l'app (Http.client et
 *  ceux qui en dérivent, Mon proxy compris) — méthode, hôte et chemin sans
 *  paramètres (morceaux de plus de 40 caractères masqués : signature des
 *  playlists), opération GQL, code, temps de réponse et taille. Ni segments
 *  vidéo ni images (emotes, badges, vignettes : des centaines à l'ouverture
 *  d'un chat). Réglage coupé : la requête passe telle quelle. */
object NetTrace : Interceptor {
    private val MEDIA = Regex("\\.(ts|mp4|m4s|aac|m4a|png|jpe?g|gif|webp|avif|svg)$", RegexOption.IGNORE_CASE)
    private val IMAGE_HOSTS = setOf("static-cdn.jtvnw.net", "cdn.7tv.app", "cdn.betterttv.net", "cdn.frankerfacez.com", "clips-media-assets2.twitch.tv")
    private val OPERATION = Regex("\"operationName\"\\s*:\\s*\"([A-Za-z0-9_]{1,60})\"")

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (!Logger.detailed || isMedia(url)) return chain.proceed(request)
        val started = android.os.SystemClock.elapsedRealtime()
        val target = target(request)
        try {
            val response = chain.proceed(request)
            val ms = android.os.SystemClock.elapsedRealtime() - started
            val length = response.body?.contentLength() ?: -1L
            val size = when {
                length < 0 -> "taille ?"
                length >= 10_240 -> "${length / 1024} Ko"
                else -> "$length o"
            }
            Logger.trace("RÉSEAU", "${request.method} $target → ${response.code}", "$ms ms · $size")
            return response
        } catch (e: IOException) {
            Logger.trace("RÉSEAU", "${request.method} $target en échec",
                "${android.os.SystemClock.elapsedRealtime() - started} ms · ${e.javaClass.simpleName}")
            throw e
        }
    }

    /** Segment vidéo ou image : jamais noté requête par requête. */
    fun isMedia(url: HttpUrl): Boolean = url.host in IMAGE_HOSTS || MEDIA.containsMatchIn(url.encodedPath)

    /** « hôte/chemin (Opération) » d'une requête : sans paramètres, morceaux
     *  de plus de 40 caractères masqués, hôte en adresse IP masqué. */
    fun target(request: Request): String {
        val url = request.url
        val path = url.pathSegments.joinToString("/") { if (it.length > 40) "…" else it }
        val host = if (NetFail.isIp(url.host)) "(adresse IP)" else url.host
        var target = "$host/$path".take(120)
        operation(request)?.let { target += " ($it)" }
        return target
    }

    /** Nom de l'opération d'une requête GQL (« PlaybackAccessToken »). */
    private fun operation(request: Request): String? {
        if (request.url.host != "gql.twitch.tv") return null
        val body = request.body ?: return null
        return try {
            if (body.contentLength() !in 1..32_768) return null
            val buffer = okio.Buffer()
            body.writeTo(buffer)
            OPERATION.find(buffer.readUtf8())?.groupValues?.get(1)
        } catch (e: Exception) {
            null
        }
    }
}

/** Requêtes de l'app (Http.send, Http.headBytes) en échec — pas de réponse,
 *  réponse coupée, ou code 400 et plus —, notées une fois en avertissement :
 *  méthode, hôte et chemin sans paramètres, cause, durée. Laissées au seul
 *  NetTrace (journal détaillé) : 404/410 (attendus : emotes d'une chaîne
 *  sans jeu tiers, fichier absent), le refus d'un HEAD (sonde d'existence)
 *  et la même panne répétée en moins de
 *  30 s (playlist relue pendant une coupure) ; segments et images jamais
 *  notés. Adresses IP retirées des messages d'erreur. */
object NetFail {
    private const val REPEAT_MS = 30_000L
    private val last = HashMap<String, Long>()
    private val IPV4 = Regex("(?<![0-9.])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?![0-9.])")
    private val IPV6 = Regex("(?<![0-9A-Fa-f:])(?:[0-9A-Fa-f]{0,4}:){2,7}[0-9A-Fa-f]{0,4}(?![0-9A-Fa-f:])")

    fun isIp(host: String): Boolean = IPV4.matches(host) || (host.contains(':') && IPV6.matches(host.trim('[', ']')))

    /** Adresses IP d'un texte remplacées par « … ». */
    fun noIp(text: String): String = IPV6.replace(IPV4.replace(text, "…"), "…")

    /** Texte d'une erreur pour le journal : classe et message, sans adresse IP, 200 caractères au plus. */
    fun describe(e: Throwable): String = noIp("${e.javaClass.simpleName}: ${e.message}").take(200)

    /** Adresse lisible au journal : sans paramètres ni fragment, jetons et IP retirés. */
    fun safeUrl(url: String): String = noIp(Logger.scrub(url.substringBefore('?').substringBefore('#'))).take(120)

    fun note(request: Request, cause: String, started: Long, viaProxy: Boolean, code: Int = 0) {
        val url = request.url
        // HEAD avec réponse : sonde d'existence (storyboard d'une VOD, passages coupés), refus attendu.
        if (code == 404 || code == 410 || NetTrace.isMedia(url) || (code > 0 && request.method == "HEAD")) return
        val now = android.os.SystemClock.elapsedRealtime()
        val ms = now - started
        val key = "${request.method} ${url.host}${url.encodedPath} $cause"
        val repeated = synchronized(last) {
            val before = last[key]
            if (before != null && now - before < REPEAT_MS) {
                true
            } else {
                if (last.size > 200) last.clear()
                last[key] = now
                false
            }
        }
        if (repeated) return
        Logger.warn("NET", "Requête en échec",
            "${request.method} ${NetTrace.target(request)} · $cause · $ms ms" + (if (viaProxy) " · par Mon proxy" else ""))
    }
}

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .addInterceptor(NetTrace)
        .addNetworkInterceptor(TokenGuard(ProxyToken::isOurs))
        .build()

    /** Client du lecteur, pour les adresses qui portent le jeton du proxy
     *  (TokenDataSource) : le même, sans la note de chaque requête au journal
     *  détaillé (le lecteur a la sienne). */
    val playerClient: OkHttpClient = client.newBuilder().apply { interceptors().remove(NetTrace) }.build()

    private val JSON = "application/json".toMediaType()

    /** Requête annulable ; null si pas de réponse (réseau, délai dépassé).
     *  `timeout` : secondes pour tout l'échange (0 = délais du client).
     *  `via` : autre client (Mon proxy, MyProxy.kt), sinon celui de l'app. */
    suspend fun send(request: Request, timeout: Long = 15, via: OkHttpClient? = null): HttpResult? {
        val base = via ?: client
        val c = if (timeout > 0) base.newBuilder().callTimeout(timeout, TimeUnit.SECONDS).build() else base
        val started = android.os.SystemClock.elapsedRealtime()
        return suspendCancellableCoroutine { cont ->
            val call = c.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // Annulée par l'app (écran quitté) : rien à noter.
                    if (cont.isActive) NetFail.note(request, NetFail.describe(e), started, via != null)
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { HttpResult(it.code, it.body?.string() ?: "", it.header("X-TU-Quota"), it.header("Retry-After"), it.request.url) }
                    } catch (e: IOException) {
                        if (cont.isActive) NetFail.note(request, "réponse coupée · ${NetFail.describe(e)}", started, via != null)
                        null
                    }
                    if (result != null && result.code >= 400 && cont.isActive) {
                        NetFail.note(request, "HTTP ${result.code}", started, via != null, result.code)
                    }
                    if (cont.isActive) cont.resume(result)
                }
            })
        }
    }

    private fun builder(url: String, headers: Map<String, String>): Request.Builder? = try {
        Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
    } catch (e: IllegalArgumentException) {
        Logger.warn("NET", "Adresse invalide", NetFail.safeUrl(url))
        null   // adresse invalide
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeout: Long = 15,
                    via: OkHttpClient? = null): HttpResult? {
        val b = builder(url, headers) ?: return null
        return send(b.build(), timeout, via)
    }

    suspend fun head(url: String, headers: Map<String, String> = emptyMap(), timeout: Long = 8): Int? {
        val b = builder(url, headers) ?: return null
        return send(b.head().build(), timeout)?.code
    }

    /** Les `max` premiers octets d'une réponse 200, le reste n'étant pas
     *  téléchargé (tête d'une playlist de VOD, segment d'initialisation) ;
     *  null sans réponse ou avec un autre code. */
    suspend fun headBytes(url: String, headers: Map<String, String> = emptyMap(), max: Int = 16_384,
                          timeout: Long = 8): ByteArray? {
        val b = builder(url, headers) ?: return null
        val c = client.newBuilder().callTimeout(timeout, TimeUnit.SECONDS).build()
        val request = b.build()
        val started = android.os.SystemClock.elapsedRealtime()
        return suspendCancellableCoroutine { cont ->
            val call = c.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) NetFail.note(request, NetFail.describe(e), started, false)
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (response.code >= 400 && cont.isActive) {
                        NetFail.note(request, "HTTP ${response.code}", started, false, response.code)
                    }
                    val bytes = try {
                        response.use { r ->
                            val source = r.body?.source()
                            if (r.code != 200 || source == null) null
                            else {
                                source.request(max.toLong())   // jusqu'à max octets, ou la fin
                                source.buffer.readByteArray(minOf(max.toLong(), source.buffer.size))
                            }
                        }
                    } catch (e: IOException) {
                        if (cont.isActive) NetFail.note(request, "réponse coupée · ${NetFail.describe(e)}", started, false)
                        null
                    }
                    if (cont.isActive) cont.resume(bytes)
                }
            })
        }
    }

    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap(),
                         timeout: Long = 15, via: OkHttpClient? = null): HttpResult? {
        val b = builder(url, headers) ?: return null
        return send(b.post(json.toRequestBody(JSON)).build(), timeout, via)
    }

    suspend fun postForm(url: String, form: Map<String, String>, timeout: Long = 15): HttpResult? {
        val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        val b = builder(url, emptyMap()) ?: return null
        return send(b.post(body).build(), timeout)
    }

    /** Autre méthode (DELETE…), corps JSON facultatif ; null aussi si la
     *  méthode refuse ce corps (POST sans corps). */
    suspend fun request(method: String, url: String, headers: Map<String, String> = emptyMap(),
                        json: String? = null, timeout: Long = 15): HttpResult? {
        val b = builder(url, headers) ?: return null
        val req = try {
            b.method(method, json?.toRequestBody(JSON)).build()
        } catch (e: IllegalArgumentException) {
            Logger.warn("NET", "Requête impossible", "$method · ${NetFail.describe(e)}")
            return null
        }
        return send(req, timeout)
    }

    /** Valeur encodée pour une adresse (RFC 3986 : seuls A-Z a-z 0-9 - . _ ~ restent). */
    fun encode(value: String): String {
        val out = StringBuilder()
        for (b in value.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '.' || ch == '_' || ch == '~') {
                out.append(ch)
            } else {
                out.append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 0xF])
            }
        }
        return out.toString()
    }
}
