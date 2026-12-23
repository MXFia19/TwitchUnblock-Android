package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * Lancement d'un direct : infos de la chaîne (GQL), puis les sources dans
 * l'ordre des réglages — nos relais (Moldavie…), Twitch officiel, Ma source,
 * Mon proxy — et le Worker en dernier recours. Compte sans
 * pub sur la chaîne (abonné, Turbo ; session web) : son flux d'abord. Comme
 * getLive (iOS).
 */
object LiveApi {
    /** Jeton de lecture anonyme (valeur, signature) d'un direct ou d'une VOD.
     *  Celui du direct est demandé comme Streamlink (lecteur « embed »,
     *  platform « site », sans Device-ID ; comme l'iPhone, PR #12
     *  d'ihavenoface) : avec « site » ou un Device-ID, Twitch coud des
     *  pré-rolls et des blocs de pubs. Essayé en « popout » du 08 au 11/12 :
     *  c'est le lecteur de twitch.tv à l'identique (nuit du 10 au 11/12,
     *  1 009 séances de 10 min par type : embed 2,56 % du temps en pub,
     *  popout et 6 autres types 2,63 à 2,66 %). Le jeton des VODs ne change
     *  pas.
     *  `via` : demandé par Mon proxy (MyProxy.kt). */
    suspend fun accessToken(id: String, live: Boolean, via: OkHttpClient? = null): Pair<String, String>? {
        val field = if (live) "streamPlaybackAccessToken(channelName" else "videoPlaybackAccessToken(id"
        val params = if (live) "platform: \"site\", playerBackend: \"mediaplayer\", playerType: \"embed\""
            else "platform: \"web\", playerBackend: \"mediaplayer\", playerType: \"site\""
        val q = "query { $field: \"${Gql.str(id)}\", params: {$params}) { value signature } }"
        val json = Gql.raw(q, deviceId = !live, via = via)
        val data = json?.obj("data")
        val tok = data?.obj(if (live) "streamPlaybackAccessToken" else "videoPlaybackAccessToken")
        val value = tok?.str("value")
        val sig = tok?.str("signature")
        if (value == null || sig == null) {
            Logger.warn("TOKEN", "Jeton vide", when {
                json == null -> "$id · pas de réponse lisible"
                json.has("errors") -> "$id · ${Gql.errorSummary(json)}"
                else -> id
            })
            return null
        }
        return Pair(value, sig)
    }

    /** Flux d'aperçu de Twitch pour les pauses pub (AdBackup) : lecteur
     *  « autoplay », platform « android », sans Device-ID — 360p au plus, et
     *  presque jamais de pub (mesuré les 08 et 09/12 : sans pub pendant 301
     *  des 304 pubs d'un jeton « embed » ouvert en même temps la nuit, 125 sur
     *  125 l'après-midi). Comme l'iPhone (autoplayLive) et le site. Vide sans
     *  jeton, sans réponse en 5 s ou sans qualité vidéo. */
    suspend fun autoplay(login: String, lowLatency: Boolean): Master {
        if (login.isEmpty() || !login.all { it.isLetterOrDigit() || it == '_' }) return Master()
        val q = "query { streamPlaybackAccessToken(channelName: \"${Gql.str(login)}\", " +
            "params: {platform: \"android\", playerBackend: \"mediaplayer\", playerType: \"autoplay\"}) { value signature } }"
        val json = Gql.raw(q, deviceId = false)
        val tok = json?.obj("data")?.obj("streamPlaybackAccessToken")
        val value = tok?.str("value")
        val sig = tok?.str("signature")
        if (value == null || sig == null) {
            Logger.trace("PUB", "Flux autoplay : pas de jeton", json?.takeIf { it.has("errors") }?.let { Gql.errorSummary(it) })
            return Master()
        }
        val url = "https://usher.ttvnw.net/api/channel/hls/$login.m3u8" +
            "?allow_source=true&allow_audio_only=true&allow_spectre=true" +
            "&fast_bread=$lowLatency&low_latency=$lowLatency&player_backend=mediaplayer" +
            "&playlist_include_framerate=true&segment_preference=4" +
            "&sig=${Http.encode(sig)}&token=${Http.encode(value)}"
        val r = Http.get(url, timeout = 5)
        if (r == null || r.code != 200) return Master()
        val m = parseMaster(r.body, url)
        if (m.variants.values.none { it.height > 0 }) {
            Logger.trace("PUB", "Flux autoplay sans qualité vidéo", "${m.links.size} qualités")
            return Master()
        }
        Logger.info("PUB", "Flux autoplay de Twitch", "${m.links.size} qualités")
        return m
    }

