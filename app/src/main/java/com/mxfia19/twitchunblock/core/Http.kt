package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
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
 *  l'avis de la réserve du quota du Worker (QuotaPause). */
class HttpResult(val code: Int, val body: String, val quota: String? = null, val retryAfter: String? = null) {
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
        if (!Logger.detailed || url.host in IMAGE_HOSTS || MEDIA.containsMatchIn(url.encodedPath)) return chain.proceed(request)
        val started = android.os.SystemClock.elapsedRealtime()
        val path = url.pathSegments.joinToString("/") { if (it.length > 40) "…" else it }
        var target = "${url.host}/$path".take(120)
        operation(request)?.let { target += " ($it)" }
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

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .addInterceptor(NetTrace)
        .build()

    private val JSON = "application/json".toMediaType()

    /** Requête annulable ; null si pas de réponse (réseau, délai dépassé).
     *  `timeout` : secondes pour tout l'échange (0 = délais du client).
     *  `via` : autre client (Mon proxy, MyProxy.kt), sinon celui de l'app. */
    suspend fun send(request: Request, timeout: Long = 15, via: OkHttpClient? = null): HttpResult? {
        val base = via ?: client
        val c = if (timeout > 0) base.newBuilder().callTimeout(timeout, TimeUnit.SECONDS).build() else base
        return suspendCancellableCoroutine { cont ->
            val call = c.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { HttpResult(it.code, it.body?.string() ?: "", it.header("X-TU-Quota"), it.header("Retry-After")) }
                    } catch (e: IOException) {
                        null
                    }
                    if (cont.isActive) cont.resume(result)
                }
            })
        }
    }

    private fun builder(url: String, headers: Map<String, String>): Request.Builder? = try {
        Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
    } catch (e: IllegalArgumentException) {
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
        return suspendCancellableCoroutine { cont ->
            val call = c.newCall(b.build())
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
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
