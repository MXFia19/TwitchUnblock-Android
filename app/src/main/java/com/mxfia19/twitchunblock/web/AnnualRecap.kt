package com.mxfia19.twitchunblock.web

import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.arr
import com.mxfia19.twitchunblock.core.obj
import com.mxfia19.twitchunblock.core.objects
import com.mxfia19.twitchunblock.core.str
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

data class RecapChannel(val login: String, val name: String, val avatar: String?,
                        val hours: Double?, val chats: Double?, val points: Double?)

data class RecapCategory(val id: String?, val name: String, val boxArt: String?)

data class RecapEmote(val id: String, val text: String, val count: Double?)

data class ViewerRecap(
    val hoursWatched: Double?, val daysWatched: Double?, val chats: Double?,
    val subsGifted: Double?, val hypeTrains: Double?, val clips: Double?,
    val channels: List<RecapChannel>, val categories: List<RecapCategory>, val emotes: List<RecapEmote>,
) {
    /** Quelque chose à montrer (pas que des 0). */
    val hasContent: Boolean
        get() = listOf(hoursWatched, daysWatched, chats, subsGifted, hypeTrains, clips).any { (it ?: 0.0) > 0 } ||
            channels.isNotEmpty() || categories.isNotEmpty() || emotes.isNotEmpty()
}

data class CreatorRecap(
    val hoursStreamed: Double?, val streams: Double?, val peakViewers: Double?, val hoursWatchedByViewers: Double?,
    val newFollowers: Double?, val newSubs: Double?, val chatMessages: Double?, val clips: Double?, val hypeTrains: Double?,
    val newAffiliate: Boolean, val newPartner: Boolean, val categories: List<RecapCategory>,
) {
    val hasContent: Boolean
        get() = listOf(hoursStreamed, streams, peakViewers, hoursWatchedByViewers, newFollowers, newSubs, chatMessages, clips, hypeTrains)
            .any { (it ?: 0.0) > 0 } || newAffiliate || newPartner || categories.isNotEmpty()
}

/** Rétrospective d'une année ; `error` : raison donnée par Twitch quand il n'y a rien. */
data class AnnualRecapData(val viewer: ViewerRecap?, val creator: CreatorRecap?, val error: String?)

/** Ce que montre la page : l'année affichée, celles qu'on peut choisir (la
 *  dernière d'abord) et sa rétrospective (null : rien pour ce compte). */
data class AnnualRecapPage(val year: Int?, val years: List<Int>, val recap: AnnualRecapData?)

/** Lecture impossible : session refusée (`session`), ou Twitch et réseau. */
class RecapException(val session: Boolean, message: String) : Exception(message)

/**
 * Rétrospective annuelle de Twitch (comme twitch.tv/annual-recap), lue avec
 * la session web : heures, jours, messages, subs offerts, hype trains, clips,
 * chaînes les plus regardées avec leurs heures, catégories, emotes, et la
 * partie streamer s'il y en a une. Même logique que l'iPhone
 * (AnnualRecap.swift) et le site (extension TwitchUnblock Connect 0.7.0) :
 * - la requête est écrite pour l'année demandée (`... on ViewerRecap<année>`)
 *   et se répare seule : un champ que Twitch n'a pas cette année-là
 *   (« Cannot query field "x" on type "T" ») est retiré là où Twitch le dit
 *   (`path`), puis elle repart (20 fois au plus) ;
 * - la dernière année est trouvée seule : l'année en cours dès que Twitch
 *   l'a (YEAR_<année> dans son enum) avec des chiffres pour le compte, sinon
 *   l'année d'avant. Rien à changer en décembre.
 * Lecture seule, sans jeton d'intégrité.
 */
object AnnualRecap {
    const val FIRST_YEAR = 2023
    private const val MAX_FIXES = 20
    /** Relue au plus toutes les 30 min par année, la dernière année toutes les 6 h. */
    private const val YEAR_TTL = 30 * 60_000L
    private const val LATEST_TTL = 6 * 3_600_000L

