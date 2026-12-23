package com.mxfia19.twitchunblock.player

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.core.LiveApi
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.Master
import com.mxfia19.twitchunblock.core.NetworkStatus
import com.mxfia19.twitchunblock.core.Quality
import com.mxfia19.twitchunblock.core.Usage
import com.mxfia19.twitchunblock.core.VodApi
import com.mxfia19.twitchunblock.core.estimatedBandwidth
import com.mxfia19.twitchunblock.download.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Ce qu'on demande à lire. */
sealed class PlayRequest {
    data class Live(val login: String) : PlayRequest()
    /** `rewind` : enregistrement du direct en cours, lu près de sa fin (rembobiner). */
    data class Vod(val id: String, val title: String = "", val channel: String? = null, val startMs: Long = -1,
                   val rewind: Boolean = false) : PlayRequest()
    data class Clip(val slug: String) : PlayRequest()
    /** VOD téléchargée, lue hors ligne. */
    data class Download(val vodId: String) : PlayRequest()
    /** Diffusion passée retrouvée (VOD retirée ou non listée). */
    data class Recovered(val stream: com.mxfia19.twitchunblock.core.RecoverableStream) : PlayRequest()
}

/**
 * Une lecture (téléphone et TV) : résolution des sources, choix de la
 * qualité (Auto = liste maîtresse, ExoPlayer suit le débit), reprise après
 * une erreur, position des VODs gardée, minuterie. `main` : la lecture
 * principale du téléphone (notification, écran verrouillé, image dans
 * l'image) ; pas les tuiles du multi-live ni la TV. `parent` : fil principal.
 * `audioFocus` faux : tuile du multi-live (handleAudioFocus). `history` :
 * le direct entre dans l'historique (lecture principale et TV, pas les
 * tuiles du multi-live) ; les directs de la TV n'y entraient pas.
 */
