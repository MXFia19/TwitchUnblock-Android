package com.mxfia19.twitchunblock.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.AuthExpiredException
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.core.BrowsePrefs
import com.mxfia19.twitchunblock.core.BrowseRules
import com.mxfia19.twitchunblock.core.FollowedCategories
import com.mxfia19.twitchunblock.core.Format
import com.mxfia19.twitchunblock.core.Gql
import com.mxfia19.twitchunblock.core.Hidden
import com.mxfia19.twitchunblock.core.LiveApi
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NetworkStatus
import com.mxfia19.twitchunblock.core.Quality
import com.mxfia19.twitchunblock.core.Recommendations
import com.mxfia19.twitchunblock.core.TopLanguage
import com.mxfia19.twitchunblock.core.TwitchStream
import com.mxfia19.twitchunblock.core.arr
import com.mxfia19.twitchunblock.core.int
import com.mxfia19.twitchunblock.core.obj
import com.mxfia19.twitchunblock.core.objects
import com.mxfia19.twitchunblock.core.str
import com.mxfia19.twitchunblock.player.PlayRequest
import com.mxfia19.twitchunblock.player.DeadPlaylistGuard
import com.mxfia19.twitchunblock.player.PlayerFactory
import com.mxfia19.twitchunblock.web.TwitchFollow
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Clip du fil de Découvrir (clips des dernières 24 h des chaînes du top). */
class FeedClip(val slug: String, val title: String, val thumbnail: String, val viewCount: Int, val durationSeconds: Int,
               val game: String, val login: String, val channelId: String, val channelName: String, val avatar: String?,
               val gameId: String = "")

/**
 * Fil de Découvrir, un seul pour l'app : l'onglet est recréé à chaque
 * passage, le fil reprend où on l'a laissé (mode, page). Le top est relu
 * après 10 min ou quand sa langue change. Fil principal.
 */
object DiscoverFeed {
    /** « live », « following » (chaînes suivies en direct, fb_mxui8m4x) ou « clips ». */
    var mode by mutableStateOf("live")
    val lives = mutableStateListOf<TwitchStream>()
    var livesLoading by mutableStateOf(false)
        private set
    var livesFailed by mutableStateOf(false)
        private set
    private var next: String? = null
    private var loadingMore = false
    /** Langue du top et recommandations ou non, au dernier chargement. */
    private var loadedFor: String? = null
    /** Recommandées par Twitch en tête du fil (réglage). */
    val recommended: Boolean get() = Recommendations.enabled && BrowsePrefs.discoverRecommended.value
    private var loadedAt = 0L
    val clips = mutableStateListOf<FeedClip>()
    var clipsLoading by mutableStateOf(false)
        private set
    var clipsFailed by mutableStateOf(false)
        private set
    private var clipsFor: String? = null
    /** Chaînes suivies en direct (compte Twitch et appareil). */
    val followed = mutableStateListOf<TwitchStream>()
    var followedLoading by mutableStateOf(false)
        private set
    var followedFailed by mutableStateOf(false)
        private set
    private var followedAt = 0L
    private var followedFor: String? = null
    /** Page affichée dans chaque mode. */
    var livePage = 0
    var followPage = 0
    var clipPage = 0
    /** Son des aperçus : coupé au départ ; rallumé, il le reste d'une page à
     *  l'autre jusqu'à la sortie de l'onglet. */
    var sound by mutableStateOf(false)
    /** Photo des chaînes, connue une fois leur direct résolu. */
    val avatars = mutableStateMapOf<String, String>()
    /** Adresses déjà trouvées (5 min) : revenir sur une page ne relance pas
     *  toutes les sources du direct. */
    private val urls = HashMap<String, Pair<String, Long>>()

