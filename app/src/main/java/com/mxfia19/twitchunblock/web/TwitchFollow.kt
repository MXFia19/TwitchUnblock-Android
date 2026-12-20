package com.mxfia19.twitchunblock.web

import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.obj
import com.mxfia19.twitchunblock.core.str
import org.json.JSONObject

/**
 * Suivre une chaîne sur le compte Twitch (session web), comme le cœur de
 * twitch.tv (mêmes requêtes enregistrées). Comme FollowService (iOS).
 */
object TwitchFollow {
    private const val STATUS = "1131e2a2138f219d96db8deda8eb06b217c0669e4fd33b8bed47623fc9764b33"
    private const val FOLLOW = "800e7346bdf7e5278a3c1d3f21b2b56e2639928f86815677a7126b093b2fdd08"
    private const val UNFOLLOW = "f7dae976ebf41c755ae2d758546bfd176b4eeb856656098bb40e0a672ca0d880"

    /** (suivie ?, identifiant de la chaîne) ; null sans réponse. */
    suspend fun status(login: String): Pair<Boolean, String>? {
        val token = WebSession.token ?: return null
        val r = WebGql.query("FollowButton_User", JSONObject().put("login", login.lowercase()), STATUS, token)
        val user = r.data?.obj("user")
        val id = user?.str("id")
        if (user == null || id == null) {
            Logger.warn("FOLLOW", "Statut du suivi sur Twitch indisponible",
                        "$login · " + WebGql.errors(r.json).take(160).ifEmpty { if (r.code == 0) "réseau" else "HTTP ${r.code}" })
            return null
        }
        val self = user.obj("self")
        val following = self != null && self.has("follower") && !self.isNull("follower")
        return Pair(following, id)
    }

    /** Suit ou ne suit plus ; null si Twitch l'a fait, sinon le code du refus (vide s'il n'en donne pas). */
    suspend fun set(channelId: String, follow: Boolean): String? {
        val token = WebSession.token
        if (token == null) {
            Logger.warn("FOLLOW", "Suivi sur Twitch impossible : pas de session web", channelId)
            return ""
        }
        val input = JSONObject().put("targetID", channelId)
        if (follow) input.put("disableNotifications", false)
        val op = if (follow) "FollowButton_FollowUser" else "FollowButton_UnfollowUser"
        val field = if (follow) "followUser" else "unfollowUser"
        val res = WebGql.mutation(WebGql.persisted(op, JSONObject().put("input", input), if (follow) FOLLOW else UNFOLLOW),
                                  token, op)
        val payload = res?.obj("data")?.obj(field)
        val error = payload?.obj("error")
        if (payload != null && error == null && WebGql.errors(res).isEmpty() && !(follow && payload.has("follow") && payload.isNull("follow"))) {
            Logger.success("FOLLOW", if (follow) "Chaîne suivie sur Twitch" else "Chaîne retirée des suivis Twitch", channelId)
            return null
        }
        val code = error?.str("code") ?: ""
        Logger.warn("FOLLOW", "Suivi refusé", if (code.isEmpty()) channelId else "$channelId · $code")
        return code
    }

    /** Requête enregistrée du cœur d'une catégorie sur twitch.tv, pour ne plus
     *  la suivre (comme unfollowCategoryOnTwitch, iOS). */
    private const val UNFOLLOW_GAME = "811e02e396ebba0664f21ff002f2eff3c6f57e8af9aedb4f4dfa77cefd0db43d"
    /** FollowGameButton_FollowGame de twitch.tv (comme l'iPhone, vérifiée le
     *  18/11 : sans compte, Twitch répond « unauthenticated », pas
     *  PersistedQueryNotFound). */
    private const val FOLLOW_GAME = "b846b65ba4bc9a3561dbe2d069d95deed9b9e031bcfda2482d1bedd84a1c2eb3"

    /**
     * Suit une catégorie sur le compte Twitch (série 7), ou ne la suit plus ;
     * vrai si Twitch l'a fait. Même mécanisme que les chaînes : session web
     * et jeton d'intégrité (WebGql.mutation), avec les requêtes enregistrées
     * de twitch.tv (FollowGameButton_FollowGame, FollowGameButton_UnfollowGame,
     * entrée `gameID`), comme l'iPhone ; refusée, l'appelant suit sur
     * l'appareil.
     */
    suspend fun setGame(gameId: String, follow: Boolean): Boolean {
        val token = WebSession.token
        if (token == null) {
            Logger.warn("FOLLOW", "Catégorie : suivi sur Twitch impossible, pas de session web", gameId)
            return false
        }
        if (gameId.isEmpty() || gameId.length > 20 || !gameId.all { it.isDigit() }) {
            Logger.warn("FOLLOW", "Catégorie : identifiant refusé", gameId.take(30))
            return false
        }
        val field = if (follow) "followGame" else "unfollowGame"
        val operation = if (follow) "FollowGameButton_FollowGame" else "FollowGameButton_UnfollowGame"
        val body = WebGql.persisted(operation, JSONObject().put("input", JSONObject().put("gameID", gameId)),
                                    if (follow) FOLLOW_GAME else UNFOLLOW_GAME)
        val res = WebGql.mutation(body, token, operation)
        val payload = res?.obj("data")?.obj(field)
        val errors = WebGql.errors(res)
        if (payload != null && payload.obj("error") == null && errors.isEmpty()) {
            Logger.success("FOLLOW", if (follow) "Catégorie suivie sur Twitch" else "Catégorie retirée des suivis Twitch", gameId)
            return true
        }
        Logger.warn("FOLLOW", if (follow) "Catégorie pas suivie sur Twitch" else "Catégorie pas retirée des suivis Twitch",
                    errors.ifEmpty { null })
        return false
    }
}
