package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.URI

/**
 * Lancement d'une VOD : jeton officiel (usher), sinon les playlists du CDN
 * retrouvées par la miniature de prévisualisation (VODs réservées aux
 * abonnés), sinon le Worker. Comme getM3U8 (iOS). Les passages coupés
 * (« -unmuted.ts », refusés par le CDN) sont réécrits par le lecteur.
 *
 * Original au-dessus de 1080p : Twitch le garde (Enhanced Broadcasting,
 * souvent en HEVC), mais le jeton sans compte s'arrête à 1080p
 * (`maximum_resolution` FULL_HD ; QUAD_HD : AUTHZ_NOT_LOGGED_IN). La liste
 * d'usher n'a alors pas de « Source », et une chaîne en 1440p sans 1080p n'y
 * a que du 720p (mesuré le 30/11 sur 65 chaînes). Le dossier « chunked »
 * reste lisible sur le CDN, sous le même nom de playlist que les autres
 * qualités (index-dvr ou index-muted-… : mêmes passages coupés). Comme
 * cdnOriginal (iOS, Worker).
 */
object VodApi {
    suspend fun getVod(id: String): Pair<Master, String?> {
        Logger.info("M3U8", "Lancement VOD", id)
        if (id.isNotEmpty() && id.all { it.isDigit() }) {
            val token = LiveApi.accessToken(id, live = false)
            if (token != null) {
                val url = "https://usher.ttvnw.net/vod/$id.m3u8?nauth=${Http.encode(token.first)}" +
                    "&nauthsig=${Http.encode(token.second)}&allow_source=true&allow_audio_only=true" +
                    "&allow_spectre=true&player_backend=mediaplayer"
                val r = Http.get(url, Config.TWITCH_HEADERS, timeout = 8)
                if (r != null && r.code == 200) {
                    val m = parseMaster(r.body, url)
                    if (!m.isEmpty) {
                        // Pas de « Source » : Twitch cache l'original au-dessus
                        // de 1080p à un jeton sans compte. « Auto » (`text`)
                        // reste la liste d'usher, sans lui.
                        val master = if (m.links.keys.none { Quality.isSource(it) }) {
                            cdnOriginal(m.links)?.let { (source, height) ->
                                Logger.info("M3U8", "Original repris sur le CDN", if (height > 0) "${height}p" else "TS")
                                m.copy(links = linkedMapOf("Source" to source) + m.links,
                                       variants = m.variants + ("Source" to Variant(height, 0.0, 0)))
                            } ?: m
                        } else m
                        Logger.success("M3U8", "[1/3] ${master.links.size} qualités (officiel)")
                        return Pair(master, null)
                    }
                }
                Logger.warn("M3U8", "[1/3] Échec du jeton officiel", "HTTP ${r?.code ?: "réseau"}")
            }
        }
        val sb = storyboard(id)
        if (sb.isNotEmpty()) {
            // L'original (dossier chunked) : sa hauteur, et écarté si
            // l'appareil ne décode pas son codec (HEVC ou AV1 en 1440p).
            var links: Map<String, String> = sb
            var variants: Map<String, Variant> = emptyMap()
            val info = sb["Source"]?.let { originalInfo(it) }
            if (info != null) {
                if (!canDecode(info.family) && sb.size > 1) {
                    links = sb - "Source"
                    Logger.info("M3U8", "Original de la VOD écarté : codec non décodé par l'appareil", info.family ?: "")
                } else if (info.height > 0) variants = mapOf("Source" to Variant(info.height, 0.0, 0))
            }
            Logger.success("M3U8", "[2/3] ${links.size} qualités (CDN)")
            return Pair(Master(links, variants, synthesizeMaster(links, variants)), null)
        }
        val json = Workers.json("/api/get-m3u8?id=$id&proxy=false")
        var links = linksOf(json?.obj("links"))
        if (links.isNotEmpty()) {
            // Original en HEVC ou AV1 (codec donné par le Worker) que
            // l'appareil ne décode pas : écarté, avec « Auto » s'il sert la
            // même playlist.
            val codecs = json?.obj("variants")?.obj("Source")?.str("codecs")
            val source = links["Source"]
            if (codecs != null && source != null && !canDecode(codecFamily(codecs)) && links.size > 1) {
                links = links.filterValues { it != source }
                Logger.info("M3U8", "Original de la VOD écarté : codec non décodé par l'appareil", codecs)
            }
            val variants = workerVariants(json?.obj("variants"))
            Logger.success("M3U8", "[3/3] ${links.size} qualités (Worker)")
            return Pair(Master(links, variants, synthesizeMaster(links, variants)), null)
        }
        Logger.error("M3U8", "Toutes les tentatives ont échoué", id)
        return Pair(Master(), "vod_unavailable")
    }