    suspend fun loadLives(force: Boolean = false) {
        val lang = TopLanguage.resolved()
        val now = System.currentTimeMillis()
        val withReco = recommended
        val key = "$lang|$withReco"
        if (!force && loadedFor == key && lives.isNotEmpty() && now - loadedAt < 600_000) return
        if (livesLoading) return
        livesLoading = true
        livesFailed = false
        // finally : onglet quitté pendant la requête (effet annulé), le
        // drapeau ne reste pas posé (sinon spinner sans fin au retour).
        try {
            val (page, reco) = coroutineScope {
                val first = async { if (withReco) recommendedLives() else emptyList() }
                BrowseApi.topStreams(lang, null) to first.await()
            }
            // Top en panne : les recommandées seules, et un nouvel essai au retour.
            val top = page?.takeIf { !it.refused }
            if (top != null || reco.isNotEmpty()) {
                lives.clear()
                lives.addAll((reco + top?.items.orEmpty()).distinctBy { it.login })
                next = top?.next
                loadedFor = key
                loadedAt = if (top != null) now else 0L
                livePage = 0
            } else if (lives.isEmpty()) {
                livesFailed = true
                Logger.warn("DISCOVER", "Top non chargé", (if (page == null) "sans réponse" else "refusé par Twitch") + " · langue $lang")
            }
        } finally {
            livesLoading = false
        }
    }

    /** Directs recommandés par Twitch (la liste « Chaînes live pour toi »),
     *  sans les chaînes suivies : elles ont leur propre fil. */
    private suspend fun recommendedLives(): List<TwitchStream> =
        Recommendations.shown(Recommendations.forYou().orEmpty(), followed = true).mapNotNull { b ->
            if (b.avatar.isNotEmpty()) avatars[b.login] = b.avatar
            b.stream
        }

    /** Près de la fin : la page suivante du top. */
    suspend fun loadMoreLives() {
        val cursor = next ?: return
        if (loadingMore) return
        loadingMore = true
        try {
            val page = BrowseApi.topStreams(TopLanguage.resolved(), cursor)
            if (page != null) {
                val seen = lives.map { it.login }.toHashSet()
                lives.addAll(page.items.filter { it.login !in seen }.distinctBy { it.login })
                next = if (page.refused) null else page.next
            }
        } finally {
            loadingMore = false
        }
    }

    /**
     * Chaînes suivies en direct, sur le compte Twitch et sur l'appareil, les
     * plus regardées d'abord (comme l'accueil). Relues après 2 min, quand le
     * compte change, ou avec `force` ; la page affichée garde sa chaîne si
     * elle est toujours en direct.
     */
    suspend fun loadFollowed(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val who = AppState.user?.id
        if (!force && followedFor == who && followed.isNotEmpty() && now - followedAt < 120_000) return
        if (followedLoading) return
        followedLoading = true
        followedFailed = false
        try {
            // null : une partie (compte ou appareil) n'a pas été lue.
            val account: List<TwitchStream>? = if (AppState.user == null) emptyList() else try {
                if (AppState.token != null) BrowseApi.followedStreams() else null
            } catch (e: AuthExpiredException) {
                Logger.warn("DISCOVER", "Session Twitch refusée", "${e.javaClass.simpleName}: ${e.message}")
                null
            }
            val list = account?.let { acc ->
                val known = acc.map { it.login.lowercase() }.toHashSet()
                val local = AppState.localFollows.filter { it !in known }
                val extra = if (local.isEmpty()) emptyList() else BrowseApi.liveByLogins(local, partial = true)
                extra?.let { (acc + it).distinctBy { s -> s.login.lowercase() }.sortedByDescending { s -> s.viewers } }
            }
            if (list != null) {
                val current = followed.getOrNull(followPage)?.login
                followed.clear()
                followed.addAll(list)
                followedAt = now
                followedFor = who
                followPage = current?.let { c -> followed.indexOfFirst { it.login == c }.takeIf { it >= 0 } } ?: 0
            } else if (followed.isEmpty()) {
                followedFailed = true
                Logger.warn("DISCOVER", "Directs suivis non chargés", if (account == null) "suivis du compte" else "chaînes de l'appareil")
            }
        } finally {
            followedLoading = false
        }
    }

