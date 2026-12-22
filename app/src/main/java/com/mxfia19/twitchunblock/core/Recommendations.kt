package com.mxfia19.twitchunblock.core

import com.mxfia19.twitchunblock.notify.NotifChannels
import com.mxfia19.twitchunblock.web.WebGql
import com.mxfia19.twitchunblock.web.WebSession
import org.json.JSONObject

/**
 * Recommandations de Twitch, les sections de son accueil (personalSections) :
 * « Chaînes live pour toi » (sous les suivies en direct) et « Les
 * spectateurs de X regardent aussi » (page d'une chaîne en direct, fiche du
 * direct). Document écrit sans operationName, Client-ID et identifiant
 * d'appareil de la session web (sans lui, Twitch rend sa liste mondiale,
 * POPULAR_SECTION, gardée seulement en repli), langue de l'app en
 * Accept-Language. Pour toi : la liste du compte avec la session web, sinon
 * celle de la langue ; regardent aussi : sans compte. Aucun jeton
 * d'intégrité. Panne, refus ou liste vide : rien à montrer, la section reste
 * cachée (seulement une ligne au journal). Réglage :
 * BrowsePrefs.recommendations. Fil principal (cache sans verrou).
 */
object Recommendations {
    /** Listes gardées 5 min : pour toi (une), regardent aussi (par chaîne). */
    private const val TTL = 5 * 60_000L
    /** Chaînes dont « regardent aussi » reste en mémoire. */
    private const val SIMILAR_KEPT = 30

    private class Cached(val key: String, val at: Long, val list: List<ChannelBrief>) {
        val fresh: Boolean get() = System.currentTimeMillis() - at < TTL
    }

    private var forYouCache: Cached? = null
    private val similarCache = LinkedHashMap<String, Cached>()

    private const val ITEMS = "type items { __typename ... on PersonalSectionChannel { user { id login displayName " +
        "profileImageURL(width: 70) } content { __typename ... on Stream { title viewersCount createdAt " +
        "previewImageURL(width: 440, height: 248) game { id displayName } freeformTags { name } } } } }"

    val enabled: Boolean get() = BrowsePrefs.recommendations.value

    /** Langue de l'app pour Twitch (liste sans compte, noms des catégories). */
    private fun language(): String = when (AppState.lang) {
        Lang.FR -> "fr-FR"
        Lang.EN -> "en-US"
        Lang.ES -> "es-ES"
        Lang.RU -> "ru-RU"
        Lang.IT -> "it-IT"
        Lang.JA -> "ja-JP"
        Lang.ZH_HANT -> "zh-TW"
    }

    private fun query(section: String, location: String, channel: String?): String {
        val ctx = "platform: \"web\", clientApp: \"twilight\", location: \"$location\", referrerDomain: \"\", " +
            "viewportHeight: 900, viewportWidth: 1400" + (channel?.let { ", channelName: \"$it\"" } ?: "")
        val input = "sectionInputs: [$section]" + (channel?.let { ", contextChannelName: \"$it\"" } ?: "") +
            ", recommendationContext: { $ctx }"
        return "query { personalSections(input: { $input }) { $ITEMS } }"
    }

    /** Chaînes live pour toi (10 environ, déjà triées par Twitch) ; null :
     *  pas de réponse (l'appelant garde sa liste), vide : rien à montrer. */
    suspend fun forYou(): List<ChannelBrief>? {
        if (!enabled) return emptyList()
        val token = WebSession.token?.takeIf { WebSession.active }
        val lang = language()
        val key = (if (token != null) "web${WebSession.generation}" else "anon") + "|" + lang
        forYouCache?.takeIf { it.key == key && it.fresh }?.let {
            Logger.trace("RECO", "Chaînes live pour toi : liste gardée", "${it.list.size}")
            return it.list
        }
        val label = if (token != null) "session web" else "langue $lang"
        val list = fetch("RECOMMENDED_SECTION", "home", null, token, lang, "Chaînes live pour toi", label) ?: return null
        forYouCache = Cached(key, System.currentTimeMillis(), list)
        return list
    }