    /** Hauteur (0 : inconnue) et famille de codec (« h264 », « h265 »,
     *  « av1 », null : inconnue) d'un original. */
    private class Original(val height: Int, val family: String?)

    /** H.264 toujours ; HEVC et AV1 seulement décodés en matériel
     *  (HigherQualities.codecs). Famille inconnue : on tente. */
    private fun canDecode(family: String?) = family == null || family == "h264" || family in HigherQualities.codecs

    /** Famille d'un attribut CODECS (« hev1.1.6.L150.90 » → h265). */
    private fun codecFamily(codecs: String): String? {
        val c = codecs.lowercase()
        return when {
            c.startsWith("hvc1") || c.startsWith("hev1") -> "h265"
            c.startsWith("av01") -> "av1"
            c.startsWith("avc1") || c.startsWith("avc3") -> "h264"
            else -> null
        }
    }

    /** Original repris sur le CDN quand la liste d'usher n'a pas de
     *  « Source » : le dossier de ses variantes, avec « chunked ». null s'il
     *  ne répond pas ou que l'appareil ne décode pas son codec. */
    private suspend fun cdnOriginal(links: Map<String, String>): Pair<String, Int>? {
        val variant = links.values.sorted().firstOrNull { Regex("^https://[^/?#]+/[^?#]+\\.m3u8$").matches(it) } ?: return null
        val m = Regex("/[^/]+/([^/]+\\.m3u8)$").find(variant) ?: return null
        val url = variant.substring(0, m.range.first) + "/chunked/" + m.groupValues[1]
        val info = originalInfo(url) ?: return null
        if (!canDecode(info.family)) {
            Logger.info("M3U8", "Original de la VOD écarté : codec non décodé par l'appareil", info.family ?: "")
            return null
        }
        return Pair(url, info.height)
    }