    /** Clips les plus vus des dernières 24 h des 20 premières chaînes du top. */
    suspend fun loadClips(force: Boolean = false) {
        val logins = lives.filter { BrowseRules.shows(it) }.take(20).map { it.login.lowercase() }
        val key = logins.joinToString(",")
        if (!force && clipsFor == key && clips.isNotEmpty()) return
        if (clipsLoading) return
        if (logins.isEmpty()) {
            clipsFailed = livesFailed
            return
        }
        clipsLoading = true
        clipsFailed = false
        try {
            val list = topClips(logins)
            if (list != null) {
                clips.clear()
                clips.addAll(list.distinctBy { it.slug })
                clipsFor = key
                clipPage = 0
            } else {
                clipsFailed = clips.isEmpty()
                Logger.warn("DISCOVER", "Clips non chargés", "${logins.size} chaînes")
            }
        } finally {
            clipsLoading = false
        }
    }

    /** 10 chaînes par requête (Twitch refuse plus de 15 alias). null : aucune réponse. */
    private suspend fun topClips(logins: List<String>): List<FeedClip>? = coroutineScope {
        val parts = logins.chunked(10).map { chunk -> async { clipsChunk(chunk) } }.awaitAll()
        val answered = parts.filterNotNull()
        if (answered.isEmpty()) null else answered.flatten().sortedByDescending { it.viewCount }
    }

    private suspend fun clipsChunk(list: List<String>): List<FeedClip>? {
        val fields = "id login displayName profileImageURL(width: 70) clips(first: 2, criteria: { period: LAST_DAY, " +
            "sort: VIEWS_DESC }) { edges { node { slug title viewCount durationSeconds thumbnailURL(width: 480, height: 272) " +
            "game { id displayName } } } }"
        val q = "query { " + list.mapIndexed { i, l -> "c$i: user(login: \"${Gql.str(l)}\") { $fields }" }.joinToString(" ") + " }"
        val d = Gql.request(q) ?: return null
        val out = mutableListOf<FeedClip>()
        for (i in list.indices) {
            val u = d.obj("c$i") ?: continue
            val login = u.str("login") ?: continue
            for (e in u.obj("clips")?.arr("edges")?.objects().orEmpty()) {
                val n = e.obj("node") ?: continue
                val slug = n.str("slug") ?: continue
                out += FeedClip(slug, n.str("title") ?: "", n.str("thumbnailURL") ?: "", n.int("viewCount") ?: 0,
                                n.int("durationSeconds") ?: 0, n.obj("game")?.str("displayName") ?: "", login.lowercase(),
                                u.str("id") ?: "", u.str("displayName") ?: login, u.str("profileImageURL"),
                                n.obj("game")?.str("id") ?: "")
            }
        }
        return out
    }

    private fun cached(key: String): String? =
        urls[key]?.takeIf { System.currentTimeMillis() - it.second < 300_000 }?.first

    /** Aperçu d'un direct : ses sources habituelles, en 360p (160p en données mobiles). */
    suspend fun liveUrl(login: String): String? {
        val key = "live:$login"
        cached(key)?.let { return it }
        // Sans le compte : aperçu muet, ses sources habituelles seulement.
        val r = LiveApi.getLive(login, account = false)
        r.info.avatar?.let { avatars[login] = it }
        val links = r.master.links
        if (links.isEmpty()) return null
        val q = Quality.preferred(links.keys, if (NetworkStatus.isCellular) "160" else "360", r.master.variants)
        val url = links[q] ?: return null
        urls[key] = Pair(url, System.currentTimeMillis())
        return url
    }

    /** Aperçu d'un clip, en 360p. */
    suspend fun clipUrl(slug: String): String? {
        val key = "clip:$slug"
        cached(key)?.let { return it }
        val links = BrowseApi.clip(slug)?.links ?: return null
        val url = links[Quality.preferred(links.keys, "360")] ?: return null
        urls[key] = Pair(url, System.currentTimeMillis())
        return url
    }
}

/** Retour au premier plan d'un aperçu : arrêté (direct en arrière-plan,
 *  préparé jamais, playlist morte, erreur), il repart du direct ; un clip en
 *  pause reprend où il était. */