    /** Les spectateurs de `login` regardent aussi (5 directs), sans la
     *  chaîne ; vide en panne, sans réponse ou pseudo invalide. */
    suspend fun similar(login: String): List<ChannelBrief> {
        val l = login.lowercase()
        // Le pseudo va dans le texte de la requête : validé d'abord.
        if (!enabled || !Links.isValidLogin(l)) return emptyList()
        val lang = language()
        val key = "$l|$lang"
        similarCache[l]?.takeIf { it.key == key && it.fresh }?.let {
            Logger.trace("RECO", "Chaînes « regardent aussi » : liste gardée", "$l · ${it.list.size}")
            return it.list
        }
        val list = fetch("SIMILAR_SECTION", "channel", l, null, lang, "Chaînes « regardent aussi »", l)
            ?.filter { it.login != l } ?: return emptyList()
        similarCache.remove(l)
        similarCache[l] = Cached(key, System.currentTimeMillis(), list)
        while (similarCache.size > SIMILAR_KEPT) similarCache.remove(similarCache.keys.first())
        return list
    }

    /** Une section ; null : pas de réponse lisible ou refus de Twitch. */
    private suspend fun fetch(section: String, location: String, channel: String?, token: String?, lang: String,
                              what: String, detail: String): List<ChannelBrief>? {
        val r = WebGql.raw(query(section, location, channel), token = token, timeout = 10, language = lang)
        val json = r.json
        if (json == null) {
            Logger.warn("RECO", "$what non chargées", "$detail · " + if (r.code == 0) "réseau" else "HTTP ${r.code}")
            return null
        }
        val sections = r.data?.arr("personalSections")
        if (sections == null) {
            Logger.warn("RECO", "$what refusées par Twitch", "$detail · " + WebGql.errors(json).ifEmpty { "réponse sans liste" }.take(160))
            return null
        }
        val bySection = sections.objects().associateBy { it.str("type") ?: "" }
        val picked = bySection[section] ?: bySection["POPULAR_SECTION"]
        val list = picked?.let { channels(it) }.orEmpty()
        val worldwide = picked != null && picked.str("type") != section
        Logger.debug("RECO", "$what reçues", "$detail · ${list.size}" + if (worldwide) " · liste mondiale de Twitch" else "")
        return list
    }

    /** Directs d'une section : seulement les chaînes dont `content` est un
     *  direct (l'union a aussi d'autres types), sans doublon. */
    private fun channels(section: JSONObject): List<ChannelBrief> {
        val out = ArrayList<ChannelBrief>()
        val seen = HashSet<String>()
        for (item in section.arr("items")?.objects().orEmpty()) {
            if (item.str("__typename") != "PersonalSectionChannel") continue
            val user = item.obj("user") ?: continue
            val content = item.obj("content")?.takeIf { it.str("__typename") == "Stream" } ?: continue
            val login = user.str("login")?.lowercase()?.takeIf { Links.isValidLogin(it) } ?: continue
            if (!seen.add(login)) continue
            val stream = BrowseApi.streamFrom(user, content)?.copy(login = login) ?: continue
            out += ChannelBrief(login, user.str("displayName") ?: login, user.str("profileImageURL") ?: "", stream)
        }
        return out
    }

    /** Ce qui s'affiche d'une liste : sans les chaînes de `exclude` (suivies,
     *  chaîne en cours), sans la sienne ni ce qui est masqué (chaîne,
     *  catégorie, tag). `followed` : retirer aussi les chaînes suivies. */
    fun shown(list: List<ChannelBrief>, exclude: Set<String> = emptySet(), followed: Boolean = false): List<ChannelBrief> {
        if (!enabled) return emptyList()
        return list.filter { b ->
            val s = b.stream ?: return@filter false
            b.login !in exclude && !AppState.isOwnChannel(b.login) &&
                !(followed && (NotifChannels.followed(b.login) || Pins.isPinned(b.login))) &&
                !Hidden.hidesChannel(b.login) && !Hidden.hasHiddenTag(s) &&
                (!Hidden.hidesCategory(s.gameId) || FollowedCategories.isFollowed(s.gameId))
        }
    }
}
