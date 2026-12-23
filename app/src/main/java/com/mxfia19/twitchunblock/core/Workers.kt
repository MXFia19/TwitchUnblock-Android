package com.mxfia19.twitchunblock.core

import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Routes des Workers qui ne touchent pas à la base D1 (lives, VODs) : le
 * personnel d'abord, puis le principal et ses secours. Un Worker en panne ou
 * au quota du jour (429 « error code: 1027 ») est mis de côté (jusqu'à minuit
 * UTC pour le quota, 30 min sinon). Comme workerJSON (iOS).
 */
object Workers {
    private val downUntil = ConcurrentHashMap<String, Long>()

    private fun isDown(base: String) = (downUntil[base] ?: 0L) > System.currentTimeMillis()

    /** Worker tel que noté au journal : jamais l'adresse du Worker personnel. */
    private fun shown(base: String): String = if (base == AppState.customWorker) "(Worker personnel)" else base

    private fun nextUtcMidnight(): Long {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    private fun ordered(): List<String> {
        val bases = AppState.lookupBases
        return bases.filter { !isDown(it) } + bases.filter { isDown(it) }
    }

    /** Quota (429) ou Worker injoignable derrière Cloudflare (502 à 504, 520 à 530). */
    private fun down(code: Int) = code == 429 || code in 502..504 || code in 520..530

    private fun markFailure(base: String, body: String, count: Int) {
        if (count <= 1) return
        val quota = body.contains("1027")
        downUntil[base] = if (quota) nextUtcMidnight() else System.currentTimeMillis() + 30 * 60_000L
        Logger.info("WORKER", "Worker mis de côté", "${shown(base)} · " + (if (quota) "jusqu'à minuit UTC" else "30 min"))
    }

    /** Le Worker personnel a répondu, mais pas comme un Worker TwitchUnblock
     *  (404 d'un Worker effacé, page d'un autre site, accès protégé) : les
     *  nôtres répondent toujours en JSON, « error » compris. */
    private fun foreign(base: String, r: HttpResult): Boolean =
        base == AppState.customWorker && parseJson(r.body).let { it == null || (r.code != 200 && !it.has("error")) }

    /** JSON d'une route ; un refus du Worker lui-même (404…) n'est pas une
     *  panne : un autre répondrait pareil, on s'arrête là. `refused` : le
     *  corps de ce refus (direct bloqué par pays…). Une erreur 500 passe au
     *  suivant sans mettre le Worker de côté (une seule route peut échouer) ;
     *  celles de Cloudflare (502 à 504, 520 à 530) l'écartent. */
    suspend fun json(path: String, refused: ((String) -> Unit)? = null): JSONObject? = json(path, ordered(), refused)

    internal suspend fun json(path: String, bases: List<String>, refused: ((String) -> Unit)?): JSONObject? {
        val unreachable = mutableListOf<String>()
        var failure: String? = null
        for (base in bases) {
            val r = Http.get(base + path, timeout = 20)
            if (r == null) {
                Logger.warn("WORKER", "Worker injoignable", shown(base))
                unreachable += base
                continue
            }
            if (down(r.code)) {
                markFailure(base, r.body, bases.size)
                Logger.warn("WORKER", if (r.body.contains("1027")) "Quota du jour atteint (1027)" else "Worker indisponible (${r.code})", shown(base))
                continue
            }
            if (r.code >= 500 || foreign(base, r)) {
                Logger.warn("WORKER", if (r.code >= 500) "Erreur du Worker (${r.code}), suivant" else "Pas une réponse de Worker (${r.code}), suivant", shown(base))
                if (r.code >= 500) failure = r.body
                continue
            }
            for (b in unreachable) {
                downUntil[b] = System.currentTimeMillis() + 30 * 60_000L
                Logger.info("WORKER", "Worker mis de côté", "${shown(b)} · injoignable · 30 min")
            }
            if (base != bases.first()) Logger.info("WORKER", "Réponse d'un autre Worker", shown(base))
            if (r.code != 200) {
                // 404 : pas noté par NetFail (attendu), mais c'est la réponse.
                if (r.code == 404) Logger.info("WORKER", "Refus du Worker", "HTTP 404 · ${path.substringBefore('?')}")
                refused?.invoke(r.body)
                return null
            }
            // Jeton de séance du proxy (« tu ») des réponses qui en portent un.
            val json = parseJson(r.body)
            if (json == null) Logger.warn("WORKER", "Réponse du Worker illisible", "${path.substringBefore('?')} · ${r.body.length} caractères")
            return json?.also { ProxyToken.note(it, base, r.url) }
        }
        failure?.let { refused?.invoke(it) }
        Logger.warn("WORKER", "Aucun Worker n'a répondu", path.substringBefore('?'))
        return null
    }

    /** Playlist par le proxy d'un Worker, avec le jeton de séance s'il est
     *  connu (ProxyToken : nos Workers seulement). */
    fun proxiedPlaylist(url: String, base: String) =
        ProxyToken.withToken("$base/api/proxy?url=${Http.encode(url)}&isVod=false")

    /** Worker qui sert vraiment cette playlist par son proxy ; null si aucun. */
    suspend fun workingProxyBase(url: String): String? {
        val bases = ordered()
        for (base in bases) {
            ProxyToken.ensure(base)
            val r = Http.get(proxiedPlaylist(url, base), timeout = 15) ?: continue
            if (down(r.code)) {
                markFailure(base, r.body, bases.size)
                continue
            }
            if (r.code >= 500) continue
            // Il renvoie vers un autre serveur (TokenGuard ne suit pas) : le suivant.
            if (r.code in 300..399) continue
            val ok = r.code == 200 && r.body.startsWith("#EXTM3U")
            if (!ok) Logger.warn("WORKER", "Proxy du Worker : playlist refusée", "HTTP ${r.code} · ${shown(base)}")
            return if (ok) base else null
        }
        Logger.trace("WORKER", "Aucun proxy de Worker pour cette playlist")
        return null
    }
}