private fun resumePreview(player: ExoPlayer, onRestart: () -> Unit) {
    if (player.playbackState == Player.STATE_IDLE) {
        onRestart()
        player.seekToDefaultPosition()
        player.prepare()
    }
    player.play()
}

/**
 * Onglet Découvrir : un direct (ou un clip) par écran, à faire défiler vers
 * le haut, comme le fil de l'app Twitch. La page affichée joue un aperçu
 * muet en petite qualité ; un toucher ouvre le lecteur complet (son, chat).
 * Un seul lecteur pour tout le fil, rendu dès que l'onglet n'est plus
 * affiché (lecteur ouvert, autre onglet) : l'aperçu s'arrête, et reprend au
 * retour.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DiscoverScreen(nav: Navigator) {
    val context = LocalContext.current
    val feed = DiscoverFeed
    val player = remember { PlayerFactory.build(context, audioFocus = false) }
    var firstFrame by remember { mutableStateOf(false) }
    var previewFailed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onPlayerError(error: PlaybackException) {
                Logger.warn("DISCOVER", "Aperçu interrompu", error.errorCodeName)
                previewFailed = true
            }
        }
        // Playlist du direct refusée en boucle (direct terminé) : aperçu arrêté.
        val guard = DeadPlaylistGuard { code ->
            Logger.info("DISCOVER", "Aperçu arrêté : playlist refusée", "HTTP $code")
            player.stop()
            previewFailed = true
        }
        player.addListener(listener)
        player.addAnalyticsListener(guard)
        onDispose {
            player.removeListener(listener)
            player.removeAnalyticsListener(guard)
            player.release()
            // Son recoupé en quittant l'onglet.
            feed.sound = false
        }
    }
    // App en arrière-plan : l'aperçu s'arrête. Un direct est arrêté, pas mis
    // en pause (en pause, Media3 relit sa playlist sans fin), et repart du
    // direct au retour ; un clip est mis en pause.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP ->
                    if (player.currentMediaItem?.localConfiguration?.mimeType == MimeTypes.APPLICATION_M3U8) player.stop()
                    else player.pause()
                Lifecycle.Event.ON_START -> if (player.mediaItemCount > 0) resumePreview(player) { firstFrame = false; previewFailed = false }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Son rallumé : le focus audio passe aux aperçus ; coupé, la musique d'une autre app continue.
    LaunchedEffect(feed.sound) {
        player.volume = if (feed.sound) 1f else 0f
        PlayerFactory.setAudioFocus(player, feed.sound)
    }
    val lang = TopLanguage.resolved()
    LaunchedEffect(lang, feed.recommended) {
        feed.loadLives()
        if (feed.mode == "clips") feed.loadClips()
    }
    LaunchedEffect(feed.mode, feed.lives.size) { if (feed.mode == "clips") feed.loadClips() }
    LaunchedEffect(feed.mode, AppState.user?.id, AppState.localFollows.size) {
        if (feed.mode == "following") feed.loadFollowed()
    }
    val following = feed.mode == "following"
    val live = feed.mode != "clips"
    // Masquées écartées dès qu'elles le sont (menu ⋯ d'une page, accueil…) ;
    // les chaînes suivies restent toutes.
    val lives = if (following) feed.followed.toList() else feed.lives.filter { BrowseRules.shows(it) }
    // Catégorie masquée : ses clips aussi (seuls les directs l'étaient).
    val clips = feed.clips.filter {
        BrowseRules.follows(it.login) || (!Hidden.hidesChannel(it.login) && !Hidden.hidesCategory(it.gameId))
    }
    val count = if (live) lives.size else clips.size
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabChip(AppState.t("discover_live"), feed.mode == "live") { feed.mode = "live"; Logger.trace("DISCOVER", "Mode", "live") }
            TabChip(AppState.t("discover_following"), following) { feed.mode = "following"; Logger.trace("DISCOVER", "Mode", "following") }
            TabChip(AppState.t("discover_clips"), !live) { feed.mode = "clips"; Logger.trace("DISCOVER", "Mode", "clips") }
        }
        val loading = when {
            following -> feed.followedLoading
            live -> feed.livesLoading
            else -> feed.clipsLoading || feed.livesLoading
        }
        val failed = when {
            following -> feed.followedFailed
            live -> feed.livesFailed
            else -> feed.clipsFailed
        }
        val retry: () -> Unit = {
            scope.launch {
                if (following) {
                    feed.loadFollowed(force = true)
                } else {
                    feed.loadLives(force = true)
                    if (!live) feed.loadClips(force = true)
                }
            }
        }
        when {
            count == 0 && loading -> LoadingBox()
            count == 0 && failed -> MessageBox(AppState.t("err_network"), action = AppState.t("retry"), onAction = retry)
            count == 0 -> MessageBox(AppState.t(if (following) "discover_following_empty" else "discover_empty"),
                                     action = AppState.t("retry"), onAction = retry)
            else -> key(feed.mode) {
                FeedPager(feed.mode, count, live, lives, clips, player, firstFrame, previewFailed, nav,
                          onStart = { firstFrame = false; previewFailed = false }, onFail = { previewFailed = true })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FeedPager(mode: String, count: Int, live: Boolean, lives: List<TwitchStream>, clips: List<FeedClip>, player: ExoPlayer,
                      firstFrame: Boolean, previewFailed: Boolean, nav: Navigator,
                      onStart: () -> Unit, onFail: () -> Unit) {
    val feed = DiscoverFeed
    val start = when (mode) {
        "following" -> feed.followPage
        "clips" -> feed.clipPage
        else -> feed.livePage
    }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, count - 1)) { count }
    // Onglet touché à nouveau : retour à la première page.
    TabTop.Listen(Screen.Discover) { pager.animateScrollToPage(0) }
    val settled = pager.settledPage.coerceIn(0, count - 1)
    LaunchedEffect(settled, count) {
        when (mode) {
            "following" -> feed.followPage = settled
            "clips" -> feed.clipPage = settled
            else -> {
                feed.livePage = settled
                if (settled >= count - 4) feed.loadMoreLives()
            }
        }
    }
    val currentKey = if (live) "live:" + lives[settled].login.lowercase() else "clip:" + clips[settled].slug
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Lecture automatique coupée (Réglages, fb_mwx5te0m) : l'aperçu de la
    // page seulement après ▶, et il s'arrête en changeant de page.
    var startedKey by remember { mutableStateOf<String?>(null) }
    // Autre page : le ▶ ne vaut plus (revenue, l'aperçu repartait seul).
    LaunchedEffect(currentKey) { if (startedKey != currentKey) startedKey = null }
    val idle = !AppState.discoverAutoplay && startedKey != currentKey
    // Aperçu de la page affichée seulement.
    LaunchedEffect(currentKey, idle) {
        onStart()
        player.stop()
        player.clearMediaItems()
        if (idle) return@LaunchedEffect
        Logger.trace("DISCOVER", "Aperçu demandé", "$currentKey · page ${settled + 1}/$count")
        val url = if (live) feed.liveUrl(lives[settled].login.lowercase()) else feed.clipUrl(clips[settled].slug)
        if (url == null) {
            Logger.trace("DISCOVER", "Aperçu sans adresse", currentKey)
            onFail()
            return@LaunchedEffect
        }
        player.setMediaItem(MediaItem.Builder().setUri(url)
                                .setMimeType(if (live) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP4).build())
        // Un clip tourne en boucle.
        player.repeatMode = if (live) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        // État lu maintenant, pas au lancement de l'effet : app quittée
        // pendant la recherche de l'adresse, l'aperçu attend le retour
        // (ON_START) sans être préparé (préparé en pause, un direct relit sa
        // playlist sans fin).
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            player.prepare()
            player.playWhenReady = true
        }
    }
    VerticalPager(
        state = pager,
        key = { i -> if (live) "live:" + lives.getOrNull(i)?.login else "clip:" + clips.getOrNull(i)?.slug },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val current = page == settled
        if (live) {
            val s = lives.getOrNull(page) ?: return@VerticalPager
            val login = s.login.lowercase()
            FeedPage(s.thumb(640, 360), current, player, firstFrame, previewFailed,
                     idle = idle, onPlay = { startedKey = currentKey },
                     onOpen = { nav.play(PlayRequest.Live(login)) },
                     info = {
                         Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                             Row(verticalAlignment = Alignment.CenterVertically) {
                                 LiveBadge()
                                 Spacer(Modifier.width(8.dp))
                                 Text("● " + Format.viewers(s.viewers), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                                      fontWeight = FontWeight.SemiBold)
                             }
                             ChannelLine(s.name, login, s.id, nav)
                             if (s.title.isNotEmpty()) {
                                 Text(s.title, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, maxLines = 2,
                                      overflow = TextOverflow.Ellipsis)
                             }
                             if (s.tags.isNotEmpty()) {
                                 Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                     for (t in s.tags.take(3)) {
                                         Text(t, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                              modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f))
                                                  .padding(horizontal = 8.dp, vertical = 3.dp))
                                     }
                                 }
                             }
                             if (s.game.isNotEmpty()) {
                                 Text("🎮 " + s.game, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1)
                             }
                         }
                     },
                     side = {
                         SideBar(login, s.name, feed.avatars[login], s.viewers, s.gameId, s.game, "https://www.twitch.tv/$login", nav)
                     })
        } else {
            val c = clips.getOrNull(page) ?: return@VerticalPager
            FeedPage(c.thumbnail, current, player, firstFrame, previewFailed,
                     idle = idle, onPlay = { startedKey = currentKey },
                     onOpen = { nav.play(PlayRequest.Clip(c.slug)) },
                     info = {
                         Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                             // « 0:27 » : un clip dure moins d'une minute.
                             val d = maxOf(0, c.durationSeconds)
                             Text("▶ " + Format.viewers(c.viewCount) + " · " + (d / 60) + ":" + "%02d".format(d % 60),
                                  color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                             ChannelLine(c.channelName, c.login, c.channelId, nav)
                             if (c.title.isNotEmpty()) {
                                 Text(c.title, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, maxLines = 2,
                                      overflow = TextOverflow.Ellipsis)
                             }
                             if (c.game.isNotEmpty()) {
                                 Text("🎮 " + c.game, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1)
                             }
                         }
                     },
                     side = { SideBar(c.login, c.channelName, c.avatar, null, "", "", "https://clips.twitch.tv/${c.slug}", nav) })
        }
    }
}

/** Une page : fond flouté, image 16:9 (miniature, l'aperçu par-dessus sur la
 *  page affichée), puis la fiche et la colonne de droite. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FeedPage(thumb: String, current: Boolean, exo: ExoPlayer, firstFrame: Boolean, failed: Boolean,
                     idle: Boolean, onPlay: () -> Unit,
                     onOpen: () -> Unit, info: @Composable () -> Unit, side: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
                   modifier = Modifier.fillMaxSize().blur(24.dp).alpha(0.35f))
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clickable(onClick = onOpen)) {
                if (current) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                isFocusable = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                keepScreenOn = true
                                player = exo
                            }
                        },
                        update = { v -> if (v.player !== exo) v.player = exo },
                        // Page quittée : la vue lâche le lecteur (repris par la suivante).
                        onRelease = { v -> v.player = null },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Miniature tant que l'aperçu n'a pas d'image.
                if (!current || !firstFrame) {
                    AsyncImage(model = thumb, contentDescription = AppState.t("discover_tap"), contentScale = ContentScale.Crop,
                               modifier = Modifier.fillMaxSize())
                }
                if (current && failed) {
                    Text(AppState.t("discover_no_preview"), color = Color.White, fontSize = 13.sp,
                         modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(6.dp))
                             .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                if (current && idle) {
                    // Lecture automatique coupée : l'aperçu à la demande.
                    IconButton(onClick = onPlay,
                               modifier = Modifier.align(Alignment.Center).size(56.dp)
                                   .clip(CircleShape).background(Color(0x8C000000))) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = AppState.t("discover_preview_play"),
                             tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }
                if (current && !idle) {
                    // Son de l'aperçu (coupé au départ), d'un toucher.
                    val on = DiscoverFeed.sound
                    IconButton(onClick = { DiscoverFeed.sound = !on; Logger.trace("DISCOVER", "Son des aperçus", if (!on) "activé" else "désactivé") },
                               modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(40.dp)
                                   .clip(CircleShape).background(Color(0x80000000))) {
                        Icon(if (on) BrowseIcons.volumeUp else BrowseIcons.volumeOff,
                             contentDescription = AppState.t(if (on) "discover_mute" else "discover_unmute"), tint = Color.White)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { info() }
                Spacer(Modifier.width(12.dp))
                side()
            }
        }
    }
}

/**
 * Page d'une chaîne en direct : son aperçu muet en 16:9, comme sur Twitch
 * (fb_mxui8m4x) ; un toucher ouvre le direct. Mêmes sources et même qualité
 * que Découvrir (DiscoverFeed.liveUrl : 360p, 160p en données mobiles), son
 * propre lecteur, rendu en quittant la page ; en pause hors premier plan.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ChannelLivePreview(login: String, thumbnail: String, onOpen: () -> Unit) {
    val context = LocalContext.current
    val player = remember { PlayerFactory.build(context, audioFocus = false) }
    var firstFrame by remember { mutableStateOf(false) }
    var sound by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onPlayerError(error: PlaybackException) {
                Logger.warn("DISCOVER", "Aperçu interrompu", error.errorCodeName)
            }
        }
        // Playlist refusée en boucle (direct terminé) : aperçu arrêté, la miniature reste.
        val guard = DeadPlaylistGuard { code ->
            Logger.info("DISCOVER", "Aperçu de la chaîne arrêté : playlist refusée", "HTTP $code")
            player.stop()
            firstFrame = false
        }
        player.addListener(listener)
        player.addAnalyticsListener(guard)
        onDispose {
            player.removeListener(listener)
            player.removeAnalyticsListener(guard)
            player.release()
        }
    }
    // Hors premier plan : arrêté, pas en pause (en pause, Media3 relit la
    // playlist du direct sans fin) ; au retour, il repart du direct.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.stop()
                Lifecycle.Event.ON_START -> if (player.mediaItemCount > 0) resumePreview(player) { firstFrame = false }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Son rallumé : le focus audio passe à l'aperçu ; coupé, la musique d'une autre app continue.
    LaunchedEffect(sound) {
        player.volume = if (sound) 1f else 0f
        PlayerFactory.setAudioFocus(player, sound)
    }
    LaunchedEffect(login) {
        firstFrame = false
        val url = DiscoverFeed.liveUrl(login.lowercase())
        if (url == null) {
            Logger.trace("DISCOVER", "Aperçu de la chaîne sans adresse", login)
            return@LaunchedEffect
        }
        player.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
        // Hors premier plan : préparé au retour (ON_START), pas en pause.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            player.prepare()
            player.playWhenReady = true
        }
    }
    val thumb = thumbnail.replace("{width}", "640").replace("{height}", "360")
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black)
            .clickable(onClick = onOpen)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    isFocusable = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { v -> if (v.player !== player) v.player = player },
            onRelease = { v -> v.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        // Miniature tant que l'aperçu n'a pas d'image.
        if (!firstFrame && thumb.isNotEmpty()) {
            AsyncImage(model = thumb, contentDescription = AppState.t("discover_tap"), contentScale = ContentScale.Crop,
                       modifier = Modifier.fillMaxSize())
        }
        LiveBadge(Modifier.align(Alignment.TopStart).padding(8.dp))
        if (firstFrame) {
            IconButton(onClick = { sound = !sound },
                       modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(36.dp)
                           .clip(CircleShape).background(Color(0x80000000))) {
                Icon(if (sound) BrowseIcons.volumeUp else BrowseIcons.volumeOff,
                     contentDescription = AppState.t(if (sound) "discover_mute" else "discover_unmute"), tint = Color.White)
            }
        }
    }
}

/** Nom de la chaîne (vers sa page) et bouton Suivre. */
@Composable
private fun ChannelLine(name: String, login: String, channelId: String, nav: Navigator) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1,
             overflow = TextOverflow.Ellipsis,
             modifier = Modifier.weight(1f, fill = false).clickable { nav.push(Screen.Channel(login)) })
        if (!AppState.isOwnChannel(login)) {
            Spacer(Modifier.width(10.dp))
            FollowButton(login, channelId, name)
        }
    }
}

