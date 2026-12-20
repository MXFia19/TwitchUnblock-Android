package com.mxfia19.twitchunblock.core

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/** Requêtes GQL publiques de Twitch (sans compte), comme TwitchAPI.swift. */
object Gql {
    private const val URL = "https://gql.twitch.tv/gql"

    /** Texte sûr dans une requête GQL écrite à la main. */
    fun str(s: String): String {
        val out = StringBuilder()
        for (ch in s) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n', '\r', '\t' -> out.append(' ')
                else -> if (ch.code >= 0x20) out.append(ch)
            }
        }
        return out.toString()
    }

    private fun headers(clientId: String, deviceId: Boolean = true): Map<String, String> = buildMap {
        put("Client-ID", clientId)
        put("User-Agent", Config.USER_AGENT)
        if (deviceId) put("Device-ID", "MkMq8a9${Random.nextInt(100000, 999999)}")
    }

    /** Réponse entière (data et errors) ; null sans réponse lisible.
     *  `deviceId` faux : sans en-tête Device-ID (jeton du direct, voir
     *  LiveApi.accessToken). `via` : par Mon proxy (MyProxy.kt). */
    suspend fun raw(query: String, variables: JSONObject? = null, timeout: Long = 10, deviceId: Boolean = true,
                    via: OkHttpClient? = null): JSONObject? = post(query, variables, timeout, deviceId, via).second

    /** Code HTTP (0 sans réponse) et réponse lue (200 seulement). */
    private suspend fun post(query: String, variables: JSONObject?, timeout: Long, deviceId: Boolean,
                             via: OkHttpClient?): Pair<Int, JSONObject?> {
        val body = JSONObject().put("query", query)
        if (variables != null) body.put("variables", variables)
        val r = Http.postJson(URL, body.toString(), headers(Config.GQL_CLIENT_ID, deviceId), timeout, via)
            ?: return Pair(0, null)
        val json = if (r.code == 200) parseJson(r.body) else null
        // Échec HTTP noté par NetFail ; ici, un 200 illisible (aussi pour raw).
        if (r.code == 200 && json == null) Logger.warn("GQL", "Réponse illisible", "${label(query)} · ${r.body.length} caractères")
        return Pair(r.code, json)
    }

    /** `data` d'une requête avec variables ; null sans réponse (réseau) ou
     *  refusée (le code HTTP au journal : 429, 5xx passaient pour le réseau). */
    suspend fun request(query: String, variables: JSONObject = JSONObject()): JSONObject? {
        val (code, json) = post(query, variables, 15, true, null)
        if (json == null) {
            if (code == 0) Logger.warn("GQL", "Requête sans réponse (réseau)", query.take(60))
            else if (code != 200) Logger.warn("GQL", "Requête refusée", "HTTP $code · ${query.take(60)}")
            return null
        }
        if (json.has("errors")) Logger.warn("GQL", "Requête refusée", "${errorSummary(json)} · ${label(query)}")
        return json.obj("data")
    }

    /** Requête écrite à la main, pour le journal : ce qui suit sa première
     *  accolade (« user(login: …) { stream { … » plutôt que « query(… »). */
    fun label(query: String): String = query.substringAfter('{').trim().take(60)

    /** Messages d'erreur d'une réponse (codes compris), pour le journal. */
    fun errorSummary(json: JSONObject?): String {
        val errors = json?.arr("errors")?.objects().orEmpty()
        if (errors.isEmpty()) return "réponse inattendue"
        return errors.take(3).joinToString(" | ") { e ->
            listOfNotNull(e.str("message"), e.obj("extensions")?.str("code")).joinToString(" · ")
        }
    }

    private fun integrityRefused(json: JSONObject): Boolean =
        json.arr("errors")?.objects().orEmpty().any { e ->
            e.obj("extensions")?.str("code") == "IntegrityCheckFailed" ||
                (e.str("message")?.lowercase()?.contains("integrity check") ?: false)
        }

    /** Page suivante d'une liste, avec le Client-ID d'Android. null : panne ;
     *  `second` vrai : Twitch refuse (intégrité, 400/401/403). */
    suspend fun next(query: String, variables: JSONObject): Pair<JSONObject?, Boolean>? {
        val body = JSONObject().put("query", query).put("variables", variables)
        val r = Http.postJson(URL, body.toString(), mapOf("Client-ID" to Config.GQL_NEXT_CLIENT_ID), 15) ?: return null
        if (r.code == 400 || r.code == 401 || r.code == 403) {
            Logger.warn("GQL", "Page suivante refusée (HTTP ${r.code})")
            return Pair(null, true)
        }
        if (r.code != 200) return null
        val json = parseJson(r.body)
        if (json == null) {
            Logger.warn("GQL", "Page suivante illisible", label(query))
            return null
        }
        if (integrityRefused(json)) {
            Logger.warn("GQL", "Page suivante refusée (intégrité)")
            return Pair(null, true)
        }
        if (json.has("errors")) Logger.warn("GQL", "Page suivante : erreurs", "${errorSummary(json)} · ${label(query)}")
        return Pair(json.obj("data"), false)
    }

    /** Une page de liste : la 1ʳᵉ (`after` nul) par le Client-ID web, la
     *  suite par celui d'Android, `after` passé en variable `$after`. */
    suspend fun listPage(query: String, variables: JSONObject, after: String?): Pair<JSONObject?, Boolean>? {
        if (after == null) {
            val d = request(query, variables) ?: return null
            return Pair(d, false)
        }
        val vars = JSONObject(variables.toString()).put("after", after)
        return next(query, vars)
    }

    /** Curseur de la page suivante d'une connexion (seulement s'il y a une suite). */
    fun nextCursor(connection: JSONObject?): String? {
        if (connection?.obj("pageInfo")?.bool("hasNextPage") != true) return null
        val edges = connection?.arr("edges") ?: return null
        if (edges.length() == 0) return null
        return edges.optJSONObject(edges.length() - 1)?.str("cursor")?.takeIf { it.isNotEmpty() }
    }

    fun vars(vararg pairs: Pair<String, Any?>): JSONObject {
        val o = JSONObject()
        for ((k, v) in pairs) {
            when (v) {
                null -> {}
                is List<*> -> o.put(k, JSONArray(v))
                else -> o.put(k, v)
            }
        }
        return o
    }
}
