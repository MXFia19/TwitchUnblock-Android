package com.mxfia19.twitchunblock.ui

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxfia19.twitchunblock.chat.ChatClient
import com.mxfia19.twitchunblock.chat.ChatMessage
import com.mxfia19.twitchunblock.chat.Moderation
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Auth
import com.mxfia19.twitchunblock.core.Logger
import kotlinx.coroutines.launch
import java.util.Locale

// « Dans le chat » (menu ⋯ du chat) et outils de modération de la fiche
// d'une personne. Comme ChattersSheet et la modération de MessageSheet (iOS).

private enum class Role { BROADCASTER, MOD, VIP, VIEWER }

private data class Person(val login: String, val name: String, val role: Role, val color: Int?)

/** Lignes dessinées par section : la recherche trouve les autres. */
private const val SHOWN_PER_SECTION = 500

/** Rôle d'après les badges vus dans le chat, et les VIP (GQL public). */
private fun person(login: String, name: String, seen: ChatClient.Chatter?, vips: Set<String>, channel: String): Person {
    val badges = seen?.badgeIds.orEmpty()
    fun has(set: String) = badges.any { it.startsWith("$set/") }
    val role = when {
        login == channel || has("broadcaster") -> Role.BROADCASTER
        has("moderator") || has("lead_moderator") -> Role.MOD
        login in vips || has("vip") -> Role.VIP
        else -> Role.VIEWER
    }
    return Person(login, name.ifEmpty { login }, role, seen?.color)
}

private fun sectionKey(role: Role, fromTwitch: Boolean) = when (role) {
    Role.BROADCASTER -> "cu_broadcaster"
    Role.MOD -> "cu_mods"
    Role.VIP -> "cu_vips"
    Role.VIEWER -> if (fromTwitch) "cu_viewers" else "cu_chatters"
}

/**
 * Personnes du chat, comme l'onglet Communauté de Twitch : la chaîne, ses
 * modérateurs, ses VIP puis les autres, par ordre alphabétique. Twitch ne
 * donne la liste entière qu'aux modérateurs (outils de modération activés) ;
 * pour les autres, les personnes qui ont écrit depuis l'ouverture du chat
 * (historique compris), rangées d'après leurs badges. Un toucher ouvre leur fiche.
 */