/** Suivre : sur Twitch avec la session web, sinon sur l'appareil (comme la
 *  page d'une chaîne). Ne plus suivre se confirme. */
@Composable
private fun FollowButton(login: String, channelId: String, name: String) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var twitch by remember(login) { mutableStateOf<Boolean?>(null) }
    var id by remember(login) { mutableStateOf(channelId) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(login, WebSession.token) {
        twitch = null
        if (WebSession.active) {
            TwitchFollow.status(login)?.let { (following, uid) ->
                twitch = following
                id = uid
            }
        }
    }
    val usesTwitch = twitch != null
    val followed = if (usesTwitch) twitch == true else AppState.isFollowedLocally(login)
    val send: (Boolean) -> Unit = { want ->
        if (!busy && id.isNotEmpty()) {
            busy = true
            scope.launch {
                // Twitch a refusé (limite de suivis, chaîne qui bloque…) : on le dit.
                val code = TwitchFollow.set(id, want)
                if (code == null) twitch = want
                else android.widget.Toast.makeText(context, followFailedText(code), android.widget.Toast.LENGTH_LONG).show()
                busy = false
            }
        }
    }
    Text(AppState.t(if (followed) "following" else "follow"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
         maxLines = 1,
         modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (followed) Color.White.copy(alpha = 0.16f) else TU.primary)
             .clickable(enabled = !busy) {
                 when {
                     followed -> confirm = true
                     usesTwitch -> send(true)
                     else -> AppState.toggleLocalFollow(login)
                 }
             }
             .padding(horizontal = 12.dp, vertical = 5.dp))
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(AppState.t("unfollow_confirm").replace("{c}", name.ifEmpty { login })) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (usesTwitch) send(false) else if (AppState.isFollowedLocally(login)) AppState.toggleLocalFollow(login)
                }) { Text(AppState.t("unfollow"), color = TU.danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(AppState.t("cancel"), color = TU.text) } },
            containerColor = TU.surface, titleContentColor = TU.text,
        )
    }
}