    /** Autre source d'un direct pour une pause pub (AdBackup), dans toutes
     *  ses qualités : le premier relais de l'ordre si la source en cours est Twitch
     *  officiel, sinon Twitch officiel (jeton « embed » demandé par
     *  l'appareil). Une nouvelle séance : Twitch coud ses pubs par séance, et
     *  une pause sur une source manque souvent à l'autre (fb_mxj2xmid). Comme
     *  l'iPhone (alternateLive) et le site. Null sans réponse ou sans qualité. */
    suspend fun alternate(login: String, current: String?, lowLatency: Boolean): Pair<Master, String>? {
        if (login.isEmpty() || !login.all { it.isLetterOrDigit() || it == '_' }) return null
        if (current == "twitch") {
            val id = LiveSources.order().firstOrNull { o -> LiveSourceList.relay(o)?.let { !relayDown(it) } == true }
            if (id == null) {
                Logger.trace("PUB", "Autre source : aucun relais disponible")
                return null
            }
            val relay = LiveSourceList.relay(id) ?: return null
            val m = viaRelay(id, relay, login)
            return if (m.isEmpty) null else Pair(m, id)
        }
        val token = accessToken(login, live = true) ?: return null
        val m = usher(login, token, lowLatency)
        return if (m.isEmpty) null else Pair(m, "twitch")
    }

