package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.core.BrowsePrefs
import com.mxfia19.twitchunblock.core.BrowseRules
import com.mxfia19.twitchunblock.core.FollowedCategories
import com.mxfia19.twitchunblock.core.Hidden
import com.mxfia19.twitchunblock.core.Category
import com.mxfia19.twitchunblock.core.ListCursor
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NavApi
import com.mxfia19.twitchunblock.core.TopLanguage
import com.mxfia19.twitchunblock.core.TwitchStream
import com.mxfia19.twitchunblock.player.PlayRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Directs d'une catégorie, par pages de 100, dans la langue choisie
 *  (BrowsePrefs.categoryLang, la même pour toutes). Partagé avec la TV. */
class CategoryModel(val category: Category, private val scope: CoroutineScope) {
    val streams = mutableStateListOf<TwitchStream>()
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    /** Suite : GQL sans compte, Helix avec le compte si Twitch refuse. */
    var next by mutableStateOf<ListCursor?>(null)
        private set
    /** Twitch refuse la suite et aucun compte ne prend le relais. */
    var locked by mutableStateOf(false)
        private set
    /** Tags exigés (filtre de twitch.tv, tous à la fois), 5 au plus ; oubliés
     *  avec la page (fb_mxcjo3rd). Avec des tags, la suite par Helix (après
     *  un refus de GQL) est filtrée ici : Helix ne sait pas filtrer par tag. */
    var tags by mutableStateOf<List<String>>(emptyList())
        private set
    /** Langue des directs affichés (« » : toutes). */
    private var loadedLang: String? = null
    /** Tags des directs affichés. */
    private var loadedTags: List<String> = emptyList()
    /** Numéro du chargement : une réponse d'avant (autre langue) est écartée. */
    private var gen = 0
    private var started = false

    fun load() {
        if (started && loadedLang == BrowsePrefs.categoryLang.value && loadedTags == tags) return
        reload()
    }

    /** Nouvelle liste de tags : les directs sont rechargés. */
    fun chooseTags(new: List<String>) {
        if (new == tags) return
        tags = new
        Logger.info("CATEGORIES", "Filtre par tag", if (new.isEmpty()) "aucun" else new.joinToString(", "))
        reload()
    }

    /** Première page relue (langue ou tags changés, tirer pour actualiser) ;
     *  la liste reste jusqu'à la réponse, sauf pour une autre langue ou
     *  d'autres tags. */
    fun reload() {
        started = true
        val lang = BrowsePrefs.categoryLang.value
        val t = tags
        val g = ++gen
        if (lang != loadedLang || t != loadedTags) {
            streams.clear()
            next = null
            locked = false
        }
        loading = true
        failed = false
        scope.launch {
            val page = BrowseApi.streamsByCategory(category.id, lang.ifEmpty { null }, null, t)
            if (g != gen) return@launch
            if (page == null) {
                failed = streams.isEmpty()
                Logger.warn("CATEGORIES", "Directs de la catégorie non chargés", "${category.name} (${category.id}) · langue ${lang.ifEmpty { "toutes" }}" +
                    (if (failed) "" else " · ancienne liste gardée"))
            } else {
                if (page.items.isEmpty()) {
                    Logger.info("CATEGORIES", "Aucun direct dans la catégorie", "${category.name} (${category.id}) · langue ${lang.ifEmpty { "toutes" }}" +
                        (if (t.isEmpty()) "" else " · tags ${t.joinToString(", ")}"))
                }
                streams.clear()
                streams.addAll(page.items.distinctBy { it.login })
                next = page.next?.let { ListCursor.Gql(it) }
                locked = false
                loadedLang = lang
                loadedTags = t
            }
            loading = false
        }
    }

    fun more() {
        val c = next ?: return
        if (loading) return
        loading = true
        val g = gen
        val lang = (loadedLang ?: "").ifEmpty { null }
        val t = loadedTags
        scope.launch {
            val r = NavApi.more(c, streams, { it.login.lowercase() },
                                gql = { BrowseApi.streamsByCategory(category.id, lang, it, t) },
                                helix = { after ->
                                    NavApi.helixStreams(category.id, lang, after)?.let { p ->
                                        if (t.isEmpty()) p else p.copy(items = p.items.filter { hasTags(it, t) })
                                    }
                                })
            if (g == gen) {
                streams.addAll(r.fresh)
                next = r.cursor
                locked = r.locked
                loading = false
            }
        }
    }

    /** Connecté depuis le refus : Helix reprend du début. */
    fun moreWithAccount() {
        if (!locked) return
        locked = false
        next = ListCursor.Helix(null)
        more()
    }
}

