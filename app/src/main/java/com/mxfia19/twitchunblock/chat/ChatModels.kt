package com.mxfia19.twitchunblock.chat

/** Morceau d'un message : texte, emote (image), mention, lien. */
sealed class ChatToken {
    data class Text(val text: String) : ChatToken()
    /** Pour sa fiche : `source` (« twitch », « 7tv », « bttv », « ffz »), son
     *  id chez Twitch, son auteur s'il est connu, emote de la chaîne ou globale. */
    data class Emote(val name: String, val url: String, val ratio: Float = 1f, val zeroWidth: Boolean = false,
                     val source: String = "twitch", val twitchId: String? = null, val author: String? = null,
                     val channel: Boolean = false,
                     /** Son id chez 7TV, BTTV ou FFZ : lien vers sa page. */
                     val sourceId: String? = null,
                     /** Nom d'origine (7TV), quand la chaîne l'a renommée. */
                     val original: String? = null,
                     /** Emote personnelle d'un abonné BetterTTV Pro. */
                     val personal: Boolean = false,
                     /** Emote d'abonné que le compte n'a pas (sélecteur) : sa fiche, pas d'ajout. */
                     val locked: Boolean = false) : ChatToken() {
        /** Pas une emote : un badge touché (« badge », `url` son image) ou un
         *  GIF du clavier GIF de Twitch (« gif », `name` son texte), qui
         *  passent par la même fiche. */
        val isInfoOnly: Boolean get() = source == "badge" || source == "gif"
    }
    data class Mention(val name: String) : ChatToken()
    data class Link(val url: String) : ChatToken()
}

data class ChatMessage(
    val id: String,
    val login: String,
    val name: String,
    /** Couleur du pseudo (ARGB), déjà rendue lisible sur fond sombre. */
    val color: Int,
    /** Adresses des badges devant le pseudo. */
    val badges: List<String>,
    val tokens: List<ChatToken>,
    /** « /me » : tout le message dans la couleur du pseudo. */
    val action: Boolean = false,
    /** Message du système (abonnement, raid, modération…), seul ou au-dessus
     *  du message de la personne. */
    val notice: String? = null,
    /** On y est mentionné. */
    val highlight: Boolean = false,
    /** Envoyé avec « Mettre mon message en évidence » (points de chaîne,
     *  msg-id highlighted-message) : fond jaune, sauf chatPlainHighlights. */
    val pointsHighlight: Boolean = false,
    val deleted: Boolean = false,
    val time: Long = System.currentTimeMillis(),
    /** Badges tels que Twitch les donne (« subscriber/12 ») : les images sont
     *  refaites une fois les badges chargés (ChatClient). */
    val badgeIds: List<String> = emptyList(),
    /** Annonce (/announce) : sa couleur (ARGB), un trait et un fond teinté. */
    val accent: Int? = null,
    /** À la place de l'heure (chat d'une VOD : sa position dans la vidéo). */
    val timeLabel: String? = null,
    /** Identifiant Twitch de l'auteur : ses emotes personnelles BTTV Pro. */
    val userId: String? = null,
    /** Réponse : à qui (pseudo affiché) et à quoi (texte du message d'origine). */
    val replyTo: String? = null,
    val replyBody: String? = null,
    /** Message auquel celui-ci répond, et la racine de son fil. */
    val parentId: String? = null,
    val threadId: String? = null,
    /** Premier message de la personne dans ce chat (tag first-msg). */
    val firstMessage: Boolean = false,
    /** Repêché dans l'historique (recent-messages) : marqué d'une horloge. */
    val historical: Boolean = false,
    /** Raid entrant : la chaîne qui arrive (lien vers elle). */
    val raider: String? = null,
    /** Notice de Twitch (msg-id d'un USERNOTICE : « sub », « subgift »,
     *  « raid »…), null pour un message ordinaire : filtres du chat. */
    val noticeKind: String? = null,
    /** Fond alterné : ligne teintée (une sur deux parmi celles affichées),
     *  fixé à l'arrivée pour ne rien inverser quand la liste avance. */
    val alt: Boolean = false,
)

/** Ligne IRC lue : tags, préfixe, commande, paramètres, texte final. */
class IrcLine(
    val tags: Map<String, String>,
    val prefix: String?,
    val command: String,
    val params: List<String>,
    val trailing: String?,
) {
    /** Pseudo de l'expéditeur (« nick!user@host »). */
    val nick: String? get() = prefix?.substringBefore('!')?.takeIf { it.isNotEmpty() && !it.contains('.') }
}

object Irc {
    fun parse(line: String): IrcLine? {
        var rest = line
        var tags: Map<String, String> = emptyMap()
        if (rest.startsWith("@")) {
            val sp = rest.indexOf(' ')
            if (sp < 0) return null
            tags = parseTags(rest.substring(1, sp))
            rest = rest.substring(sp + 1)
        }
        var prefix: String? = null
        if (rest.startsWith(":")) {
            val sp = rest.indexOf(' ')
            if (sp < 0) return null
            prefix = rest.substring(1, sp)
            rest = rest.substring(sp + 1)
        }
        var trailing: String? = null
        val ti = rest.indexOf(" :")
        if (ti >= 0) {
            trailing = rest.substring(ti + 2)
            rest = rest.substring(0, ti)
        } else if (rest.startsWith(":")) {
            trailing = rest.substring(1)
            rest = ""
        }
        val parts = rest.split(' ').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        return IrcLine(tags, prefix, parts[0], parts.drop(1), trailing)
    }

    private fun parseTags(s: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (pair in s.split(';')) {
            val i = pair.indexOf('=')
            if (i < 0) out[pair] = "" else out[pair.substring(0, i)] = unescape(pair.substring(i + 1))
        }
        return out
    }

    /** Valeurs des tags : \s espace, \: point-virgule, \\ barre, \r \n. */
    private fun unescape(v: String): String {
        if (!v.contains('\\')) return v
        val sb = StringBuilder()
        var i = 0
        while (i < v.length) {
            val c = v[i]
            if (c == '\\' && i + 1 < v.length) {
                when (v[i + 1]) {
                    's' -> sb.append(' ')
                    ':' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    'r' -> sb.append('\r')
                    'n' -> sb.append('\n')
                    else -> sb.append(v[i + 1])
                }
                i += 2
            } else {
                if (c != '\\') sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