    /** Hauteur et codec d'un original, lus dans son segment d'initialisation
     *  (fMP4). En TS (H.264), hauteur inconnue. null si la playlist ne répond
     *  pas. Seule la tête de la playlist est lue (EXT-X-MAP vient avant le
     *  premier morceau ; une VOD de 48 h pèse près d'un mégaoctet). */
    private suspend fun originalInfo(url: String): Original? {
        val head = Http.headBytes(url, Config.TWITCH_HEADERS) ?: return null
        val text = String(head, Charsets.UTF_8)
        if (!text.startsWith("#EXTM3U")) {
            Logger.trace("M3U8", "Original : pas une playlist", "${head.size} octets")
            return null
        }
        val map = Regex("#EXT-X-MAP:URI=\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: return Original(0, "h264")
        val initUrl = try { URI(url).resolve(map).toString() } catch (e: Exception) {
            Logger.trace("M3U8", "Original : adresse d'initialisation non résolue", e.javaClass.simpleName)
            return Original(0, null)
        }
        val init = Http.headBytes(initUrl, Config.TWITCH_HEADERS, max = 65_536)
        if (init == null) {
            Logger.trace("M3U8", "Original : segment d'initialisation illisible")
            return Original(0, null)
        }
        return mp4VideoEntry(init)
    }

    /** Piste vidéo d'un segment d'initialisation MP4 : l'entrée de chaque
     *  stsd est lue, car Twitch met l'audio en premier, et « avc1 » parmi les
     *  marques de ftyp même en HEVC. stsd : version et drapeaux (4), nombre
     *  d'entrées (4), puis l'entrée : taille (4), type (4) ; largeur et
     *  hauteur 24 octets après. */
    private fun mp4VideoEntry(b: ByteArray): Original {
        val families = mapOf("hvc1" to "h265", "hev1" to "h265", "av01" to "av1", "avc1" to "h264", "avc3" to "h264")
        fun tag(i: Int) = String(b, i, 4, Charsets.ISO_8859_1)
        var i = 4
        while (i + 48 <= b.size) {
            if (b[i] == 0x73.toByte() && tag(i) == "stsd") {
                val family = families[tag(i + 16)]
                if (family != null) {
                    val height = ((b[i + 46].toInt() and 0xFF) shl 8) or (b[i + 47].toInt() and 0xFF)
                    return Original(if (height in 1..4320) height else 0, family)
                }
            }
            i++
        }
        return Original(0, null)
    }

    /** Playlists retrouvées sur le CDN depuis l'adresse des miniatures de
     *  prévisualisation (`seekPreviewsURL`) : …/<dossier>/storyboards/… */
    private suspend fun storyboard(id: String): Map<String, String> = coroutineScope {
        val json = Gql.raw("query { video(id: \"${Gql.str(id)}\") { seekPreviewsURL } }")
        val seek = json?.obj("data")?.obj("video")?.str("seekPreviewsURL")
        if (seek == null) {
            Logger.warn("STORYBOARD", "seekPreviewsURL absent",
                if (json != null && json.has("errors")) "$id · ${Gql.errorSummary(json)}" else id)
            return@coroutineScope emptyMap()
        }
        val parts = seek.split("/")
        val index = parts.indexOf("storyboards")
        val host = try { URI(seek).host } catch (e: Exception) {
            Logger.trace("STORYBOARD", "Adresse des miniatures illisible", e.javaClass.simpleName)
            null
        }
        if (index <= 0 || host == null) {
            Logger.warn("STORYBOARD", "Adresse des miniatures inattendue", NetFail.safeUrl(seek))
            return@coroutineScope emptyMap()
        }
        val root = "https://$host/${parts[index - 1]}"
        val qualities = listOf("chunked", "1080p60", "1080p30", "720p60", "720p30", "480p30", "360p30", "160p30", "audio_only")
        // Archive : « index-dvr.m3u8 » ; temps fort (et ceux réservés aux
        // abonnés) : « highlight-<id>.m3u8 », comme le storyboardHack du
        // Worker. Seul le premier était essayé : Worker en panne, un temps
        // fort restait « indisponible ».
        val names = listOf("index-dvr.m3u8") + if (id.all { it.isDigit() }) listOf("highlight-$id.m3u8") else emptyList()
        val found = qualities.map { q ->
            async {
                names.firstNotNullOfOrNull { name ->
                    val url = "$root/$q/$name"
                    if (Http.head(url, Config.TWITCH_HEADERS, timeout = 8) == 200) Pair(if (q == "chunked") "Source" else q, url) else null
                }
            }
        }.awaitAll().filterNotNull()
        if (found.isEmpty()) Logger.warn("STORYBOARD", "Aucune playlist trouvée sur le CDN", id)
        LinkedHashMap<String, String>().apply { found.forEach { put(it.first, it.second) } }
    }

    /** Chapitres d'une VOD (changements de jeu) ; vide s'il n'y en a qu'un. */
    suspend fun chapters(id: String): List<VodChapter> {
        val q = "query(\$id: ID!) { video(id: \$id) { moments(first: 50, momentRequestType: VIDEO_CHAPTER_MARKERS) { " +
            "edges { node { positionMilliseconds durationMilliseconds description } } } } }"
        val edges = Gql.request(q, Gql.vars("id" to id))?.obj("video")?.obj("moments")?.arr("edges") ?: return emptyList()
        val list = edges.objects().mapNotNull { e ->
            val n = e.obj("node") ?: return@mapNotNull null
            VodChapter((n.dbl("positionMilliseconds") ?: 0.0) / 1000, (n.dbl("durationMilliseconds") ?: 0.0) / 1000,
                       n.str("description") ?: "")
        }.sortedBy { it.start }
        return if (list.size > 1) list else emptyList()
    }

    /** Diffusions passées d'une chaîne, même retirées de Twitch (source
     *  externe, par le Worker) ; null si la source ne répond pas. */
    suspend fun recoverList(channel: String): List<RecoverableStream>? {
        val json = Workers.json("/api/recover-list?channel=${Http.encode(channel.lowercase())}") ?: return null
        if (json.bool("unavailable") == true) {
            Logger.warn("M3U8", "Diffusions passées : source externe indisponible", channel)
            return null
        }
        return json.arr("streams")?.objects().orEmpty().mapNotNull { o ->
            val id = o.str("streamID") ?: return@mapNotNull null
            val epoch = o.long("epoch") ?: return@mapNotNull null
            RecoverableStream(id, o.str("login") ?: channel.lowercase(), epoch, o.str("title") ?: "", o.str("game") ?: "",
                              o.int("maxViews") ?: 0, o.int("duration") ?: 0)
        }
    }

    /** Playlist reconstruite d'une diffusion passée ; null si elle n'est plus sur le CDN. */
    suspend fun recoverResolve(s: RecoverableStream): Master? {
        val json = Workers.json("/api/recover-resolve?login=${Http.encode(s.login)}&streamID=${Http.encode(s.streamId)}" +
                                "&epoch=${s.epoch}&proxy=false") ?: return null
        val links = linksOf(json.obj("links"))
        if (links.isEmpty()) {
            Logger.warn("M3U8", "Diffusion passée plus sur le CDN", "${s.login} · ${s.streamId}")
            return null
        }
        return Master(links, emptyMap(), synthesizeMaster(links, emptyMap()))
    }

    /** Chaîne d'une VOD : login, nom affiché, avatar. */
    class Owner(val login: String, val name: String, val avatar: String?)

    /** Titre, chaîne, durée d'une VOD (lien collé, reprise). */
    suspend fun meta(id: String): Vod? = metaWithOwner(id)?.first

    /** Comme meta, avec sa chaîne : une VOD ouverte par lien ou par numéro
     *  n'en a pas d'autre (avatar, « Voir la chaîne », historique). */
    suspend fun metaWithOwner(id: String): Pair<Vod, Owner?>? {
        val d = Gql.request("query(\$id: ID!) { video(id: \$id) { id title lengthSeconds viewCount publishedAt " +
                            "owner { login displayName profileImageURL(width: 150) } previewThumbnailURL(height: 180, width: 320) } }",
                            Gql.vars("id" to id)) ?: return null
        val v = d.obj("video")
        if (v == null) {
            Logger.warn("M3U8", "VOD introuvable", id)
            return null
        }
        val vod = Vod(v.str("id") ?: id, v.str("title") ?: "", v.str("previewThumbnailURL") ?: "",
                      v.str("publishedAt") ?: "", v.int("lengthSeconds") ?: 0, v.int("viewCount") ?: 0)
        val owner = v.obj("owner")?.let { o ->
            o.str("login")?.takeIf { it.isNotEmpty() }?.let { Owner(it, o.str("displayName") ?: it, o.str("profileImageURL")) }
        }
        return Pair(vod, owner)
    }
}