/** Tris des lives d'une catégorie : Twitch les donne par spectateurs
 *  décroissants, les autres sont appliqués ici. Comme StreamSort (iOS). */
private val sorts = listOf("viewers_desc" to "sort_viewers_desc", "viewers_asc" to "sort_viewers_asc", "name" to "sort_name")

private fun sorted(list: List<TwitchStream>, sort: String): List<TwitchStream> = when (sort) {
    "viewers_asc" -> list.sortedBy { it.viewers }
    "name" -> list.sortedBy { it.name.lowercase() }
    else -> list.sortedByDescending { it.viewers }
}

/** Le direct porte tous ces tags, sans tenir compte de la casse. */
internal fun hasTags(s: TwitchStream, wanted: List<String>) =
    wanted.all { w -> s.tags.any { it.equals(w, ignoreCase = true) } }

/** Tags tapés ou touchés, ajoutés à `current` : séparés par des espaces ou
 *  des virgules, « # » enlevé ; lettres et chiffres seulement, 25 caractères
 *  au plus (comme sur Twitch) ; casse tapée gardée, sans doublon, 5 au plus. */
internal fun addTags(current: List<String>, raw: String): List<String> {
    val out = current.toMutableList()
    for (w in raw.split(' ', ',')) {
        val v = w.trim().trimStart('#')
        if (v.length in 1..25 && v.all { it.isLetterOrDigit() } && out.none { it.equals(v, ignoreCase = true) }) out += v
    }
    return out.take(5)
}

/** Les tags les plus courants des directs chargés (12 au plus), sans ceux
 *  déjà choisis ; ceux qui commencent par ce qu'on tape, s'il y en a. */
internal fun tagSuggestions(streams: List<TwitchStream>, chosen: List<String>, typed: String): List<String> {
    val skip = chosen.map { it.lowercase() }.toSet()
    val prefix = typed.trim().trimStart('#').lowercase()
    val counts = LinkedHashMap<String, Pair<String, Int>>()
    for (s in streams) for (t in s.tags) {
        val k = t.lowercase()
        if (k in skip || (prefix.isNotEmpty() && !k.startsWith(prefix))) continue
        val c = counts[k]
        counts[k] = (c?.first ?: t) to ((c?.second ?: 0) + 1)
    }
    return counts.values.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase() })
        .take(12).map { it.first }
}

@Composable
fun CategoryScreen(category: Category, nav: Navigator) {
    // Gardé tant que la page reste dans la pile (PhoneApp) : au retour d'un
    // live, les directs déjà chargés et la position restent.
    val model = rememberPageModel("category:" + category.id) { CategoryModel(category, it) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Langue choisie (ici ou dans une autre catégorie) : la liste suit.
    LaunchedEffect(category.id, BrowsePrefs.categoryLang.value) { model.load() }
    var sort by rememberSaveable { mutableStateOf("viewers_desc") }
    // Champ des tags ouvert (bouton « Tag »).
    var tagBar by rememberSaveable { mutableStateOf(false) }
    val list = BrowsePrefs.homeList.value
    val scope = rememberCoroutineScope()
    // Suivi en cours d'envoi à Twitch : le cœur attend sa réponse.
    var following by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(category.name, nav) {
            LayoutToggle()
            // Suivre la catégorie (rangée de l'accueil) : sur le compte Twitch
            // avec la session web, comme une chaîne (série 7), sinon sur l'appareil.
            val local = FollowedCategories.isFollowedLocally(category.id)
            val onTwitch = FollowedCategories.isFollowedOnTwitch(category.id)
            IconButton(onClick = {
                if (!following) {
                    following = true
                    val was = local || onTwitch
                    scope.launch {
                        val note = FollowedCategories.toggleHeart(category)
                        following = false
                        Logger.info("CATEGORIES", if (was) "Cœur de la catégorie : retirée" else "Cœur de la catégorie : suivie",
                                    "${category.name} (${category.id})" + if (note != null) " · avis affiché" else "")
                        note?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
                    }
                }
            }, enabled = !following) {
                Icon(if (local || onTwitch) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                     contentDescription = AppState.t(if (local || onTwitch) "unfollow" else "follow"),
                     tint = if (local || onTwitch) TU.primary else TU.text)
            }
        }
        // Langue, tags et tri.
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageChip()
            SmallChip("🏷 " + (if (model.tags.isEmpty()) AppState.t("cat_tag") else model.tags.joinToString(", ")),
                      model.tags.isNotEmpty()) { tagBar = !tagBar }
            for ((key, label) in sorts) SmallChip(AppState.t(label), sort == key) { sort = key; Logger.trace("CATEGORIES", "Tri", key) }
        }
        if (tagBar || model.tags.isNotEmpty()) TagBar(model.tags, model.streams) { model.chooseTags(it) }
        RefreshBox(loading = model.loading, onRefresh = { model.reload() }) {
        LazyVerticalGrid(
            columns = BrowseGrid.lives(list),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (list) 8.dp else 12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Chaînes masquées écartées (sauf celles qu'on suit) ; la catégorie,
            // ouverte exprès, ne l'est pas. Son nom ne se répète pas sous chaque direct.
            val all = model.streams.toList()
            val shown = sorted(all.filter { BrowseRules.follows(it.login) || (!Hidden.hidesChannel(it.login) && !Hidden.hasHiddenTag(it)) }, sort)
            items(shown, key = { it.login }) { s ->
                BrowseStreamItem(s, list, hideable = true, hideCategory = false, showGame = false) {
                    nav.play(PlayRequest.Live(s.login))
                }
            }
            if (all.size > shown.size) item(span = FullSpan) { HiddenFooter(all.size - shown.size, nav) }
            when {
                model.loading && all.isEmpty() -> item(span = FullSpan) { LoadingBox() }
                model.failed -> item(span = FullSpan) {
                    MessageBox(AppState.t("err_network"), action = AppState.t("retry")) { model.reload() }
                }
                all.isEmpty() && !model.loading -> item(span = FullSpan) {
                    MessageBox(AppState.t(if (model.tags.isEmpty()) "tv_no_live" else "cat_tag_none"))
                }
                model.next != null -> item(span = FullSpan) { MoreButton(model.loading) { model.more() } }
                model.locked && AppState.token != null -> item(span = FullSpan) { MoreButton(model.loading) { model.moreWithAccount() } }
                model.locked -> item(span = FullSpan) { ListEndNote("more_needs_login") }
            }
        }
        }
    }
}

