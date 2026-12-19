package com.mxfia19.twitchunblock.player

import android.net.Uri
import com.mxfia19.twitchunblock.core.Logger

/**
 * Pubs cousues dans les VODs : dans certains pays (Japon, fb_mxsa8iie du
 * 18/12), Twitch en met dans la playlist d'une VOD comme dans un direct —
 * segments titrés « Amazon… », ou couverts par une DATERANGE de classe
 * « twitch-stitched-ad » (ID « stitched-ad-… »). Depuis la France on n'en voit
 * aucune. Ces segments sont retirés pour de bon, avec leurs balises propres
 * (durée, plage d'octets, date…), leurs DATERANGE, et un EXT-X-MAP ou
 * EXT-X-KEY qui ne sert qu'à eux ; deux EXT-X-DISCONTINUITY qui se suivent
 * n'en font plus qu'une. Les minutes de la VOD (chat, chapitres, reprise,
 * passages coupés) restent donc justes. Même règle que l'app iPhone
 * (TwitchAdPlaylist.removingAds) et le site (vodads.js) : à garder pareilles.
 * Jamais sur un direct : ses pauses pub ont leur propre traitement (AdBreaks).
 */
object VodAds {
    private const val AD_CLASS = "twitch-stitched-ad"
    /** Une pause plus longue (s) n'est pas crue. */
    private const val MAX_AD_MS = 200_000L
    private val PER_SEGMENT = listOf("#EXTINF:", "#EXT-X-BYTERANGE:", "#EXT-X-PROGRAM-DATE-TIME:", "#EXT-X-GAP", "#EXT-X-BITRATE:")
    private val VOD_FILE = Regex("/(index-dvr|index-muted-[^/]*|highlight-[^/]*)\\.m3u8$")

    /** Dernière playlist annoncée au journal : une ligne par VOD, pas par relecture. */
    @Volatile private var logged: String? = null

    private class Segment(val line: Int, val duration: Double, var start: Long?, val title: String, var ad: Boolean = false)

    /** Playlist d'une VOD (fichier du CDN des VODs, ou playlist terminée) ;
     *  jamais celle d'un direct. */
    fun isVodPlaylist(uri: Uri, text: String): Boolean =
        VOD_FILE.containsMatchIn(uri.path ?: "") ||
            text.contains("#EXT-X-PLAYLIST-TYPE:VOD") || text.contains("#EXT-X-ENDLIST")

    private fun isAd(cls: String?, id: String?): Boolean = cls == AD_CLASS || (id?.startsWith("stitched-ad-") == true)

    /** Valeur d'un attribut (guillemets retirés) ; une virgule entre guillemets ne coupe pas. */
    fun attribute(line: String, name: String): String? {
        val colon = line.indexOf(':')
        if (colon < 0) return null
        val fields = ArrayList<String>()
        var quoted = false
        val cur = StringBuilder()
        for (ch in line.substring(colon + 1)) {
            if (ch == '"') quoted = !quoted
            if (ch == ',' && !quoted) { fields.add(cur.toString()); cur.setLength(0) } else cur.append(ch)
        }
        fields.add(cur.toString())
        if (quoted) return null
        val f = fields.firstOrNull { it.startsWith("$name=") } ?: return null
        var v = f.substring(name.length + 1)
        if (v.startsWith("\"") && v.length >= 2) v = v.substring(1, v.length - 1)
        return v
    }

    private fun number(v: String?): Double? = v?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

