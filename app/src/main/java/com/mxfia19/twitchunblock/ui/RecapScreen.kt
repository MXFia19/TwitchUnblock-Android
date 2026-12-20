package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.Category
import com.mxfia19.twitchunblock.web.AnnualRecap
import com.mxfia19.twitchunblock.web.AnnualRecapPage
import com.mxfia19.twitchunblock.web.CreatorRecap
import com.mxfia19.twitchunblock.web.RecapCategory
import com.mxfia19.twitchunblock.web.RecapChannel
import com.mxfia19.twitchunblock.web.RecapAnnouncer
import com.mxfia19.twitchunblock.web.RecapEmote
import com.mxfia19.twitchunblock.web.RecapException
import com.mxfia19.twitchunblock.web.ViewerRecap
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** Violet de Twitch, pour les icônes et pastilles de la rétrospective. */
private val RecapPurple = Color(0xFF9146FF)

/**
 * Réglages → Rétrospective Twitch : l'année du compte sur Twitch, comme
 * twitch.tv/annual-recap (AnnualRecap.kt, session web). La dernière année
 * vient seule, les autres se choisissent ; une chaîne ou une catégorie
 * touchée ouvre sa page. Même écran sur l'iPhone (AnnualRecapView) et sur le
 * site (extension TwitchUnblock Connect 0.7.0).
 */