/** Tags exigés (✕ pour en retirer un), champ pour en ajouter (séparés par
 *  des espaces, Rechercher sur le clavier), puis les tags les plus courants
 *  des directs chargés, à toucher pour les ajouter. Catégories et top de
 *  l'accueil ; `horizontal` : marge sur les côtés (0 dans la grille de
 *  l'accueil, qui a déjà la sienne). */
@Composable
internal fun TagBar(tags: List<String>, streams: List<TwitchStream>, horizontal: androidx.compose.ui.unit.Dp = 12.dp,
                    onChange: (List<String>) -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = horizontal, end = horizontal, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (tag in tags) SmallChip("✕ $tag", true) { onChange(tags - tag) }
        if (tags.size < 5) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                textStyle = TextStyle(color = TU.text, fontSize = 13.sp),
                cursorBrush = SolidColor(TU.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onChange(addTags(tags, draft))
                    draft = ""
                }),
                modifier = Modifier.width(150.dp).height(32.dp).clip(RoundedCornerShape(16.dp))
                    .background(TU.surfaceHi).padding(horizontal = 12.dp)
                    .semantics { contentDescription = AppState.t("cat_tag_sub") },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(AppState.t("cat_tag_ph"), color = TU.muted, fontSize = 13.sp, maxLines = 1)
                        inner()
                    }
                },
            )
            for (tag in tagSuggestions(streams, tags, draft)) {
                SmallChip("+ $tag", false) {
                    onChange(addTags(tags, tag))
                    draft = ""
                }
            }
        }
    }
}

/** Langue des lives : toutes, celle de l'appareil, ou une autre ; gardée
 *  pour toutes les catégories. */
@Composable
private fun LanguageChip() {
    var open by remember { mutableStateOf(false) }
    val current = BrowsePrefs.categoryLang.value
    val device = TopLanguage.device
    Box {
        SmallChip("🌐 " + (if (current.isEmpty()) AppState.t("cat_lang_all") else TopLanguage.name(current)) + " ▾",
                  current.isNotEmpty()) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val pick = { code: String ->
                open = false
                BrowsePrefs.categoryLang.set(code)
            }
            DropdownMenuItem(text = { Text((if (current.isEmpty()) "✓ " else "") + AppState.t("cat_lang_all")) }, onClick = { pick("") })
            DropdownMenuItem(text = { Text((if (current == device) "✓ " else "") + TopLanguage.name(device)) }, onClick = { pick(device) })
            HorizontalDivider()
            for ((code, name) in TopLanguage.codes.filter { it != device }.map { it to TopLanguage.name(it) }.sortedBy { it.second.lowercase() }) {
                DropdownMenuItem(text = { Text((if (current == code) "✓ " else "") + name) }, onClick = { pick(code) })
            }
        }
    }
}