/** Colonne de droite : photo de la chaîne (vers sa page), spectateurs,
 *  partager, masquer la chaîne ou sa catégorie (jamais ce qu'on suit). */
@Composable
private fun SideBar(login: String, name: String, avatar: String?, viewers: Int?, gameId: String, game: String, link: String,
                    nav: Navigator) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Avatar(avatar, 48.dp, Modifier.clickable { nav.push(Screen.Channel(login)) })
        if (viewers != null) {
            Text("● " + Format.viewers(viewers), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
            try {
                context.startActivity(Intent.createChooser(send, AppState.t("share")))
            } catch (e: Exception) {
                Logger.warn("DISCOVER", "Partage impossible", e.message)
            }
        }) {
            Icon(Icons.Filled.Share, contentDescription = AppState.t("share"), tint = Color.White)
        }
        val hideChannel = !BrowseRules.follows(login)
        val hideGame = gameId.isNotEmpty() && game.isNotEmpty() && !FollowedCategories.isFollowed(gameId)
        if (hideChannel || hideGame) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = null, tint = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (hideChannel) {
                        DropdownMenuItem(text = { Text(AppState.t("hide_channel")) }, onClick = {
                            menu = false
                            Logger.info("MASQUÉS", "Chaîne masquée", login)
                            Hidden.hideChannel(login, name)
                        })
                    }
                    if (hideGame) {
                        DropdownMenuItem(text = { Text(AppState.t("hide_category").replace("{c}", game)) }, onClick = {
                            menu = false
                            Logger.info("MASQUÉS", "Catégorie masquée", "$game ($gameId)")
                            Hidden.hideCategory(gameId, game, "")
                        })
                    }
                }
            }
        }
    }
}