@Composable
fun RecapScreen(nav: Navigator) {
    val scope = rememberCoroutineScope()
    val uri = rememberSafeUriHandler()
    var page by remember { mutableStateOf<AnnualRecapPage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorKey by remember { mutableStateOf<String?>(null) }

    fun load(year: Int?) {
        if (loading) return
        loading = true
        Logger.trace("RECAP", "Rétrospective demandée", year?.toString() ?: "dernière année")
        scope.launch {
            try {
                page = AnnualRecap.load(year)
                errorKey = null
                // Année vue ici : la carte de l'accueil ne l'annonce plus.
                page?.year?.let { RecapAnnouncer.markSeen(it) }
            } catch (e: RecapException) {
                errorKey = if (e.session) "recap_session" else "recap_error"
                Logger.warn("RECAP", "Rétrospective non chargée", "${year ?: "dernière année"} · " +
                    (if (e.session) "session web" else "erreur") + " · ${e.message}")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Réponse inattendue : un message plutôt qu'un plantage.
                errorKey = "recap_error"
                Logger.warn("RECAP", "Rétrospective illisible", "${year ?: "dernière année"} · ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(WebSession.token) {
        page = null
        errorKey = null
        if (WebSession.token != null) load(null)
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(AppState.t("recap_title"), nav)
        if (WebSession.token == null) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(AppState.t("recap_login"), color = TU.text, fontSize = 14.sp)
                Button(onClick = { nav.push(Screen.WebLogin) }, colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                       modifier = Modifier.padding(top = 10.dp)) { Text(AppState.t("web_banner_btn")) }
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                   verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(AppState.t("recap_intro"), color = TU.muted, fontSize = 13.sp) }
            val p = page
            val err = errorKey
            when {
                p != null -> {
                    if (p.years.size > 1) item { RecapYearChips(p, loading) { load(it) } }
                    if (err != null) item { Text(AppState.t(err), color = TU.live, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    val v = p.recap?.viewer?.takeIf { it.hasContent }
                    val c = p.recap?.creator?.takeIf { it.hasContent }
                    if (v == null && c == null) {
                        item {
                            RecapCard {
                                Text(p.year?.let { AppState.t("recap_empty").replace("{y}", it.toString()) } ?: AppState.t("recap_none"),
                                     color = TU.muted, fontSize = 13.sp)
                            }
                        }
                    }
                    if (v != null) viewerItems(v, nav)
                    if (c != null) creatorItems(c, nav)
                    item {
                        TextButton(onClick = { uri.openUri("https://www.twitch.tv/annual-recap") }) {
                            Text(AppState.t("recap_full") + " ↗", color = TU.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                err != null && !loading -> item {
                    RecapCard {
                        Text(AppState.t(err), color = TU.live, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Button(onClick = { load(null) }, colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                               modifier = Modifier.padding(top = 8.dp)) { Text(AppState.t("retry")) }
                    }
                }
                else -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                        CircularProgressIndicator(color = TU.primary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(AppState.t("loading"), color = TU.muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.viewerItems(v: ViewerRecap, nav: Navigator) {
    item {
        RecapStatRows(listOf(
            Triple(v.hoursWatched, "recap_hours", "⏱"),
            Triple(v.daysWatched, "recap_days", "📅"),
            Triple(v.chats, "recap_chats", "💬"),
            Triple(v.subsGifted, "recap_subs_gifted", "🎁"),
            Triple(v.hypeTrains, "recap_hype_trains", "🚂"),
            Triple(v.clips, "recap_clips", "✂"),
        ))
    }
    if (v.channels.isNotEmpty()) item { RecapChannelsCard(v.channels, nav) }
    if (v.categories.isNotEmpty()) item { RecapCategoriesCard(v.categories, "recap_top_categories", nav) }
    if (v.emotes.isNotEmpty()) item { RecapEmotesCard(v.emotes) }
}

private fun LazyListScope.creatorItems(c: CreatorRecap, nav: Navigator) {
    item {
        Column(Modifier.padding(top = 6.dp)) {
            Text(AppState.t("recap_creator"), color = TU.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (c.newAffiliate) RecapBadge(AppState.t("recap_new_affiliate"))
            if (c.newPartner) RecapBadge(AppState.t("recap_new_partner"))
        }
    }
    item {
        RecapStatRows(listOf(
            Triple(c.hoursStreamed, "recap_hours_streamed", "📡"),
            Triple(c.streams, "recap_streams", "🎥"),
            Triple(c.peakViewers, "recap_peak", "👁"),
            Triple(c.hoursWatchedByViewers, "recap_hours_viewers", "⏱"),
            Triple(c.newFollowers, "recap_new_followers", "❤"),
            Triple(c.newSubs, "recap_new_subs", "⭐"),
            Triple(c.chatMessages, "recap_chat_messages", "💬"),
            Triple(c.clips, "recap_channel_clips", "✂"),
            Triple(c.hypeTrains, "recap_hype_trains", "🚂"),
        ))
    }
    if (c.categories.isNotEmpty()) item { RecapCategoriesCard(c.categories, "recap_top_streamed", nav) }
}

@Composable
private fun RecapYearChips(p: AnnualRecapPage, loading: Boolean, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        p.years.forEach { y ->
            val on = y == p.year
            Box(Modifier.clip(RoundedCornerShape(8.dp))
                    .background(if (on) TU.primary else TU.surface)
                    .focusCard({ if (!loading && !on) onPick(y) }, RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(y.toString(), color = if (on) Color.White else TU.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (loading) CircularProgressIndicator(color = TU.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
    }
}

/** Tuiles deux par ligne ; les nombres absents ou à 0 ne sont pas montrés. */
@Composable
private fun RecapStatRows(stats: List<Triple<Double?, String, String>>) {
    val shown = stats.filter { (it.first ?: 0.0) > 0 }
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, key, icon) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(TU.surface).padding(12.dp)) {
                        Text(icon, fontSize = 15.sp, color = RecapPurple)
                        Text(recapNumber(value ?: 0.0), color = TU.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(AppState.t(key), color = TU.muted, fontSize = 12.sp)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecapCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(TU.surface).padding(12.dp)) { content() }
}

@Composable
private fun RecapSectionTitle(key: String) {
    Text(AppState.t(key), color = TU.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
         modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun RecapChannelsCard(list: List<RecapChannel>, nav: Navigator) {
    RecapCard {
        RecapSectionTitle("recap_top_channels")
        list.forEachIndexed { i, ch ->
            Row(Modifier.fillMaxWidth().focusCard({ nav.push(Screen.Channel(ch.login)) }).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text((i + 1).toString(), color = TU.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                AsyncImage(model = ch.avatar, contentDescription = null, contentScale = ContentScale.Crop,
                           modifier = Modifier.size(32.dp).clip(CircleShape).background(TU.surfaceHi))
                Spacer(Modifier.width(10.dp))
                Text(ch.name, color = TU.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                     overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                val h = ch.hours
                if (h != null && h > 0) {
                    Text(AppState.t("recap_hours_short").replace("{n}", recapNumber(h)), color = TU.muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun RecapCategoriesCard(list: List<RecapCategory>, titleKey: String, nav: Navigator) {
    RecapCard {
        RecapSectionTitle(titleKey)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { c ->
                val id = c.id
                val open = Modifier.let { m ->
                    if (id != null) m.focusCard({ nav.push(Screen.CategoryPage(Category(id, c.name, c.boxArt ?: "", null))) },
                                                RoundedCornerShape(6.dp)) else m
                }
                Column(open.width(72.dp)) {
                    AsyncImage(model = c.boxArt, contentDescription = null, contentScale = ContentScale.Crop,
                               modifier = Modifier.width(72.dp).height(96.dp).clip(RoundedCornerShape(6.dp)).background(TU.surfaceHi))
                    Text(c.name, color = TU.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                         overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun RecapEmotesCard(list: List<RecapEmote>) {
    RecapCard {
        RecapSectionTitle("recap_top_emotes")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { e ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(model = "https://static-cdn.jtvnw.net/emoticons/v2/${e.id}/default/dark/2.0",
                                       contentDescription = e.text, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(e.text, color = TU.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                     overflow = TextOverflow.Ellipsis)
                                val n = e.count
                                if (n != null && n > 0) {
                                    Text(AppState.t("recap_times").replace("{n}", recapNumber(n)), color = TU.muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecapBadge(text: String) {
    Text(text, color = RecapPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold,
         modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(RecapPurple.copy(alpha = 0.15f))
             .padding(horizontal = 8.dp, vertical = 3.dp))
}

/** Nombre groupé dans la langue de l'app, à 0,1 près sous 10. */
private fun recapNumber(v: Double): String =
    NumberFormat.getNumberInstance(Locale.forLanguageTag(AppState.lang.code)).apply {
        maximumFractionDigits = if (v < 10) 1 else 0
    }.format(v)