    /** `account` faux : sans le flux du compte (aperçus de Découvrir, comme
     *  l'iPhone) : ni attente de son jeton, ni direct regardé à son nom. */
    suspend fun getLive(channel: String, account: Boolean = true, onSource: (String) -> Unit = {}): LiveResult = coroutineScope {
        val login = channel.trim().lowercase()
        // Mis tel quel dans les adresses des sources et du Worker : rien
        // d'autre qu'un pseudo Twitch (ni « ? », ni « & », ni « / »).
        if (!Links.isValidLogin(login)) return@coroutineScope LiveResult(LiveInfo(login, error = "not_found"))
        Logger.info("LIVE", "Lancement du direct", login)
        val q = "query { user(login: \"${Gql.str(login)}\") { id displayName profileImageURL(width: 70) " +
            "stream { title game { name } previewImageURL(width: 320, height: 180) viewersCount createdAt archiveVideo { id } } } }"
        val gqlTask = async { Gql.raw(q) }
        val tokenTask = async { accessToken(login, live = true) }
        // En même temps que le reste : 6 s au plus (jeton d'intégrité compris).
        val accountTask = async {
            if (account && Features.subAdFree.value && !LiveSources.skipsAccount(login)) com.mxfia19.twitchunblock.web.AccountPlayback.forLaunch(login)
            else com.mxfia19.twitchunblock.web.AccountPlayback.Result.Unavailable
        }
        val gql = gqlTask.await()
        val token = tokenTask.await()

        // « user » nul sans erreur : la chaîne n'existe pas. Sans réponse
        // lisible, on ne sait rien : les sources sont essayées quand même.
        val data = gql?.obj("data")
        val hasErrors = (gql?.arr("errors")?.length() ?: 0) > 0
        val user = data?.obj("user")
        if (user == null && data != null && data.isJsonNull("user") && !hasErrors) {
            Logger.error("LIVE", "Chaîne introuvable", login)
            accountTask.cancel()
            return@coroutineScope LiveResult(LiveInfo(login, error = "not_found"))
        }
        val avatar = user?.str("profileImageURL")
        val userId = user?.str("id")
        val stream = user?.obj("stream")
        if (user != null && stream == null) {
            Logger.warn("LIVE", "Chaîne hors ligne", login)
            accountTask.cancel()
            return@coroutineScope LiveResult(LiveInfo(login, avatar = avatar, userId = userId, error = "offline"))
        }

        val lowLatency = AppState.lowLatency
        // Blocage par pays (droits de diffusion) : dit par les jetons, usher ou
        // le Worker ; les proxys, ailleurs, peuvent quand même y avoir accès.
        val geo = GeoBlockFlag()
        token?.first?.let { StreamApi.tokenGeoBlock(it) }?.let { geo.note(it) }
        var found = Master()
        var used: String? = null
        var workerInfo: JSONObject? = null
        var subscriber: Boolean? = null
        when (val account = accountTask.await()) {
            is com.mxfia19.twitchunblock.web.AccountPlayback.Result.Ok -> {
                val pat = account.token
                subscriber = pat.subscriber
                StreamApi.tokenGeoBlock(pat.value)?.let { geo.note(it) }
                if (pat.adFree && !pat.forbidden) {
                    // Jeton lié au compte : le seul que Twitch serve au-dessus de 1080p.
                    found = usher(login, Pair(pat.value, pat.signature), lowLatency, HigherQualities.requested(), geo)
                    if (!found.isEmpty) {
                        used = "account"
                        Logger.success("LIVE", "Direct par le compte (sans pub)", "${found.links.size} qualités")
                    } else {
                        Logger.warn("LIVE", "Flux du compte indisponible", "sources habituelles…")
                    }
                } else {
                    Logger.info("LIVE", "Compte pas sans pub sur cette chaîne", "sources habituelles")
                }
            }
            else -> {}
        }
        val steps = LiveSources.steps()
        Logger.info("LIVE", "Ordre des sources", steps.joinToString(" → ").uppercase())
        for (src in steps) {
            if (!found.isEmpty) break
            onSource(src)
            // Ma source n (« custom », « custom2 »…), Mon proxy n (« proxy »…).
            val customSlot = StreamPrefs.customSlot(src)
            val proxySlot = MyProxy.slotOf(src)
            // Un relais de la liste du Worker (LiveSourceList : « bg »…).
            val relay = LiveSourceList.relay(src)
            when {
                relay != null -> found = viaRelay(src, relay, login)
                src == "twitch" -> if (token != null) found = usher(login, token, lowLatency, geo = geo)
                customSlot != null -> StreamPrefs.customSourceHost(customSlot)?.let { found = luminous(listOf(it), login, lowLatency) }
                proxySlot != null -> MyProxy.of(proxySlot).let { p -> p.client()?.let { found = viaMyProxy(login, lowLatency, it, p) } }
                else -> {
                    val w = worker(login, geo)
                    found = w.first
                    workerInfo = w.second
                }
            }
            if (!found.isEmpty) used = src
        }

        var title = stream?.str("title") ?: ""
        var game = stream?.obj("game")?.str("name") ?: ""
        var thumbnail = stream?.str("previewImageURL") ?: ""
        var shownAvatar = avatar
        // Twitch n'a rien dit : titre, jeu, miniature et avatar du Worker.
        val info = workerInfo
        if (user == null && info != null) {
            info.str("title")?.takeIf { it.isNotEmpty() }?.let { title = it }
            info.str("game")?.takeIf { it.isNotEmpty() }?.let { game = it }
            info.str("thumbnail")?.takeIf { it.isNotEmpty() }?.let { thumbnail = it }
            info.str("avatar")?.takeIf { it.isNotEmpty() }?.let { shownAvatar = it }
        }
        // Aucune source : le réseau si Twitch non plus n'a pas répondu, le pays
        // si Twitch l'a dit (« geo_blocked » dans son app), sinon les sources.
        // Twitch qui répond par un refus (erreurs GQL, sans « user ») n'est
        // pas une panne du réseau : son refus va au journal.
        if (found.isEmpty && user == null && gql != null) {
            Logger.warn("LIVE", "Twitch a refusé la lecture de la chaîne", Gql.errorSummary(gql))
        }
        val error = when {
            !found.isEmpty -> null
            user == null && gql == null -> "network"
            geo.reason != null -> "geo_blocked"
            else -> "no_source"
        }
        if (error != null) Logger.error("LIVE", when (error) {
            "network" -> "Ni Twitch ni aucune source n'ont répondu"
            "geo_blocked" -> "Direct bloqué dans ce pays par Twitch"
            else -> "Aucune source n'a répondu"
        }, login)
        LiveResult(
            info = LiveInfo(login, title, game, thumbnail, shownAvatar, userId,
                            stream?.int("viewersCount") ?: 0, stream?.str("createdAt"), error = error,
                            displayName = user?.str("displayName")),
            master = found,
            source = used,
            dvrVideoId = stream?.obj("archiveVideo")?.str("id"),
            subscriber = subscriber,
        )
    }

    private suspend fun luminous(hosts: List<String>, login: String, lowLatency: Boolean): Master {
        for (host in hosts) {
            Logger.info("LIVE", "Tentative proxy…", host)
            val url = "https://$host/live/$login?allow_source=true&allow_audio_only=true&fast_bread=$lowLatency"
            val r = Http.get(url, Config.TWITCH_HEADERS, timeout = 8)
            if (r != null && r.code == 200) {
                val m = parseMaster(r.body, url)
                if (!m.isEmpty) {
                    Logger.success("LIVE", "Proxy OK ($host)", "${m.links.size} qualités")
                    return m
                }
                Logger.warn("LIVE", "Proxy $host : playlist vide", "serveur suivant…")
            } else {
                Logger.warn("LIVE", "Proxy $host : échec (${r?.code ?: "réseau"})", "serveur suivant…")
            }
        }
        return Master()
    }