    /** Playlist sans ses segments de pub et leur nombre, ou null : aucune pub,
     *  ou rien que des pubs (jamais une playlist vide). */
    fun removeAds(text: String): Pair<String, Int>? {
        if (!text.contains("#EXTINF")) return null
        // Rien qui ressemble à une pub : pas de lecture complète (une VOD de 8 h,
        // ce sont des milliers de lignes).
        if (!text.contains(AD_CLASS) && !text.contains("stitched-ad-") && !text.contains("Amazon")) return null
        val lines = text.split('\n').map { it.trim() }

        // Les DATERANGE peuvent suivre leurs segments, ou répartir début et fin
        // sur deux balises du même ID : toutes lues d'abord.
        val attrs = LinkedHashMap<String, MutableMap<String, String>>()
        for (l in lines) {
            if (!l.startsWith("#EXT-X-DATERANGE:")) continue
            val id = attribute(l, "ID") ?: continue
            val a = attrs.getOrPut(id) { HashMap() }
            for (k in listOf("CLASS", "START-DATE", "END-DATE", "DURATION", "PLANNED-DURATION", "END-ON-NEXT")) {
                attribute(l, k)?.let { a[k] = it }
            }
        }
        val ranges = ArrayList<LongArray>()
        for ((id, a) in attrs) {
            if (!isAd(a["CLASS"], id)) continue
            val start = AdBreakWatcher.isoMs(a["START-DATE"]) ?: continue
            var following: Long? = null
            if (a["END-ON-NEXT"] == "YES") {
                if (a["CLASS"] == null || a["DURATION"] != null || a["END-DATE"] != null) continue
                following = attrs.values.filter { it["CLASS"] == a["CLASS"] }
                    .mapNotNull { AdBreakWatcher.isoMs(it["START-DATE"]) }.filter { it > start }.minOrNull()
            }
            val duration = number(a["DURATION"]) ?: number(a["PLANNED-DURATION"])
            val end = following ?: AdBreakWatcher.isoMs(a["END-DATE"])
                ?: (start + ((duration ?: (MAX_AD_MS / 1000.0)) * 1000).toLong())
            val capped = minOf(end, start + MAX_AD_MS)
            if (capped > start) ranges.add(longArrayOf(start, capped))
        }

        val segs = ArrayList<Segment>()
        var next: Long? = null
        var duration: Double? = null
        var title = ""
        var epoch = 0
        lines.forEachIndexed { i, l ->
            when {
                l == "#EXT-X-DISCONTINUITY" -> epoch = segs.size
                l.startsWith("#EXT-X-PROGRAM-DATE-TIME:") -> {
                    next = AdBreakWatcher.isoMs(l.removePrefix("#EXT-X-PROGRAM-DATE-TIME:"))
                    // Première date après des segments : remontée en arrière,
                    // jamais au-delà d'une rupture.
                    val first = next
                    if (first != null) {
                        var cursor: Long = first
                        for (k in segs.size - 1 downTo epoch) {
                            if (segs[k].start != null) break
                            cursor -= (segs[k].duration * 1000).toLong()
                            segs[k].start = cursor
                        }
                    }
                }
                l.startsWith("#EXTINF:") -> {
                    val body = l.substring(8)
                    val comma = body.indexOf(',')
                    duration = number(if (comma < 0) body else body.substring(0, comma))
                    title = if (comma < 0) "" else body.substring(comma + 1)
                }
                l.isNotEmpty() && !l.startsWith("#") && duration != null -> {
                    val d = duration!!
                    segs.add(Segment(i, d, next, title))
                    next = next?.plus((d * 1000).toLong())
                    duration = null
                    title = ""
                }
            }
        }
        for (s in segs) {
            val st = s.start
            val en = st?.plus((s.duration * 1000).toLong())
            s.ad = s.title.contains("Amazon") ||
                (st != null && en != null && ranges.any { st < it[1] && en > it[0] })
        }

        val ads = segs.filter { it.ad }.map { it.line }.toHashSet()
        if (ads.isEmpty() || ads.size >= segs.size) return null
        val drop = HashSet<Int>()
        var previous = -1
        for (s in segs) {
            if (s.line in ads) {
                drop.add(s.line)
                for (i in previous + 1 until s.line) if (PER_SEGMENT.any { lines[i].startsWith(it) }) drop.add(i)
            }
            previous = s.line
        }
        lines.forEachIndexed { i, l ->
            if (l.startsWith("#EXT-X-DATERANGE:") && isAd(attribute(l, "CLASS"), attribute(l, "ID"))) drop.add(i)
        }
        for (tag in listOf("#EXT-X-MAP:", "#EXT-X-KEY:")) {
            val at = lines.indices.filter { lines[it].startsWith(tag) }
            at.forEachIndexed { n, start ->
                val end = if (n + 1 < at.size) at[n + 1] else lines.size
                val scoped = segs.filter { it.line in (start + 1) until end }
                if (scoped.isNotEmpty() && scoped.all { it.line in ads }) drop.add(start)
            }
        }
        val out = ArrayList<String>(lines.size)
        lines.forEachIndexed { i, l ->
            if (i in drop) return@forEachIndexed
            if (l == "#EXT-X-DISCONTINUITY" && out.lastOrNull() == "#EXT-X-DISCONTINUITY") return@forEachIndexed
            out.add(l)
        }
        return Pair(out.joinToString("\n"), ads.size)
    }

    /** Playlist d'une VOD lue par le lecteur ou un téléchargement : sans ses pubs. */
    fun clean(uri: Uri, text: String): String {
        if (!isVodPlaylist(uri, text)) return text
        val (out, removed) = removeAds(text) ?: return text
        val key = uri.path ?: ""
        if (logged != key) {
            logged = key
            Logger.info("PUB", "VOD : segments de pub retirés", "$removed")
        }
        return out
    }
}