class PlaybackSession(private val context: Context, parent: CoroutineScope, private val main: Boolean = true,
                      audioFocus: Boolean = true, private val history: Boolean = main) {
    sealed class State {
        /** `step` : source en cours d'essai (« as », « al », « eu », « twitch », « worker »). */
        data class Loading(val step: String? = null) : State()
        /** `key` : clé du texte de l'erreur. */
        data class Error(val key: String) : State()
        object Ready : State()
    }

    /** Coroutines de la lecture, toutes annulées par release() : la session
     *  peut finir avant `parent` (lecture principale portée par PhoneApp). */
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))

    val player: ExoPlayer = PlayerFactory.build(context, audioFocus)

    var state by mutableStateOf<State>(State.Loading())
        private set
    var request by mutableStateOf<PlayRequest?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var channelLogin by mutableStateOf<String?>(null)
        private set
    var channelName by mutableStateOf<String?>(null)
        private set
    var channelId by mutableStateOf<String?>(null)
        private set
    var avatar by mutableStateOf<String?>(null)
        private set
    var game by mutableStateOf("")
        private set
    var viewers by mutableStateOf(0)
        private set
    var startedAt by mutableStateOf<String?>(null)
        private set
    var source by mutableStateOf<String?>(null)
        private set
    var qualities by mutableStateOf<List<String>>(emptyList())
        private set
    var quality by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    /** Minuterie : heure de la pause (ms), null sans minuterie. */
    var sleepAt by mutableStateOf<Long?>(null)
        private set
    /** Miniature de la VOD (téléchargement). */
    var thumbnail by mutableStateOf("")
        private set
    var lengthSeconds by mutableStateOf(0)
        private set
    /** Enregistrement du direct en cours (rembobiner), null sans. */
    var dvrVideoId by mutableStateOf<String?>(null)
        private set
    /** Chapitres de la VOD lue. */
    var chapters by mutableStateOf<List<com.mxfia19.twitchunblock.core.VodChapter>>(emptyList())
        private set
    /** Abonné à la chaîne (jeton du compte), null : inconnu. */
    var subscriber by mutableStateOf<Boolean?>(null)
        private set
    /** Lectures ouvertes (open) : l'image verticale ne vaut que pour celle en cours. */
    var openCount by mutableStateOf(0)
        private set

    /** Pauses pub de la chaîne (StreamUi, bandeau de la TV) : créé au premier
     *  usage. Seule la lecture principale coupe le son (le multi-live gère le
     *  sien, la TV le laisse comme l'Apple TV). Elle seule compte aussi les
     *  pauses vues pour /stats, avec la source du direct (comme l'iPhone). */
    val adBreaks by lazy {
        AdBreakWatcher(player, scope, managesAudio = main,
                       onBreak = if (main) ({ roll: String -> Usage.countAdBreak(roll, source) }) else null)
    }
    /** Image verticale (Dual Format) du direct en cours. */
    val vertical by lazy { VerticalFeed(this, scope) }
    /** Pauses pub sur le flux autoplay de Twitch (lecture principale), créé
     *  au premier direct. */
    private var adBackup: AdBackup? = null

    /** Image verticale demandée pendant une pause pub passée sur le flux
     *  autoplay : la source d'avant (où revenir), et plus de retour prévu. */
    fun leaveAdBackup(): Pair<Master, String?>? = adBackup?.leave()

    /** Multi-live : toujours la qualité Auto, plafonnée à cette hauteur. */
    var forceAuto = false
    private var maxHeight: Int? = null
    /** Multi-live (série 7) : son seul demandé pour cette tuile, la variante
     *  audio_only sans l'image ; repris quand la lecture repart (Réessayer,
     *  retour du réseau). switchAudioOnly le change (pas « setAudioOnly » : même
     *  signature JVM que le setter de la propriété). */
    var audioOnly by mutableStateOf(false)
        private set

    private var master = Master()
    private var isClip = false
    private var job: Job? = null
    private var tickJob: Job? = null
    private var sleepJob: Job? = null
    /** Reprise après une erreur, saut « fin − 90 s » du rembobinage : liés à
     *  la source en cours, annulés par open(). */
    private var retryJob: Job? = null
    private var seekJob: Job? = null
    private var errors = 0
    /** Original pris par Auto (videoKey) : la liste adaptative d'usher reprend
     *  s'il cale deux fois en une minute (onBuffering). */
    private var autoOriginal = false
    /** Calages de l'élément en cours (dernière minute) ; premier « prêt » de
     *  la source en cours et dernier saut, pour ne compter que les vrais arrêts. */
    private val stalls = ArrayList<Long>()
    private var readyAt = 0L
    private var seekedAt = 0L
    /** Dernière baisse de qualité après des calages (90 s au moins entre
     *  deux), et la qualité d'avant : celle où revenir si la qualité baissée
     *  est refusée par le CDN. Comme l'iPhone (lowerQualityAfterStalls). */
    private var lastLowering = 0L
    private var qualityBeforeLowering: String? = null
    /** Qualités que le CDN a refusées pour la lecture en cours
     *  (otherQualityAfterRefusal), oubliées à la prochaine ouverture. */
    private val refusedQualities = HashSet<String>()
    /** Playlist d'un direct refusée en boucle (DeadPlaylistGuard) : vérification
     *  en cours, et dernière nouvelle ouverture pour ça (chaîne, instant) : une
     *  au plus toutes les 2 min par chaîne, pas de boucle d'ouvertures. */
    private val deadPlaylist = DeadPlaylistGuard { code -> onDeadPlaylist(code) }
    private var deadCheck: Job? = null
    private var deadReopen: Pair<String, Long>? = null

    init {
        player.addAnalyticsListener(deadPlaylist)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onError(error)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    errors = 0
                    if (readyAt == 0L) readyAt = android.os.SystemClock.elapsedRealtime()
                }
                if (playbackState == Player.STATE_BUFFERING) onBuffering()
                if (playbackState == Player.STATE_ENDED) {
                    Logger.info("PLAYER", if (isLive) "Fin du flux du direct" else "Fin de la vidéo", channelLogin ?: vodId ?: "?")
                }
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) seekedAt = android.os.SystemClock.elapsedRealtime()
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        })
        if (main) PlayerHolder.attach(context, this)
        // Temps regardé par chaîne (ordre « Les plus regardées » des suivies,
        // WatchTime) : chaque minute de lecture d'un direct ou d'une VOD, pas
        // d'un clip, comme le site. Lecture principale seulement.
        if (main) scope.launch {
            while (isActive) {
                delay(60_000)
                val login = channelLogin
                if (isPlaying && login != null && request !is PlayRequest.Clip) {
                    com.mxfia19.twitchunblock.core.WatchTime.add(login, 60.0)
                }
            }
        }
    }

    /** Session web changée (autre compte, déconnexion, refus) pendant un
     *  direct : la progression des drops repart avec la nouvelle session (ou
     *  s'arrête), et un direct lu par le compte, signé pour l'ancienne, est
     *  relu (nouvelle session ou sources habituelles). Comme l'iPhone. */
    init {
        if (main) scope.launch {
            val web = com.mxfia19.twitchunblock.web.WebSession
            var last: Pair<String?, Boolean>? = null
            androidx.compose.runtime.snapshotFlow { web.token to web.expired }.collect { now ->
                val before = last
                last = now
                val login = channelLogin
                if (before == null || !isLive || login == null || state !is State.Ready) return@collect
                if (now.first != before.first && source == "account") retryQuietly()
                else com.mxfia19.twitchunblock.drops.DropsHeartbeat.start(login, pollSegments = source != "account")
            }
        }
    }

    val isLive: Boolean get() = request is PlayRequest.Live

    /** Identifiant de la VOD lue (chat rejoué, téléchargement). */
    val vodId: String?
        get() = when (val r = request) {
            is PlayRequest.Vod -> r.id
            is PlayRequest.Download -> r.vodId
            else -> null
        }

    /** Sous quelle clé la position est gardée : la VOD, ou la VOD retirée
     *  (elle repartait toujours du début). */
    private val resumeId: String?
        get() = (request as? PlayRequest.Recovered)?.let { AppState.recoveredKey(it.stream.streamId) } ?: vodId

    val isOffline: Boolean get() = request is PlayRequest.Download

    /** Liens des qualités (téléchargement d'une VOD). */
    val links: Map<String, String> get() = master.links

    /** Débit d'une qualité (bits/s), annoncé ou estimé : taille d'un téléchargement. */
    fun bandwidth(key: String): Int = estimatedBandwidth(key, master.links.keys, master.variants)

    /** `play` : lecture demandée. Posée ici seulement, jamais à la fin du
     *  chargement ni par une relance ou un changement de qualité : une pause
     *  d'entre-temps (app quittée, minuterie, pause à la main) reste une pause. */
    fun open(req: PlayRequest, play: Boolean = true) {
        Logger.trace("PLAYER", "Ouverture demandée", describe(req) + if (main) "" else " · lecture secondaire")
        saveProgress()
        job?.cancel()
        tickJob?.cancel()
        // Reprise et saut annulés, état de l'ancienne source remis à zéro :
        // sinon, erreur sur A puis raid vers B, A repartait pendant que B se
        // résolvait, ou par le menu qualité.
        retryJob?.cancel()
        seekJob?.cancel()
        deadCheck?.cancel()
        deadPlaylist.reset()
        val sameLive = req is PlayRequest.Live && req.login.lowercase() == channelLogin?.lowercase()
        request = req
        openCount++
        state = State.Loading()
        errors = 0
        refusedQualities.clear()
        qualityBeforeLowering = null
        chapters = emptyList()
        master = Master()
        qualities = emptyList()
        quality = null
        thumbnail = ""
        lengthSeconds = 0
        // Enregistrement du direct (rembobiner) : gardé pour la même chaîne seulement.
        if (!sameLive) dvrVideoId = null
        player.stop()
        player.playWhenReady = play
        adBackup?.reset()
        if (main && req !is PlayRequest.Live) com.mxfia19.twitchunblock.drops.DropsHeartbeat.stop()
        job = scope.launch { resolve(req) }
    }

    /** Position (ms) : chapitres. */
    fun seekTo(ms: Long) {
        player.seekTo(maxOf(0L, ms))
    }

    fun retry() {
        request?.let { open(it) }
    }

    /** Nouvel essai fait par l'app (réseau revenu, direct relancé, session web
     *  changée) : une lecture en pause le reste. */
    fun retryQuietly() {
        request?.let { open(it, play = player.playWhenReady) }
    }

    /** Chaîne de la lecture : ce qui venait d'une autre chaîne (avatar,
     *  identifiant, spectateurs, abonnement, début du direct) ne reste pas sous
     *  son titre ni dans la notification. Même chaîne : gardé (rembobinage). */
    private fun setChannel(login: String?, name: String?) {
        if (login == null || !login.equals(channelLogin, ignoreCase = true)) {
            avatar = null
            channelId = null
            viewers = 0
            subscriber = null
            startedAt = null
        }
        channelLogin = login
        channelName = name
    }

    private suspend fun resolve(req: PlayRequest) {
        when (req) {
            is PlayRequest.Live -> {
                val r = LiveApi.getLive(req.login) { step -> state = State.Loading(step) }
                // Nom affiché (notification, mini-lecteur, encart TV), le
                // login seulement sans réponse de Twitch.
                setChannel(r.info.login, r.info.displayName?.ifEmpty { null } ?: r.info.login)
                avatar = r.info.avatar
                channelId = r.info.userId
                title = r.info.title
                game = r.info.game
                viewers = r.info.viewers
                startedAt = r.info.startedAt
                source = r.source
                if (r.info.error != null) {
                    if (r.info.error != "offline" && r.info.error != "not_found") Usage.count("live_fail")
                    state = State.Error(errorKey(r.info.error))
                    return
                }
                // Ma source 2, Mon proxy 3… comptés sous « custom » et « proxy ».
                Usage.count("live_" + (r.source?.let { com.mxfia19.twitchunblock.core.LiveSources.statsId(it) } ?: "unknown"))
                dvrVideoId = r.dvrVideoId
                subscriber = r.subscriber
                isClip = false
                start(r.master, startMs = -1)
                if (main && adBackup == null) adBackup = AdBackup(this, scope)
                tickJob = scope.launch { refreshStats(req.login) }
                if (history) com.mxfia19.twitchunblock.core.History.addChannel(r.info.login, r.info.avatar)
                if (main) {
                    // Drops : le flux du compte compte déjà ; sinon ses segments sont demandés à part.
                    com.mxfia19.twitchunblock.drops.DropsHeartbeat.start(r.info.login, pollSegments = r.source != "account")
                }
            }
            is PlayRequest.Vod -> {
                title = req.title
                setChannel(req.channel, req.channel)
                game = ""
                source = null
                // Téléchargée : lue sur le téléphone, sans chercher de source
                // (pas une partie seulement : la VOD entière reste en ligne).
                val saved = Downloads.find(req.id)
                if (saved != null && saved.completed && !saved.isPart) {
                    Logger.trace("PLAYER", "VOD déjà téléchargée : lecture hors ligne", req.id)
                    open(PlayRequest.Download(req.id), play = player.playWhenReady)
                    return
                }
                val (m, error) = VodApi.getVod(req.id)
                if (error != null) {
                    Usage.count("vod_fail")
                    state = State.Error(errorKey(error))
                    return
                }
                Usage.count("vod")
                VodApi.metaWithOwner(req.id)?.let { (meta, owner) ->
                    if (title.isEmpty()) title = meta.title
                    thumbnail = meta.thumbnail
                    lengthSeconds = meta.lengthSeconds
                    com.mxfia19.twitchunblock.core.ContinueWatching.keep(meta)
                    // Lien collé ou numéro : la chaîne vient de la VOD (avatar,
                    // « Voir la chaîne », notification, historique, téléchargement).
                    if (owner != null) {
                        if (channelLogin == null) setChannel(owner.login, owner.name)
                        if (avatar == null && owner.login.equals(channelLogin, ignoreCase = true)) avatar = owner.avatar
                    }
                }
                isClip = false
                // Rembobinage : à l'instant visé sur la barre du direct, sinon près de la fin.
                val resume = when {
                    req.startMs >= 0 -> req.startMs
                    req.rewind -> -1L
                    else -> AppState.vodPosition(req.id)
                }
                start(m, resume)
                tickJob = scope.launch { trackProgress(req.id) }
                // Historique (et « Continuer à regarder ») : TV comprise ; le
                // multi-live ne lit que des directs.
                com.mxfia19.twitchunblock.core.History.addVod(req.id, title, thumbnail, channelLogin)
                if (req.rewind && req.startMs < 0) {
                    // Près de la fin de l'enregistrement : là où en est le direct.
                    seekJob = scope.launch {
                        repeat(50) {
                            val d = player.duration
                            if (d > 0) {
                                player.seekTo(maxOf(0L, d - 90_000L))
                                return@launch
                            }
                            delay(300)
                        }
                    }
                }
                val vodId = req.id
                scope.launch {
                    val list = VodApi.chapters(vodId)
                    if (vodId == this@PlaybackSession.vodId) chapters = list
                }
            }
            is PlayRequest.Download -> {
                val item = Downloads.find(req.vodId)
                if (item == null) {
                    Logger.warn("PLAYER", "VOD téléchargée introuvable", req.vodId)
                    state = State.Error("err_vod_unavailable")
                    return
                }
                Logger.info("PLAYER", "Lecture d'une VOD téléchargée",
                            "${req.vodId} · ${item.quality.ifEmpty { "Source" }}" + if (item.isPart) " · partie" else "")
                title = item.title
                val login = item.channel.takeIf { it.isNotEmpty() }
                setChannel(login, login)
                thumbnail = item.thumbnail
                lengthSeconds = item.lengthSeconds
                source = null
                isClip = false
                // Partie d'une VOD : lue depuis son début, sans toucher à la reprise de la VOD entière.
                start(Master(mapOf(item.quality.ifEmpty { "Source" } to item.uri), item.variants),
                      if (item.isPart) 0L else AppState.vodPosition(req.vodId))
                if (!item.isPart) tickJob = scope.launch { trackProgress(req.vodId) }
            }
            is PlayRequest.Recovered -> {
                val st = req.stream
                title = st.title
                setChannel(st.login, st.login)
                game = st.game
                source = null
                val m = VodApi.recoverResolve(st)
                if (m == null) {
                    Logger.warn("PLAYER", "Diffusion passée introuvable sur le CDN", st.login)
                    state = State.Error("err_vod_unavailable")
                    return
                }
                isClip = false
                val key = AppState.recoveredKey(st.streamId)
                start(m, AppState.vodPosition(key))
                tickJob = scope.launch { trackProgress(key) }
            }
            is PlayRequest.Clip -> {
                val c = BrowseApi.clip(req.slug)
                if (c == null) {
                    Logger.warn("PLAYER", "Clip introuvable", req.slug)
                    state = State.Error("err_clip_unavailable")
                    return
                }
                title = c.title
                setChannel(c.broadcasterLogin, c.broadcasterName ?: c.broadcasterLogin)
                // Pas de source pour un clip : le menu qualité ne montre pas celle du direct précédent.
                source = null
                isClip = true
                start(Master(c.links), startMs = 0)
            }
        }
    }

    /** `prefer` : qualité à reprendre si la liste l'a (retour d'une pause pub
     *  passée sur le flux autoplay, AdBackup : sans elle, la qualité des
     *  préférences, pas celle choisie ou baissée pendant ce direct). */
    private fun start(m: Master, startMs: Long, prefer: String? = null) {
        master = m
        val keys = m.links.keys.toMutableList()
        if (m.text != null) keys += Quality.AUTO
        qualities = Quality.sort(keys, m.variants)
        // Son seul demandé (multi-live) : la variante audio, s'il y en a une.
        val audio = m.links.keys.firstOrNull { Quality.isAudio(it) }
        val kept = prefer?.takeIf { m.links.containsKey(it) || (Quality.isAuto(it) && m.text != null) }
        val key = kept ?: if (audioOnly && audio != null) audio else videoKey(m)
        Logger.info("PLAYER", "Qualité au lancement", key + if (NetworkStatus.isCellular) " (données mobiles)" else "")
        play(key, startMs)
        state = State.Ready
    }

    /** Qualité de l'image au lancement : Auto pour le multi-live, sinon
     *  d'après les préférences (données mobiles comprises). */
    private fun videoKey(m: Master): String {
        val keys = m.links.keys.toMutableList()
        if (m.text != null) keys += Quality.AUTO
        val key = if (forceAuto && m.text != null) Quality.AUTO
                  else Quality.launchKey(keys, AppState.qualityPref, AppState.cellularQuality, NetworkStatus.isCellular, m.variants)
        // Auto, et un original au-dessus de 1080p repris sur le CDN
        // (VodApi.cdnOriginal) : la liste adaptative d'usher (`text`) ne le
        // contient pas. On part dessus, et Auto reprend s'il cale
        // (onBuffering). Pas en multi-live, ni en données mobiles réglées
        // sur Auto ou un palier.
        autoOriginal = !forceAuto && Quality.isAuto(key) && m.links["Source"] != null &&
            (m.variants["Source"]?.height ?: 0) > 1080 &&
            (!NetworkStatus.isCellular || AppState.cellularQuality == "same")
        return if (autoOriginal) "Source" else key
    }

    /** Son seul (multi-live, série 7) : la variante audio_only, ou l'image
     *  rendue comme au lancement ; sans relancer les sources, une lecture en
     *  pause le reste. */
    fun switchAudioOnly(on: Boolean) {
        if (audioOnly == on) return
        audioOnly = on
        if (state !is State.Ready || master.isEmpty) return
        val key = if (on) (master.links.keys.firstOrNull { Quality.isAudio(it) } ?: return) else videoKey(master)
        selectQuality(key, remember = false)
    }

    private fun play(key: String, startMs: Long) {
        // Étapes notées (journal détaillé, et dernière étape d'un « Fil
        // principal bloqué »), comme l'iPhone.
        val began = android.os.SystemClock.elapsedRealtime()
        Logger.step("PLAYER", "Chargement : début", "$key · ${if (isLive) "direct" else "hors direct"} · source ${source ?: "?"} · départ ${startMs / 1000} s")
        quality = key
        readyAt = 0L
        stalls.clear()
        val metadata = MediaMetadata.Builder()
            .setTitle(title.ifEmpty { channelName ?: "TwitchUnblock" })
            .setArtist(channelName)
            .apply { avatar?.let { setArtworkUri(Uri.parse(it)) } }
            .build()
        val item = if (Quality.isAuto(key) && master.text != null) {
            val data = Base64.encodeToString(master.text!!.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            MediaItem.Builder().setUri("data:application/vnd.apple.mpegurl;base64,$data")
                .setMimeType(MimeTypes.APPLICATION_M3U8).setMediaMetadata(metadata).build()
        } else {
            val url = master.links[key] ?: master.links.values.firstOrNull() ?: return
            MediaItem.Builder().setUri(url)
                .setMimeType(if (isClip) MimeTypes.VIDEO_MP4 else MimeTypes.APPLICATION_M3U8)
                .setMediaMetadata(metadata).build()
        }
        applyMaxHeight()
        Logger.step("PLAYER", "Chargement : nouvel élément")
        // Position demandée, 0 compris. Sans position, un enregistrement en
        // cours (playlist sans fin, lue comme un direct par ExoPlayer) part de
        // son point par défaut, près du bord : la barre de la diffusion glissée
        // tout à gauche (0:00) ramenait au direct au lieu du début, et changer
        // de qualité au tout début y renvoyait aussi. Un direct (−1) part
        // toujours du point par défaut.
        if (startMs >= 0) player.setMediaItem(item, startMs) else player.setMediaItem(item)
        Logger.step("PLAYER", "Chargement : prepare()")
        player.prepare()
        Logger.trace("PLAYER", "Chargement : fini", "${android.os.SystemClock.elapsedRealtime() - began} ms sur le fil principal")
    }

    /** Liste en cours (image verticale : gardée pour le retour). */
    val currentMaster: Master get() = master

    /** Autre liste du même direct (image verticale, flux autoplay d'une pause
     *  pub, retour) : relancée comme un changement de qualité, sans chercher
     *  les sources. `prefer` : voir start. */
    fun swapMaster(m: Master, src: String?, prefer: String? = null) {
        if (!isLive || m.isEmpty) return
        val held = liveHeldMs()
        source = src
        start(m, startMs = -1, prefer = prefer)
        held?.let { keepLiveDelay(it) }
        // Drops : un jeton anonyme ne compte pas, la pulsation relit les segments.
        val login = channelLogin
        if (main && login != null) com.mxfia19.twitchunblock.drops.DropsHeartbeat.start(login, pollSegments = src != "account")
    }

    /** Qualité choisie dans le lecteur : retenue comme préférence. `remember`
     *  faux : son seul en arrière-plan et son retour (série 6), pas retenus. */
    fun selectQuality(key: String, remember: Boolean = true) {
        if (key == quality) return
        Logger.step("PLAYER", "Qualité demandée", "$quality → $key")
        if (remember) {
            autoOriginal = false
            qualityBeforeLowering = null
        }
        val held = liveHeldMs()
        val pos = if (isLive) -1L else player.currentPosition
        play(key, pos)
        held?.let { keepLiveDelay(it) }
        val pref = Quality.preferenceFor(key, master.links.keys, master.variants)
        if (remember && pref != null && !NetworkStatus.isCellular && main) AppState.updateQualityPref(pref)
        Logger.info("PLAYER", "Qualité choisie", key)
    }

    /** Calage en pleine lecture (pas au départ de la source, ni juste après
     *  un saut). Au deuxième en une minute : l'original pris par Auto rend la
     *  main à la liste adaptative d'usher (Auto), avec un avis ; sur une
     *  qualité fixe, la qualité baisse (lowerAfterStalls). La préférence ne
     *  change pas. */
    private fun onBuffering() {
        val key = quality ?: return
        if (!player.playWhenReady || isOffline) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (readyAt == 0L || now - readyAt < 2_000 || now - seekedAt < 1_500) return
        stalls.removeAll { now - it > 60_000 }
        stalls += now
        if (stalls.size < 2) return
        if (autoOriginal && Quality.isSource(key) && master.text != null) {
            autoOriginal = false
            stalls.clear()
            Logger.info("PLAYER", "Original trop lourd pour la connexion : retour en Auto")
            com.mxfia19.twitchunblock.ui.PlayerUi.flash(AppState.t("auto_original_slow"), 3_000)
            scope.launch { selectQuality(Quality.AUTO, remember = false) }
            return
        }
        // Lecture principale seulement, comme l'iPhone (le multi-live est en Auto).
        if (main) lowerAfterStalls(key, now)
    }

    /** Calages répétés sur une qualité fixe (débit trop faible : données
     *  mobiles, Wi-Fi faible) : Auto (la qualité suit le débit) si le flux
     *  l'a, sinon le cran du dessous, jamais une qualité que le CDN a
     *  refusée ; 90 s au moins entre deux baisses, avec un avis. Seul ce
     *  lecteur passe plus bas. Comme l'iPhone (lowerQualityAfterStalls). */
    private fun lowerAfterStalls(current: String, now: Long) {
        if (Quality.isAuto(current) || Quality.isAudio(current) || now - lastLowering < 90_000) return
        lastLowering = now
        stalls.clear()
        val keys = master.links.keys
        val next = Quality.AUTO.takeIf { master.text != null && it !in refusedQualities } ?: run {
            val video = keys.filter { it !in refusedQualities && !Quality.isAudio(it) && !Quality.isAuto(it) }
                .sortedByDescending { Quality.height(it, keys, master.variants) }
            val i = video.indexOf(current)
            if (i >= 0) video.getOrNull(i + 1) else null
        }
        if (next == null || next == current) return
        Logger.warn("PLAYER", "Calages répétés : qualité baissée", "$current → $next")
        qualityBeforeLowering = current
        com.mxfia19.twitchunblock.ui.PlayerUi.flash(AppState.t("slow_network_quality"), 4_000)
        scope.launch { selectQuality(next, remember = false) }
    }

    /** Direct reculé (au-delà du retard normal, 3 s) : ce recul (ms), à garder
     *  au changement de qualité ou d'image ; null sinon. */
    private fun liveHeldMs(): Long? {
        if (!isLive || state !is State.Ready) return null
        return PlayerSpeed.liveBehindMs(player)?.takeIf { it > 3_000 }
    }

    /** Même recul sur le nouveau flux, dès que sa fenêtre est connue (avant
     *  le relevé du rattrapage) : relancé au point par défaut, il repartait au
     *  bord (l'iPhone garde le retard). Le saut passe par PlayerSpeed.onSeek,
     *  comme un recul à la barre. Abandonné après 10 s ou par open(). */
    private fun keepLiveDelay(behindMs: Long) {
        seekJob?.cancel()
        val listener = object : Player.Listener {
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                // Même base que la mesure du recul (faible latence ou point par défaut).
                val pos = PlayerSpeed.livePositionBehind(player, behindMs) ?: return
                player.removeListener(this)
                player.seekTo(pos)
            }
        }
        player.addListener(listener)
        seekJob = scope.launch {
            try {
                delay(10_000)
            } finally {
                player.removeListener(listener)
            }
        }
    }

    /** Multi-live : hauteur maximale en qualité Auto (null : sans plafond). */
    fun setMaxHeight(height: Int?) {
        maxHeight = height
        applyMaxHeight()
    }

    private fun applyMaxHeight() {
        val h = maxHeight
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(if (h != null) h * 16 / 9 + 1 else Int.MAX_VALUE, h ?: Int.MAX_VALUE)
            .build()
    }

    fun setVolume(volume: Float) {
        player.volume = volume
    }

    /** Multi-live : seule la tuile qui a le son gère le focus audio. */
    fun handleAudioFocus(on: Boolean) = PlayerFactory.setAudioFocus(player, on)

    /** Minuterie : pause dans `minutes` minutes (null : annulée). */
    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null) {
            if (sleepAt != null) Logger.info("PLAYER", "Minuterie annulée")
            sleepAt = null
            return
        }
        Logger.info("PLAYER", "Minuterie réglée", "$minutes min")
        val at = System.currentTimeMillis() + minutes * 60_000L
        sleepAt = at
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            player.pause()
            sleepAt = null
            Logger.info("PLAYER", "Minuterie : lecture mise en pause", "$minutes min")
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun onError(error: PlaybackException) {
        errors++
        val http = httpError(error)
        Logger.warn("PLAYER", "Erreur de lecture", "${error.errorCodeName} (${errors}) · ${error.cause?.javaClass?.simpleName ?: "?"}" +
            (http?.let { " · HTTP ${it.responseCode} · ${it.dataSpec.uri.host ?: "?"}" } ?: ""))
        // Segment de VOD refusé (403) : souvent l'original d'un passage coupé,
        // sondé « servi » puis effacé. Sans ça, chaque relance relisait la même
        // playlist gardée et retombait dessus. Plus d'originaux pour cette VOD :
        // la relance ci-dessous relit une playlist sans eux.
        if (!isLive && http != null && http.responseCode == 403) VodUnmute.distrust(http.dataSpec.uri.toString())
        // Qualité refusée par le CDN (403, 404, 410) : sa playlist, tout de
        // suite (la relire ne sert à rien, et ExoPlayer l'a déjà relue trois
        // fois) ; un segment, après les relances ci-dessous (passages coupés).
        val refused = http?.takeIf { it.responseCode in REFUSED_CODES }?.dataSpec?.uri
        val playlistRefused = refused != null &&
            (refused.toString() == quality?.let { master.links[it] } || refused.path.orEmpty().endsWith(".m3u8"))
        if (playlistRefused && otherQualityAfterRefusal(refused.toString())) return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW || errors <= 3) {
            // Direct trop loin derrière, ou coupure passagère : on reprend.
            Logger.trace("PLAYER", "Relance après une erreur",
                         "dans ${if (errors <= 1) 500 else 2000} ms" + if (isLive) " · bord du direct" else "")
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(if (errors <= 1) 500L else 2000L)
                if (isLive) player.seekToDefaultPosition()
                player.prepare()
            }
            return
        }
        if (refused != null && otherQualityAfterRefusal(refused.toString())) return
        if (!isClip) Usage.count(if (isLive) "live_play_fail" else "vod_play_fail")
        Logger.error("PLAYER", "Lecture abandonnée après les relances", "${error.errorCodeName} · $errors erreurs")
        state = State.Error(if (isOffline) "err_vod_unavailable" else "err_playback")
    }

    /** Playlist du direct refusée plusieurs fois d'affilée (DeadPlaylistGuard),
     *  même lecteur en pause ou réduit, app en arrière-plan : on demande à
     *  Twitch si la chaîne est en ligne. Plus de diffusion : fin du direct,
     *  lecteur arrêté (plus de relecture sans fin de la playlist morte).
     *  Toujours en ligne : jeton ou adresse périmés, une nouvelle ouverture
     *  si la lecture était demandée (au plus toutes les 2 min), sinon arrêt
     *  sur une erreur. Twitch injoignable : on redemandera aux prochains refus. */
    private fun onDeadPlaylist(code: Int) {
        if (!isLive || deadCheck?.isActive == true) return
        val login = channelLogin ?: (request as? PlayRequest.Live)?.login ?: return
        val opened = openCount
        deadCheck = scope.launch {
            val stats = LiveApi.streamStats(login)
            if (opened != openCount || !isLive) return@launch
            if (stats == null) {
                Logger.warn("PLAYER", "Playlist du direct refusée en boucle", "HTTP $code · Twitch injoignable")
                return@launch
            }
            if (stats.second == null) {
                Logger.info("PLAYER", "Direct terminé (playlist refusée)", "$login · HTTP $code")
                player.stop()
                // Téléphone et TV (`history`) : écran de fin ; une tuile du multi-live a le sien.
                if (main || history) {
                    com.mxfia19.twitchunblock.ui.LiveEnd.mark(this@PlaybackSession)
                    com.mxfia19.twitchunblock.drops.DropsHeartbeat.stop()
                } else {
                    state = State.Error("offline_msg")
                }
                return@launch
            }
            val now = android.os.SystemClock.elapsedRealtime()
            val last = deadReopen?.takeIf { it.first.equals(login, ignoreCase = true) }?.second
            if (player.playWhenReady && (last == null || now - last > 120_000)) {
                deadReopen = Pair(login, now)
                Logger.warn("PLAYER", "Playlist du direct refusée en boucle : nouvelle ouverture", "HTTP $code")
                retry()
            } else {
                Logger.warn("PLAYER", "Playlist du direct refusée en boucle : lecture arrêtée", "HTTP $code")
                player.stop()
                state = State.Error("err_playback")
            }
        }
    }

    /** Réponse HTTP en erreur dans l'erreur du lecteur ou ses causes. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun httpError(error: Throwable): androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException? {
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth++ < 8) {
            if (e is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) return e
            e = e.cause
        }
        return null
    }

    /** VOD refusée par le CDN dans la qualité jouée (l'iPhone restait sur
     *  « Réessayer » : fb_mws3q3qr) : la qualité est écartée jusqu'à la
     *  prochaine ouverture, comme celle de l'adresse refusée (une variante
     *  d'Auto), et la lecture repart au même endroit dans une autre : celle
     *  d'avant une baisse après des calages (lowerAfterStalls), sinon Auto si
     *  c'est l'original pris par Auto, sinon la plus proche en dessous, puis
     *  au-dessus, puis Auto. Pas retenue comme préférence. Faux : rien
     *  d'autre à essayer, l'erreur reste. Comme l'iPhone (vodQualityFailed). */
    private fun otherQualityAfterRefusal(refusedUrl: String): Boolean {
        val current = quality
        if (isLive || isClip || isOffline || current == null) return false
        refusedQualities += current
        master.links.entries.firstOrNull { it.value == refusedUrl }?.let { refusedQualities += it.key }
        val keys = master.links.keys
        val height = { k: String -> if (Quality.isAuto(k)) Int.MAX_VALUE else Quality.height(k, keys, master.variants) }
        val auto = Quality.AUTO.takeIf { master.text != null && it !in refusedQualities }
        val video = keys.filter { it !in refusedQualities && !Quality.isAudio(it) && !Quality.isAuto(it) }
            .sortedByDescending(height)
        val h = height(current)
        val back = qualityBeforeLowering?.takeIf { it !in refusedQualities && master.links[it] != null }
        qualityBeforeLowering = null
        val next = back ?: (if (autoOriginal && Quality.isSource(current)) auto else null)
            ?: video.firstOrNull { height(it) < h } ?: video.lastOrNull { height(it) >= h } ?: auto
        autoOriginal = false
        if (next == null) return false
        Logger.warn("PLAYER", "Qualité refusée par le CDN : autre qualité", "$current → $next")
        errors = 0
        // Hors du rappel d'erreur du lecteur ; annulé par open() comme une relance.
        retryJob?.cancel()
        retryJob = scope.launch { selectQuality(next, remember = false) }
        return true
    }

    private suspend fun refreshStats(login: String) {
        while (scope.isActive) {
            delay(60_000)
            LiveApi.streamStats(login)?.let { (v, started) ->
                viewers = v
                if (started != null) startedAt = started
            }
        }
    }

    private suspend fun trackProgress(id: String) {
        while (scope.isActive) {
            delay(10_000)
            if (player.isPlaying) AppState.saveVodPosition(id, player.currentPosition, player.duration)
        }
    }

    private fun saveProgress() {
        val id = resumeId
        if (id != null && state is State.Ready && !(isOffline && Downloads.find(id)?.isPart == true)) {
            AppState.saveVodPosition(id, player.currentPosition, player.duration)
        }
    }

    fun release() {
        Logger.trace("PLAYER", "Lecture fermée", request?.let { describe(it) } ?: "rien d'ouvert")
        saveProgress()
        job?.cancel()
        tickJob?.cancel()
        sleepJob?.cancel()
        if (main) {
            PlayerHolder.detach(this)
            com.mxfia19.twitchunblock.drops.DropsHeartbeat.stop()
            com.mxfia19.twitchunblock.core.CloudSync.scheduleSoon()
        }
        player.release()
        scope.cancel()
    }

    companion object {
        /** Ce qu'on demande à lire, pour le journal (chaîne ou identifiant, jamais d'adresse). */
        fun describe(req: PlayRequest): String = when (req) {
            is PlayRequest.Live -> "direct ${req.login}"
            is PlayRequest.Vod -> "VOD ${req.id}" + if (req.rewind) " (rembobinage)" else ""
            is PlayRequest.Clip -> "clip ${req.slug}"
            is PlayRequest.Download -> "VOD téléchargée ${req.vodId}"
            is PlayRequest.Recovered -> "diffusion passée ${req.stream.login}"
        }

        /** Refus du CDN (qualité ou fichier absent), pas une coupure du réseau. */
        private val REFUSED_CODES = setOf(403, 404, 410)

        fun errorKey(code: String): String = when (code) {
            "not_found" -> "not_found"
            "network" -> "err_network"
            "no_source" -> "err_no_source"
            "geo_blocked" -> "err_geo_blocked"
            "vod_unavailable" -> "err_vod_unavailable"
            "offline" -> "offline_msg"
            else -> code
        }
    }
}