    /** Relais sans réponse : son nom est-il refusé par le réseau ? Son DNS
     *  répond toujours son adresse ; un filtre DNS (NextDNS, AdGuard,
     *  Pi-hole… : listes « DNS dynamique ») répond « introuvable » ou
     *  0.0.0.0. Vérifié seulement si Twitch, lui, se résout (sinon c'est
     *  l'appareil qui est hors ligne). Dit une fois par lancement, comme
     *  l'iPhone, avec l'adresse à autoriser. */
    @Volatile private var relayBlockTold = false
    private suspend fun noteRelayBlocked(id: String, relay: String) {
        if (relayBlockTold) return
        val host = android.net.Uri.parse(relay).host ?: return
        val blocked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            fun resolves(h: String) = try {
                java.net.InetAddress.getAllByName(h).any { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            } catch (e: Exception) { false }
            resolves("usher.ttvnw.net") && !resolves(host)
        }
        if (!blocked || relayBlockTold) return
        relayBlockTold = true
        Logger.warn("LIVE", "Relais refusé par le réseau (filtre DNS ?)", host)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            com.mxfia19.twitchunblock.notify.InAppNotices.show(com.mxfia19.twitchunblock.notify.InAppNotice(
                com.mxfia19.twitchunblock.notify.InAppNotice.Kind.INFO, LiveSourceList.name(id) ?: AppState.t("bg_blocked_title"),
                AppState.t("bg_blocked_body").replace("bg.twitchunblock.tech", host)))
        }
    }

    /** Relais sans réponse (délai dépassé, connexion impossible) : écarté
     *  30 min, comme sur le site et l'iPhone, au lieu de l'attendre 8 s à
     *  chaque direct (le VPS de Sofia a disparu le 15/12/2026). Un direct
     *  trouvé le remet en jeu ; « pas de direct » (404) ne compte pas. Par
     *  adresse : un relais remplacé à distance repart de zéro. */
    private val relayDownUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private fun relayDown(relay: String) = System.currentTimeMillis() < (relayDownUntil[relay] ?: 0L)
    private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /** Un de nos relais (source « bg », Moldavie, et ceux que le Worker ajoute
     *  à la liste, LiveSourceList) : il prend le jeton, la liste maîtresse et
     *  les playlists de la vidéo depuis son pays (ses liens passent par lui),
     *  les segments restant en direct. Même réponse que /api/get-live du
     *  Worker ; 404 quand Twitch ne répond pas de là-bas : la source suivante
     *  prend la suite. */
    private suspend fun viaRelay(id: String, relay: String, login: String): Master {
        if (relayDown(relay)) {
            Logger.info("LIVE", "Relais écarté (sans réponse il y a peu)", relay)
            return Master()
        }
        Logger.info("LIVE", "Tentative relais…", relay)
        val r = Http.get("$relay/api/get-live?name=$login", timeout = 8)
        if (r == null) {
            relayDownUntil[relay] = System.currentTimeMillis() + 30 * 60_000L
            Logger.info("LIVE", "Relais écarté 30 min", relay)
            // Liste des sources relue : il a pu être remplacé.
            background.launch { LiveSourceList.refresh(force = true) }
            noteRelayBlocked(id, relay)
        }
        if (r == null || r.code != 200) {
            Logger.warn("LIVE", "Relais sans direct (${r?.code ?: "réseau"})", "source suivante…")
            return Master()
        }
        val json = runCatching { JSONObject(r.body) }.getOrNull()
        // Jeton de séance du proxy : ses liens le portent déjà, il est gardé
        // pour les adresses que l'app fabrique (ProxyToken).
        ProxyToken.note(json, relay, r.url)
        val links = linksOf(json?.obj("links"))
        if (links.isEmpty()) {
            Logger.warn("LIVE", "Relais sans qualité", if (json == null) "réponse illisible" else (json.str("error") ?: "source suivante…"))
            return Master()
        }
        val variants = workerVariants(json?.obj("variants"))
        relayDownUntil.remove(relay)
        Logger.success("LIVE", "Relais OK", "${links.size} qualités")
        return Master(links, variants, synthesizeMaster(links, variants))
    }

    /** Source « Mon proxy » (série 7) : jeton et liste maîtresse demandés
     *  par le proxy de l'utilisateur, puis ses playlists aussi (MyProxy.route,
     *  lues par le lecteur) ; les segments restent en direct. Le pays d'un
     *  refus est celui du proxy, pas le nôtre : il n'est pas noté. */
    private suspend fun viaMyProxy(login: String, lowLatency: Boolean, client: OkHttpClient, proxy: MyProxy.Slot): Master {
        Logger.info("LIVE", "Tentative Mon proxy…", if (proxy.slot > 1) "#${proxy.slot}" else null)
        val token = accessToken(login, live = true, via = client)
        if (token == null) {
            Logger.warn("LIVE", "Mon proxy : pas de jeton (proxy injoignable ou refusé)", "source suivante…")
            return Master()
        }
        val m = usher(login, token, lowLatency, via = client)
        if (m.isEmpty) {
            Logger.warn("LIVE", "Mon proxy : liste maîtresse refusée", "source suivante…")
            return m
        }
        proxy.route(m.links.values)
        Logger.success("LIVE", "Mon proxy OK", "${m.links.size} qualités")
        return m
    }

    /** Flux officiel de Twitch (avec ses pubs). `codecs` : `supported_codecs`,
     *  jeton du compte seulement (qualités supérieures). `geo` : noté si usher
     *  refuse le direct pour cause de pays. `via` : par Mon proxy. */
    private suspend fun usher(login: String, token: Pair<String, String>, lowLatency: Boolean,
                              codecs: String? = null, geo: GeoBlockFlag? = null, via: OkHttpClient? = null): Master {
        if (login.isEmpty() || !login.all { it.isLetterOrDigit() || it == '_' }) return Master()
        if (via == null) Logger.info("LIVE", "Tentative Twitch officiel…")
        val url = "https://usher.ttvnw.net/api/channel/hls/$login.m3u8" +
            "?allow_source=true&allow_audio_only=true&allow_spectre=true" +
            "&fast_bread=$lowLatency&low_latency=$lowLatency&player_backend=mediaplayer" +
            "&playlist_include_framerate=true&segment_preference=4" +
            "&sig=${Http.encode(token.second)}&token=${Http.encode(token.first)}" +
            (codecs?.let { "&supported_codecs=${Http.encode(it)}" } ?: "")
        if (codecs != null) Logger.info("LIVE", "Qualités supérieures demandées à Twitch", codecs)
        val r = Http.get(url, timeout = 8, via = via)
        if (r != null && r.code != 200 && geo != null && StreamApi.usherGeoBlocked(r.body)) geo.note("usher ${r.code}")
        if (r == null || r.code != 200) return Master()
        val m = parseMaster(r.body, url)
        if (!m.isEmpty && via == null) Logger.success("LIVE", "Twitch officiel : ${m.links.size} qualités")
        if (m.isEmpty && via == null) Logger.warn("LIVE", "Twitch officiel : liste maîtresse vide ou illisible", "${r.body.length} caractères")
        return m
    }

    /** Worker : sa propre chaîne de sources, en dernier recours. */
    private suspend fun worker(login: String, geo: GeoBlockFlag? = null): Pair<Master, JSONObject?> {
        Logger.info("LIVE", "Tentative Worker…")
        // Twitch d'abord chez le Worker : ses proxys, retirés de l'app parce
        // qu'ils laissaient passer les pubs, ne viennent qu'après.
        val json = Workers.json("/api/get-live?name=$login&source=twitch") { body ->
            if (StreamApi.workerGeoBlocked(body)) geo?.note("worker")
        } ?: return Pair(Master(), null)
        val links = linksOf(json.obj("links"))
        if (links.isEmpty()) {
            Logger.warn("LIVE", "Worker sans qualité", json.str("error"))
            return Pair(Master(), json)
        }
        val variants = workerVariants(json.obj("variants"))
        Logger.success("LIVE", "Worker : ${links.size} qualités")
        return Pair(Master(links, variants, synthesizeMaster(links, variants)), json)
    }

    /** Spectateurs et début du direct, sans relancer les sources. */
    suspend fun streamStats(login: String): Pair<Int, String?>? {
        val d = Gql.request("query(\$l: String!) { user(login: \$l) { stream { viewersCount createdAt } } }",
                            Gql.vars("l" to login.lowercase())) ?: return null
        val s = d.obj("user")?.obj("stream") ?: return Pair(0, null)
        return Pair(s.int("viewersCount") ?: 0, s.str("createdAt"))
    }
}