    private val FIELD_RE = Regex("Cannot query field \"([A-Za-z0-9_]{1,64})\" on type \"[A-Za-z0-9_]{1,64}\"")
    private val UNKNOWN_TYPE_RE = Regex("Unknown type \"(Viewer|Creator)Recap")
    private val LOGIN_RE = Regex("^[a-z0-9_]{1,25}$")
    private val EMOTE_RE = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val ID_RE = Regex("^[0-9]{1,20}$")

    private sealed class YearResult {
        class Found(val recap: AnnualRecapData?) : YearResult()
        object Missing : YearResult()
    }

    private val lock = Mutex()
    /** Session à qui sont les caches (empreinte en mémoire seulement). */
    private var owner: Int? = null
    private var accountId: String? = null
    private val cache = HashMap<Int, Pair<Long, YearResult>>()
    private var latest: Pair<Long, Int?>? = null

    /** Page de l'année `year` (null : la dernière ; plus récente que la dernière : la dernière). */
    suspend fun load(year: Int?): AnnualRecapPage = lock.withLock {
        val token = WebSession.token?.takeIf { !WebSession.expired } ?: throw RecapException(true, "session")
        if (owner != token.hashCode()) {
            owner = token.hashCode()
            accountId = null
            cache.clear()
            latest = null
        }
        val id = userId(token)
        val last = latestYear(id, token) ?: return@withLock AnnualRecapPage(null, emptyList(), null)
        val shown = (year ?: last).coerceAtMost(last).coerceAtLeast(FIRST_YEAR)
        val r = yearResult(shown, id, token)
        AnnualRecapPage(shown, (last downTo FIRST_YEAR).toList(), (r as? YearResult.Found)?.recap)
    }

    /** Compte de la session web (son id va dans la requête). */
    private suspend fun userId(token: String): String {
        accountId?.let { return it }
        return when (val v = WebSessionCheck.identity(token)) {
            is WebSessionCheck.Verdict.Valid ->
                v.id.takeIf { ID_RE.matches(it) }?.also { accountId = it } ?: throw RecapException(false, "id")
            WebSessionCheck.Verdict.Invalid -> throw RecapException(true, "session")
            else -> throw RecapException(false, "réseau")
        }
    }

