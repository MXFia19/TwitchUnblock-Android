package com.mxfia19.twitchunblock.core

/** Une source du direct : un relais (`url`), ou Twitch officiel (sans
 *  adresse). `country` (« RO ») : son nom s'affiche dans la langue de l'app. */
data class LiveSourceItem(val id: String, val url: String? = null, val country: String? = null, val name: String? = null)

/**
 * Sources du direct données par le Worker : les règles, sans réseau ni
 * stockage (voir LiveSourceList). Les mêmes que sources.js du site et que
 * LiveSourceRules de l'iPhone.
 */
object SourceRules {
    /** Liste d'origine : le relais de Moldavie (« bg », le nom qu'il avait à
     *  Sofia), puis Twitch officiel. */
    val BUILT_IN = listOf(LiveSourceItem("bg", "https://bg.twitchunblock.tech"), LiveSourceItem("twitch"))

    /** Un relais est sous notre nom de domaine, sinon il est refusé : même un
     *  Worker détourné n'enverrait personne ailleurs. */
    private val RELAY = Regex("https://(?:[a-z0-9](?:[a-z0-9-]{0,40}[a-z0-9])?\\.){1,3}twitchunblock\\.tech")
    /** Identifiants pris par autre chose (sources perso, compte, réglages). */
    private val TAKEN = Regex("auto|account|worker|unknown|other|custom[0-9]?|proxy[0-9]?|as|pp|al2?|eu2?")
    private val ID = Regex("[a-z][a-z0-9]{1,11}")
    private val COUNTRY = Regex("[A-Z]{2}")
    private val PERSONAL = Regex("(?:custom|proxy)[0-9]?")
    /** Un relais ajouté à distance (« xro »), pour /stats. */
    val ADDED = Regex("x[a-z]{2}[0-9]?")

    fun isPersonal(id: String): Boolean = PERSONAL.matches(id)
    fun isId(id: String): Boolean = ID.matches(id)

    /** Liste reçue, vérifiée ; null si elle ne vaut rien. */
    fun clean(raw: List<LiveSourceItem>): List<LiveSourceItem>? {
        if (raw.isEmpty() || raw.size > 12) return null
        val out = mutableListOf<LiveSourceItem>()
        for (x in raw) {
            if (!ID.matches(x.id) || TAKEN.matches(x.id) || out.any { it.id == x.id }) continue
            if (x.id == "twitch") { out += LiveSourceItem("twitch"); continue }
            if (x.url == null || !RELAY.matches(x.url)) continue
            out += LiveSourceItem(x.id, x.url, x.country?.takeIf { COUNTRY.matches(it) }, x.name?.trim()?.take(40)?.takeIf { it.isNotEmpty() })
        }
        // Twitch officiel : le dernier recours, toujours là.
        if (out.none { it.id == "twitch" }) out += LiveSourceItem("twitch")
        return out
    }

    // ── Ordre de chacun ──
    // Un ordre jamais touché est l'ordre d'origine (« bg,twitch ») : il veut
    // dire « automatique », et suit la liste. Qui choisit exactement celui-là
    // alors que l'automatique est devenu autre : « mine » à la fin, une source
    // inconnue que tout client ignore, dit que c'est un vrai choix.
    private val ORIGIN = BUILT_IN.map { it.id }
    private const val MINE = "mine"

    /** Ordre rangé → ordre à essayer. `ids` : ordre automatique ; `known` :
     *  source perso réglée. Une source coupée ou inconnue est ignorée ; une
     *  nouvelle va après celle qui la précède dans `ids`, jamais devant le
     *  premier choix, et à la fin derrière des sources perso seules. */
    fun complete(saved: List<String>, ids: List<String>, known: (String) -> Boolean): List<String> {
        val at = saved.indexOf(ORIGIN[0])
        val auto = at >= 0 && saved.drop(at).take(ORIGIN.size) == ORIGIN && saved.count { !isPersonal(it) } == ORIGIN.size
        val list = if (auto) saved.take(at) + ids + saved.drop(at + ORIGIN.size) else saved
        val out = list.filter { it in ids || (isPersonal(it) && known(it)) }.distinct().toMutableList()
        for ((n, id) in ids.withIndex()) {
            if (id in out) continue
            val before = ids.take(n).lastOrNull { it in out }
            val i = if (before != null) out.indexOf(before) else out.indexOfFirst { it in ids }
            if (i < 0) out.add(id) else out.add(i + 1, id)
        }
        return out
    }

    /** Ordre choisi → ordre à ranger (voir plus haut). */
    fun toSave(order: List<String>, ids: List<String>): List<String> {
        val own = order.filter { !isPersonal(it) }
        val at = order.indexOf(ids.first())
        if (own == ids && order.drop(at).take(ids.size) == ids) return order.take(at) + ORIGIN + order.drop(at + ids.size)
        return if (own == ORIGIN) order + MINE else order
    }
}