@Composable
internal fun ChattersDialog(client: ChatClient, onUser: (String) -> Unit, onClose: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    var people by remember { mutableStateOf<List<Person>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    /** Liste donnée par Twitch (modérateur) plutôt que tirée du chat. */
    var fromTwitch by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var enabling by remember { mutableStateOf(false) }
    val granted = Auth.modTools.value
    // Modérateur reconnu après l'ouverture (USERSTATE), outils activés : refaite.
    LaunchedEffect(reload, client.isModerator, granted) {
        error = null
        val seen = client.chatters().associateBy { it.login }
        val channel = client.channel.lowercase()
        val me = AppState.user?.id
        if (client.isModerator && granted && !me.isNullOrEmpty()) {
            loading = true
            val broadcaster = client.roomId ?: Moderation.userId(channel)
            val vips = Moderation.vips(channel)
            val (users, count, failure) = if (broadcaster != null) Moderation.chatters(broadcaster, me)
                                          else Triple(emptyList<Moderation.Chatter>(), 0, Moderation.Result(0, ""))
            loading = false
            if (failure == null) {
                fromTwitch = true
                total = count
                people = users.map { person(it.login, it.name, seen[it.login], vips, channel) }.sortedBy { it.login }
                return@LaunchedEffect
            }
            error = AppState.t(failure.errorKey).replace("{m}", failure.detail)
        }
        fromTwitch = false
        people = seen.values.map { person(it.login, it.name, it, emptySet(), channel) }.sortedBy { it.login }
        total = people.size
    }
    val q = filter.trim().lowercase().removePrefix("@")
    val shown = if (q.isEmpty()) people else people.filter { it.login.contains(q) || it.name.lowercase().contains(q) }
    val needsTools = client.isModerator && !granted
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(AppState.t("chat_users") + if (total > 0) " · $total" else "") },
        text = {
            Column {
                if (needsTools) {
                    Text(AppState.t("cu_mod_hint"), color = TU.text, fontSize = 13.sp)
                    Button(onClick = { enabling = true }, colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                           modifier = Modifier.padding(top = 6.dp)) {
                        Text(AppState.t("cu_mod_enable"))
                    }
                }
                error?.let { Text(it, color = TU.danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                if (!fromTwitch && !needsTools) Text(AppState.t("cu_note"), color = TU.muted, fontSize = 11.sp)
                OutlinedTextField(value = filter, onValueChange = { filter = it }, singleLine = true,
                                  placeholder = { Text(AppState.t("cu_search_ph"), color = TU.muted) },
                                  colors = fieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                when {
                    loading -> CircularProgressIndicator(color = TU.primary,
                                                         modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                    shown.isEmpty() -> Text(AppState.t(if (q.isEmpty()) "cu_empty" else "no_result"), color = TU.muted,
                                            fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    else -> LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 6.dp)) {
                        for (role in Role.values()) {
                            val list = shown.filter { it.role == role }
                            if (list.isEmpty()) continue
                            item(key = "h-$role") {
                                Text(AppState.t(sectionKey(role, fromTwitch)).uppercase() + " · ${list.size}",
                                     color = TU.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                     modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp))
                            }
                            items(list.take(SHOWN_PER_SECTION), key = { it.login }) { p ->
                                Row(Modifier.fillMaxWidth().focusCard({ onUser(p.login) }, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, color = p.color?.let { Color(it) } ?: TU.text, fontSize = 14.sp,
                                         fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                         modifier = Modifier.weight(1f, fill = false))
                                    // Pseudo différent du nom affiché (caractères non latins).
                                    if (!p.name.equals(p.login, ignoreCase = true)) {
                                        Text(" " + p.login, color = TU.muted, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                            if (list.size > SHOWN_PER_SECTION) item(key = "more-$role") {
                                Text(AppState.t("cu_more").replace("{n}", "${list.size - SHOWN_PER_SECTION}"),
                                     color = TU.muted, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(AppState.t("close"), color = TU.primary) } },
        dismissButton = { TextButton(onClick = { reload++ }) { Text(AppState.t("cu_refresh"), color = TU.primary) } },
        containerColor = TU.surface, titleContentColor = TU.text, textContentColor = TU.text,
    )
    if (enabling) ModToolsDialog(onDone = { enabling = false; reload++ }) { enabling = false }
}

/** « Activer les outils de modération » : connexion par code avec leurs
 *  droits en plus (Auth.MOD_SCOPES), sur le même compte. Les connexions
 *  suivantes les redemandent jusqu'à la déconnexion. */
@Composable
fun ModToolsDialog(onDone: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(AppState.t("cu_mod_enable")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(AppState.t("cu_mod_hint"), color = TU.muted, fontSize = 13.sp)
                LoginPanel(onDone = {
                    Logger.success("AUTH", "Outils de modération activés", AppState.user?.login)
                    onDone()
                }, showQr = false, mod = true)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(AppState.t("cancel"), color = TU.primary) } },
        containerColor = TU.surface, titleContentColor = TU.text, textContentColor = TU.text,
    )
}

/** « 10 min », « 1 h », « 1 j » dans la langue de l'app. */
fun modDuration(seconds: Int): String {
    val (n, unit) = when {
        seconds >= 86400 -> seconds / 86400 to MeasureUnit.DAY
        seconds >= 3600 -> seconds / 3600 to MeasureUnit.HOUR
        else -> maxOf(1, seconds / 60) to MeasureUnit.MINUTE
    }
    return MeasureFormat.getInstance(Locale.forLanguageTag(AppState.lang.code), MeasureFormat.FormatWidth.SHORT)
        .format(Measure(n, unit))
}

/**
 * Modération dans la fiche d'une personne, pour un modérateur de ce chat :
 * retirer le message touché, bannir (confirmé), débannir, exclure 1 min,
 * 10 min, 1 h ou 24 h, par Helix au nom du compte. Outils pas encore
 * activés : le bouton qui les demande. Le chat montre ensuite l'effet comme
 * toute modération (CLEARMSG, CLEARCHAT).
 */
@Composable
fun ModerationRows(who: String, name: String, client: ChatClient, message: ChatMessage?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirmBan by remember { mutableStateOf(false) }
    var enabling by remember { mutableStateOf(false) }
    var removed by remember(message?.id) { mutableStateOf(false) }
    val toast = { text: String -> Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }

    // kind : delete, timeout (seconds), ban, unban.
    fun moderate(kind: String, seconds: Int? = null) {
        if (busy) return
        val me = AppState.user?.id
        if (me.isNullOrEmpty()) {
            toast(AppState.t("mod_err_scope"))
            return
        }
        busy = true
        scope.launch {
            val broadcaster = client.roomId ?: Moderation.userId(client.channel.lowercase())
            val target = message?.userId?.takeIf { it.isNotEmpty() }
                ?: client.chatters().firstOrNull { it.login == who }?.userId?.takeIf { it.isNotEmpty() }
                ?: Moderation.userId(who)
            if (broadcaster == null || (kind != "delete" && target == null)) {
                Logger.warn("CHAT", "Modération impossible : identifiant introuvable",
                            "$kind · " + if (broadcaster == null) "chaîne ${client.channel}" else "personne visée $who")
            }
            val result = if (broadcaster == null) {
                Moderation.Result(0, "")
            } else if (kind == "delete") {
                if (message != null) Moderation.deleteMessage(broadcaster, me, message.id) else Moderation.Result(0, "")
            } else if (target == null) {
                Moderation.Result(0, "")
            } else if (kind == "unban") {
                Moderation.unban(broadcaster, me, target)
            } else {
                // Exclusion (seconds) ou bannissement (null).
                Moderation.ban(broadcaster, me, target, if (kind == "timeout") seconds else null)
            }
            busy = false
            if (result.ok) {
                if (kind == "delete") removed = true
                toast(when (kind) {
                    "delete" -> AppState.t("mod_done_delete")
                    "unban" -> AppState.t("mod_done_unban").replace("{u}", name)
                    "timeout" -> AppState.t("mod_done_timeout").replace("{u}", name).replace("{d}", modDuration(seconds ?: 60))
                    else -> AppState.t("mod_done_ban").replace("{u}", name)
                })
            } else {
                toast(AppState.t(result.errorKey).replace("{m}", result.detail))
            }
        }
    }

    Text(AppState.t("mod_title").uppercase(), color = TU.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
         modifier = Modifier.padding(start = 12.dp, top = 10.dp))
    if (!Auth.modTools.value) {
        LinkRow(AppState.t("cu_mod_enable")) { enabling = true }
    } else {
        val canDelete = message != null && !removed && !message.deleted && message.notice == null &&
            message.tokens.isNotEmpty() && !message.id.startsWith("local-")
        if (canDelete) ModRow(AppState.t("mod_delete"), TU.danger) { moderate("delete") }
        ModRow(AppState.t("mod_ban"), TU.danger) { confirmBan = true }
        ModRow(AppState.t("mod_unban"), TU.primary) { moderate("unban") }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in listOf(60, 600, 3600, 86400)) {
                val label = modDuration(s)
                OutlinedButton(onClick = { moderate("timeout", s) }, enabled = !busy,
                               contentPadding = PaddingValues(horizontal = 2.dp),
                               modifier = Modifier.weight(1f).semantics {
                                   contentDescription = AppState.t("mod_timeout_for").replace("{d}", label)
                               }) {
                    Text(label, color = TU.text, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
    if (confirmBan) AlertDialog(
        onDismissRequest = { confirmBan = false },
        text = { Text(AppState.t("mod_ban_confirm_title").replace("{u}", name)) },
        confirmButton = {
            TextButton(onClick = { confirmBan = false; moderate("ban") }) { Text(AppState.t("mod_ban"), color = TU.danger) }
        },
        dismissButton = { TextButton(onClick = { confirmBan = false }) { Text(AppState.t("cancel"), color = TU.primary) } },
        containerColor = TU.surface, titleContentColor = TU.text, textContentColor = TU.text,
    )
    if (enabling) ModToolsDialog(onDone = { enabling = false }) { enabling = false }
}

/** Ligne de la fiche, comme LinkRow, dans une autre couleur (danger). */
@Composable
private fun ModRow(text: String, color: Color, onClick: () -> Unit) {
    Text(text, color = color, fontSize = 15.sp,
         modifier = Modifier.fillMaxWidth().focusCard(onClick, RoundedCornerShape(0.dp)).padding(12.dp))
}
