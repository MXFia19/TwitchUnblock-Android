package com.mxfia19.twitchunblock.chat

import com.mxfia19.twitchunblock.core.Auth
import com.mxfia19.twitchunblock.core.Gql
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.arr
import com.mxfia19.twitchunblock.core.int
import com.mxfia19.twitchunblock.core.obj
import com.mxfia19.twitchunblock.core.objects
import com.mxfia19.twitchunblock.core.parseJson
import com.mxfia19.twitchunblock.core.str
import org.json.JSONObject

/**
 * Outils de modération du chat, par Helix au nom du compte (droits
 * Auth.MOD_SCOPES, demandés seulement par « Activer les outils de
 * modération ») : liste des présents (la chaîne et ses modérateurs
 * seulement), exclure, bannir, débannir, retirer un message. Twitch ne donne
 * cette liste à personne d'autre : la requête GQL `channel { chatters }`
 * exige un jeton d'intégrité (exclu), l'IRC (NAMES, JOIN) n'annonce plus que
 * le compte lui-même. Comme les fonctions de modération de TwitchAPI.swift (iOS).
 */
object Moderation {
    /** Réponse : code HTTP (0 : Twitch injoignable) et message de Twitch. */
    class Result(val code: Int, val message: String) {
        val ok: Boolean get() = code in 200..299

        /** Clé du texte d'un refus (« {m} » : le message de Twitch). */
        val errorKey: String get() = when (code) {
            401 -> "mod_err_scope"
            403 -> "mod_err_forbidden"
            429 -> "mod_err_rate"
            else -> "mod_err_generic"
        }

        /** Mis à la place de « {m} ». */
        val detail: String get() = message.ifEmpty { if (code > 0) "HTTP $code" else "—" }
    }

    /** Personne de la liste des présents de Twitch. */
    data class Chatter(val id: String, val login: String, val name: String)

    private const val HELIX = "https://api.twitch.tv/helix/"

    private suspend fun send(method: String, path: String, json: String? = null): Pair<Result, JSONObject?> {
        val endpoint = path.substringBefore('?')
        val r = Auth.helixSend(method, HELIX + path, json)
        if (r == null) {
            Logger.warn("CHAT", "Modération : Twitch injoignable", endpoint)
            return Pair(Result(0, ""), null)
        }
        val body = parseJson(r.body)
        val message = body?.str("message") ?: ""
        if (!r.ok) Logger.warn("CHAT", "Modération refusée par Twitch", "$endpoint HTTP ${r.code} $message")
        return Pair(Result(r.code, message), body)
    }

    /** Personnes présentes, par pages de 1000, au plus `limit`, et leur
     *  nombre. Le troisième : refus de Twitch avant la première page. */
    suspend fun chatters(broadcasterId: String, moderatorId: String,
                         limit: Int = 5000): Triple<List<Chatter>, Int, Result?> {
        val users = ArrayList<Chatter>()
        var total = 0
        var after = ""
        do {
            var path = "chat/chatters?broadcaster_id=$broadcasterId&moderator_id=$moderatorId&first=1000"
            if (after.isNotEmpty()) path += "&after=" + Http.encode(after)
            val (r, json) = send("GET", path)
            if (!r.ok) return Triple(users, maxOf(total, users.size), if (users.isEmpty()) r else null)
            total = json?.int("total") ?: total
            for (u in json?.arr("data")?.objects().orEmpty()) {
                val login = u.str("user_login")?.takeIf { it.isNotEmpty() } ?: continue
                val name = u.str("user_name")?.takeIf { it.isNotEmpty() } ?: login
                users += Chatter(u.str("user_id") ?: "", login.lowercase(), name)
            }
            after = json?.obj("pagination")?.str("cursor") ?: ""
        } while (after.isNotEmpty() && users.size < limit)
        Logger.trace("CHAT", "Présents du chat (modération)", "${users.size}/${maxOf(total, users.size)}")
        return Triple(users, maxOf(total, users.size), null)
    }

    /** Exclut un moment (`seconds`, 1 s à 14 jours) ou bannit (null). */
    suspend fun ban(broadcasterId: String, moderatorId: String, userId: String, seconds: Int?): Result {
        val data = JSONObject().put("user_id", userId)
        if (seconds != null) data.put("duration", seconds)
        val (r, _) = send("POST", "moderation/bans?broadcaster_id=$broadcasterId&moderator_id=$moderatorId",
                          JSONObject().put("data", data).toString())
        if (r.ok) Logger.success("CHAT", if (seconds == null) "Personne bannie du chat" else "Personne exclue du chat",
                                 seconds?.let { "$it s" })
        return r
    }

    /** Lève un bannissement ou une exclusion. */
    suspend fun unban(broadcasterId: String, moderatorId: String, userId: String): Result {
        val (r, _) = send("DELETE", "moderation/bans?broadcaster_id=$broadcasterId&moderator_id=$moderatorId&user_id=$userId")
        if (r.ok) Logger.success("CHAT", "Bannissement levé")
        return r
    }

    /** Retire un message (moins de 6 h, pas d'un modérateur). */
    suspend fun deleteMessage(broadcasterId: String, moderatorId: String, messageId: String): Result {
        val (r, _) = send("DELETE", "moderation/chat?broadcaster_id=$broadcasterId&moderator_id=$moderatorId" +
                                    "&message_id=" + Http.encode(messageId))
        if (r.ok) Logger.success("CHAT", "Message retiré du chat")
        return r
    }

    /** VIPs d'une chaîne (GQL public, au plus 100). Les modérateurs, eux, ne
     *  sont pas publics : reconnus à leur badge. */
    suspend fun vips(login: String): Set<String> {
        val d = Gql.request("query(\$l: String!) { user(login: \$l) { vips(first: 100) { edges { node { login } } } } }",
                            JSONObject().put("l", login)) ?: return emptySet()
        return d.obj("user")?.obj("vips")?.arr("edges")?.objects().orEmpty()
            .mapNotNull { it.obj("node")?.str("login")?.lowercase() }.toSet()
    }

    /** Identifiant Twitch d'un pseudo (GQL public), ou null. */
    suspend fun userId(login: String): String? {
        val d = Gql.request("query(\$l: String!) { user(login: \$l) { id } }", JSONObject().put("l", login)) ?: return null
        return d.obj("user")?.str("id")?.takeIf { it.isNotEmpty() }
    }
}