    private suspend fun latestYear(id: String, token: String): Int? {
        latest?.let { (at, v) -> if (System.currentTimeMillis() - at < LATEST_TTL) return v }
        val now = Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.YEAR)
        var found: Int? = null
        for (y in maxOf(now, FIRST_YEAR) downTo FIRST_YEAR) {
            // Année absente chez Twitch (pas encore dans son enum) : celle d'avant.
            val r = yearResult(y, id, token) as? YearResult.Found ?: continue
            // Année en cours sans chiffres pour ce compte : pas encore sortie.
            if (y == now && y > FIRST_YEAR && r.recap?.viewer == null && r.recap?.creator == null) continue
            found = y
            break
        }
        latest = System.currentTimeMillis() to found
        if (found != null) Logger.debug("RECAP", "Dernière année", found.toString())
        else Logger.debug("RECAP", "Aucune année disponible pour ce compte")
        return found
    }

    private suspend fun yearResult(year: Int, id: String, token: String): YearResult {
        cache[year]?.let { (at, v) -> if (System.currentTimeMillis() - at < YEAR_TTL) return v }
        val r = fetchYear(year, id, token)
        cache[year] = System.currentTimeMillis() to r
        return r
    }

    private suspend fun fetchYear(year: Int, id: String, token: String): YearResult {
        val tree = spec(year, id)
        repeat(MAX_FIXES + 1) {
            val body = JSONObject().put("operationName", "TURecap").put("query", "query TURecap { ${render(tree)} }").toString()
            val r = WebGql.post(body, token)
            if (r.code == 401) throw RecapException(true, "HTTP 401")
            val json = r.json ?: throw RecapException(false, if (r.code == 0) "réseau" else "HTTP ${r.code}")
            json.obj("data")?.obj("annualRecap")?.let { return YearResult.Found(parse(it)) }
            val err = json.arr("errors")?.objects()?.firstOrNull()
            val msg = err?.str("message").orEmpty()
            val field = FIELD_RE.find(msg)?.groupValues?.get(1)
            if (field != null) {
                val path = err?.arr("path")?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? String } }.orEmpty()
                if (drop(tree, path, field)) {
                    Logger.debug("RECAP", "Champ retiré de la requête", "$year : $field")
                    return@repeat
                }
            }
            if (msg.contains("does not exist in \"AnnualRecapYear\"") || UNKNOWN_TYPE_RE.containsMatchIn(msg)) {
                Logger.debug("RECAP", "Année absente chez Twitch", year.toString())
                return YearResult.Missing
            }
            if (msg.isEmpty()) {
                Logger.debug("RECAP", "Rien pour ce compte cette année", year.toString())
                return YearResult.Found(null)
            }
            if (msg.contains("unauthenticated", ignoreCase = true)) throw RecapException(true, msg)
            Logger.warn("RECAP", "Rétrospective refusée par Twitch", "$year : ${msg.take(160)}")
            throw RecapException(false, msg)
        }
        throw RecapException(false, "fixes")
    }

    // ── Requête (arbre de champs, réparable) ─────────────────────────────────

    /** Champ (`n`), ou fragment (`...Type`), ses arguments et ses sous-champs. */
    private class Node(val n: String, val a: String, val c: MutableList<Node>?)

    private fun f(n: String, c: List<Node>? = null, a: String = "") = Node(n, a, c?.toMutableList())

    private fun spec(year: Int, id: String): MutableList<Node> {
        // Une liste neuve à chaque usage : un champ retiré d'un côté reste de l'autre.
        fun cat() = f("category", listOf(f("id"), f("name"), f("displayName"), f("avatarURL", null, "(width: 144, height: 192)")))
        return mutableListOf(f("annualRecap", listOf(
            f("error"),
            f("viewerRecap", listOf(f("...ViewerRecap$year", listOf(
                f("totalHoursWatched"), f("distinctDaysWatched"), f("totalChatsSent"), f("totalSubsGifted"),
                f("totalHypeTrainsContributed"), f("totalClipsCreated"),
                f("topCategoriesWatched", listOf(cat())),
                f("topEmotes", listOf(f("emote", listOf(f("id"), f("text"))), f("timesUsed"))),
                f("topViewedChannels", listOf(
                    f("channel", listOf(f("id"), f("displayName"),
                                        f("owner", listOf(f("id"), f("login"), f("profileImageURL", null, "(width: 70)"))))),
                    f("totalHoursWatched"), f("totalChatsSent"), f("totalChannelPointsEarned"),
                )),
            )))),
            f("creatorRecap", listOf(f("...CreatorRecap$year", listOf(
                f("totalHoursStreamed"), f("totalStreams"), f("peakViewerCount"), f("totalHoursWatchedByViewers"),
                f("totalNewFollowers"), f("totalNewSubs"), f("totalChatMessages"), f("totalClips"), f("totalHypeTrains"),
                f("isNewAffiliate"), f("isNewPartner"),
                f("topCategoriesStreamed", listOf(cat())),
            )))),
        ), "(channelID: \"$id\", options: {year: YEAR_$year})"))
    }

    private fun label(x: Node) = if (x.n.startsWith("...")) x.n.substring(3) else x.n

    private fun render(nodes: List<Node>): String = nodes.joinToString(" ") { x ->
        val head = if (x.n.startsWith("...")) "... on ${x.n.substring(3)}" else x.n + x.a
        val c = x.c
        if (c != null) "$head { ${render(c)} }" else head
    }

    /** Retire le champ refusé à l'endroit que Twitch indique (`path` : « query »,
     *  puis les champs et les types des fragments jusqu'au parent du champ) ;
     *  partout s'il n'y est pas. Les objets vidés partent aussi. */
    private fun drop(nodes: MutableList<Node>, path: List<String>, name: String): Boolean {
        val steps = path.filterIndexed { i, s -> !(i == 0 && s == "query") }
        var done = dropAt(nodes, steps, name)
        if (!done) done = dropAll(nodes, name) > 0
        prune(nodes)
        return done
    }

    private fun dropAt(nodes: MutableList<Node>, steps: List<String>, name: String): Boolean {
        if (steps.isEmpty()) {
            val i = nodes.indexOfFirst { it.n == name }
            if (i < 0) return false
            nodes.removeAt(i)
            return true
        }
        val next = nodes.firstOrNull { label(it) == steps[0] }?.c ?: return false
        return dropAt(next, steps.drop(1), name)
    }

    private fun dropAll(nodes: MutableList<Node>, name: String): Int {
        var n = 0
        for (i in nodes.indices.reversed()) {
            val x = nodes[i]
            val c = x.c
            if (x.n == name) {
                nodes.removeAt(i)
                n++
            } else if (c != null) {
                n += dropAll(c, name)
            }
        }
        return n
    }

    private fun prune(nodes: MutableList<Node>) {
        for (i in nodes.indices.reversed()) {
            val c = nodes[i].c ?: continue
            prune(c)
            if (c.isEmpty()) nodes.removeAt(i)
        }
    }

    // ── Réponse relue (nombres positifs, images du CDN de Twitch, 10 au plus) ──

    private fun num(o: JSONObject?, name: String): Double? {
        val v = o?.opt(name) as? Number ?: return null
        val d = v.toDouble()
        if (!d.isFinite() || d < 0) return null
        return Math.round(d * 10) / 10.0
    }

    private fun image(v: String?): String? = v?.takeIf { it.length <= 1000 && it.startsWith("https://static-cdn.jtvnw.net/") }

    private fun text(o: JSONObject?, name: String, max: Int): String? = o?.str(name)?.takeIf { it.isNotEmpty() }?.take(max)

    private fun list(a: JSONArray?): List<JSONObject> = a?.objects().orEmpty().take(10)

    private fun categories(a: JSONArray?): List<RecapCategory> = list(a).mapNotNull { item ->
        val c = item.obj("category") ?: return@mapNotNull null
        val name = text(c, "displayName", 100) ?: return@mapNotNull null
        RecapCategory(text(c, "id", 128), name, image(c.str("avatarURL")))
    }

    private fun parse(d: JSONObject): AnnualRecapData {
        val viewer = d.obj("viewerRecap")?.let { v ->
            ViewerRecap(
                hoursWatched = num(v, "totalHoursWatched"), daysWatched = num(v, "distinctDaysWatched"),
                chats = num(v, "totalChatsSent"), subsGifted = num(v, "totalSubsGifted"),
                hypeTrains = num(v, "totalHypeTrainsContributed"), clips = num(v, "totalClipsCreated"),
                channels = list(v.arr("topViewedChannels")).mapNotNull { item ->
                    val ch = item.obj("channel")
                    val owner = ch?.obj("owner")
                    val login = owner?.str("login")?.takeIf { LOGIN_RE.matches(it) } ?: return@mapNotNull null
                    RecapChannel(login, text(ch, "displayName", 64) ?: login, image(owner?.str("profileImageURL")),
                                 num(item, "totalHoursWatched"), num(item, "totalChatsSent"), num(item, "totalChannelPointsEarned"))
                },
                categories = categories(v.arr("topCategoriesWatched")),
                emotes = list(v.arr("topEmotes")).mapNotNull { item ->
                    val e = item.obj("emote")
                    val id = e?.str("id")?.takeIf { EMOTE_RE.matches(it) } ?: return@mapNotNull null
                    RecapEmote(id, text(e, "text", 64) ?: "", num(item, "timesUsed"))
                },
            )
        }
        val creator = d.obj("creatorRecap")?.let { c ->
            CreatorRecap(
                hoursStreamed = num(c, "totalHoursStreamed"), streams = num(c, "totalStreams"),
                peakViewers = num(c, "peakViewerCount"), hoursWatchedByViewers = num(c, "totalHoursWatchedByViewers"),
                newFollowers = num(c, "totalNewFollowers"), newSubs = num(c, "totalNewSubs"),
                chatMessages = num(c, "totalChatMessages"), clips = num(c, "totalClips"), hypeTrains = num(c, "totalHypeTrains"),
                newAffiliate = c.opt("isNewAffiliate") == true, newPartner = c.opt("isNewPartner") == true,
                categories = categories(c.arr("topCategoriesStreamed")),
            )
        }
        return AnnualRecapData(viewer, creator, text(d, "error", 64))
    }
}
