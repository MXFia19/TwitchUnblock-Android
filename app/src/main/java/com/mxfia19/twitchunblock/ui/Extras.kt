package com.mxfia19.twitchunblock.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Format
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.News
import com.mxfia19.twitchunblock.core.Updates
import com.mxfia19.twitchunblock.core.Usage
import com.mxfia19.twitchunblock.feedback.Feedback
import com.mxfia19.twitchunblock.notify.LiveNotifier
import com.mxfia19.twitchunblock.notify.NotifChannels
import com.mxfia19.twitchunblock.notify.Ntfy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ouvre un lien. Sans app pour l'ouvrir (la plupart des TV n'ont pas de
 *  navigateur), l'adresse s'affiche avec son QR code au lieu de planter. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val uri = LocalUriHandler.current
    var shown by remember { mutableStateOf<String?>(null) }
    shown?.let { link -> LinkDialog(link) { shown = null } }
    return { link ->
        try {
            uri.openUri(link)
        } catch (e: Exception) {
            shown = link
            Logger.warn("APP", "Aucune app pour ouvrir le lien", link)
        }
    }
}

/** Comme LocalUriHandler, avec le repli de rememberLinkOpener : un lien sans
 *  app pour l'ouvrir (téléphone sans navigateur, TV) plantait l'app. */
@Composable
fun rememberSafeUriHandler(): UriHandler {
    val open = rememberLinkOpener()
    return object : UriHandler {
        override fun openUri(uri: String) = open(uri)
    }
}

@Composable
private fun LinkDialog(link: String, onClose: () -> Unit) {
    val qr = remember(link) { runCatching { qrBitmap(link, 360) }.getOrNull() }
    AlertDialog(
        onDismissRequest = onClose,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (qr != null) Image(qr, contentDescription = null, modifier = Modifier.size(180.dp))
                Text(AppState.t("an_link_other_device"), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                Text(link, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(AppState.t("close"), color = TU.primary) }
        },
        containerColor = TU.surface,
        titleContentColor = TU.text,
        textContentColor = TU.text,
    )
}

/** Nouvelle version disponible : télécharger l'APK, ou plus tard. */
@Composable
fun UpdatePrompt() {
    val open = rememberLinkOpener()
    var hidden by remember { mutableStateOf(false) }
    val u = Updates.available ?: return
    if (hidden || Updates.skipped(u)) return
    AlertDialog(
        onDismissRequest = { hidden = true },
        title = { Text(AppState.t("update_title")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(u.name, fontWeight = FontWeight.SemiBold)
                if (u.notes.isNotBlank()) Text(u.notes, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { hidden = true; open(u.apkUrl) }) { Text(AppState.t("update_open"), color = TU.primary) }
        },
        dismissButton = {
            TextButton(onClick = { hidden = true; Updates.skip(u) }) { Text(AppState.t("update_later"), color = TU.text) }
        },
        containerColor = TU.surface,
        titleContentColor = TU.text,
        textContentColor = TU.text,
    )
}

/** Annonce du développeur et sondage, en haut de l'accueil. `onFeedback` :
 *  ouvre le formulaire de signalement sur un type (« bug », « idea »), pour
 *  les boutons de l'annonce ; sans lui (TV, pas de formulaire), ils ne
 *  s'affichent pas. */
@Composable
fun NewsCards(onFeedback: ((String) -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val open = rememberLinkOpener()
    News.announcement?.let { a ->
        Column(
            Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(TU.primaryDim).padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text("📣 " + a.title, color = TU.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("✕", color = TU.muted, fontSize = 16.sp, modifier = Modifier.focusCard({ News.dismiss() }).padding(horizontal = 6.dp))
            }
            if (a.message.isNotEmpty()) Text(a.message, color = TU.text, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            // « Signaler un bug », « Proposer une idée » : le premier plein, l'autre en contour.
            val kinds = a.feedbackKinds
            if (onFeedback != null && kinds.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    kinds.forEachIndexed { n, kind ->
                        val label = (if (kind == "idea") "💡 " else "🐞 ") +
                            AppState.t(if (kind == "idea") "announcement_idea" else "announcement_bug")
                        val size = if (kinds.size > 1) Modifier.weight(1f) else Modifier
                        if (n == 0) {
                            Button(onClick = { onFeedback(kind) }, colors = ButtonDefaults.buttonColors(containerColor = TU.primary), modifier = size) {
                                Text(label, maxLines = 2, textAlign = TextAlign.Center)
                            }
                        } else {
                            OutlinedButton(onClick = { onFeedback(kind) }, modifier = size) {
                                Text(label, color = TU.primary, maxLines = 2, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            a.link?.let { link ->
                Text(link, color = TU.primary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                     modifier = Modifier.padding(top = 4.dp).focusCard({ open(link) }))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                for (e in News.REACTIONS) {
                    val mine = News.reaction == e
                    Text(e, fontSize = 18.sp, modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (mine) TU.primary else Color(0x22FFFFFF))
                        .focusCard({ scope.launch { News.react(if (mine) null else e) } }, RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }
    }
    News.poll?.let { p -> PollCard(p) }
}

@Composable
private fun PollCard(p: News.Poll) {
    val scope = rememberCoroutineScope()
    val picks = remember(p.id, p.mine) { mutableStateListOf<Int>().apply { addAll(p.mine) } }
    val showResults = p.counts != null
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(TU.surface).padding(12.dp)) {
        Text("📊 " + p.question, color = TU.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(AppState.t(if (p.multi) "poll_multi_hint" else "poll_single_hint") +
                 if (p.ended) " · " + AppState.t("poll_ended") else "",
             color = TU.muted, fontSize = 12.sp)
        val total = (p.counts?.sum() ?: 0).coerceAtLeast(1)
        p.options.forEachIndexed { i, option ->
            val selected = i in picks
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (selected) TU.primaryDim else Color(0x14FFFFFF))
                    .focusCard({
                        if (p.ended) return@focusCard
                        if (p.multi) { if (selected) picks.remove(i) else picks.add(i) } else { picks.clear(); picks.add(i) }
                    }, RoundedCornerShape(8.dp))
                    .padding(10.dp),
            ) {
                Row {
                    Text((if (selected) "● " else "○ ") + option, color = TU.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    if (showResults) Text("${(p.counts!!.getOrElse(i) { 0 } * 100 / total)} %", color = TU.muted, fontSize = 13.sp)
                }
                if (showResults) {
                    LinearProgressIndicator(progress = { p.counts!!.getOrElse(i) { 0 } / total.toFloat() }, color = TU.primary,
                                            trackColor = Color.Transparent, modifier = Modifier.fillMaxWidth().height(3.dp).padding(top = 4.dp))
                }
            }
        }
        if (!p.ended) {
            Button(onClick = { scope.launch { News.vote(picks.toList().sorted()) } },
                   enabled = !News.voting && picks.isNotEmpty() && picks.sorted() != p.mine.sorted(),
                   colors = ButtonDefaults.buttonColors(containerColor = TU.primary), modifier = Modifier.padding(top = 8.dp)) {
                Text(AppState.t(if (p.mine.isEmpty()) "poll_vote" else "poll_change"))
            }
        }
        if (showResults) {
            Text(AppState.t("poll_voters").replace("{n}", p.voters.toString()), color = TU.muted, fontSize = 12.sp,
                 modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Réglages des notifications de l'app (Android 8 et plus), sinon sa fiche
 *  dans les réglages d'Android. */
private fun openNotificationSettings(context: android.content.Context) {
    val intent = if (Build.VERSION.SDK_INT >= 26) {
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                               Uri.fromParts("package", context.packageName, null))
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Logger.warn("NOTIF", "Réglages des notifications introuvables", e.message)
    }
}

/** Réglages : notifications de live (natives et ntfy), comptage, mise à jour. */
@Composable
fun NotificationSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uri = rememberSafeUriHandler()
    var ntfyResult by remember { mutableStateOf<String?>(null) }
    var channelsOpen by remember { mutableStateOf(false) }
    // Notifications de l'app permises par Android : relu au retour dans
    // l'app (depuis ses réglages, par exemple).
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var refused by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (granted) LiveNotifier.setEnabled(context, true) else refused = true
    }
    Group(AppState.t("notif_section")) {
        Toggle(AppState.t("notif_live"), AppState.t("notif_live_sub_android"), LiveNotifier.enabled) { on ->
            when {
                !on -> {
                    refused = false
                    LiveNotifier.setEnabled(context, false)
                }
                Build.VERSION.SDK_INT >= 33 && !LiveNotifier.canNotify(context) -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                // Coupées dans les réglages (avant Android 13, aucune demande
                // possible) : rien ne s'afficherait, la fonction reste éteinte.
                !NotificationManagerCompat.from(context).areNotificationsEnabled() -> {
                    allowed = false
                    refused = true
                }
                else -> LiveNotifier.setEnabled(context, true)
            }
        }
        // Refus (après deux, Android ne repose plus la question) ou
        // notifications coupées ensuite : explication et lien vers les réglages.
        if (!allowed && (refused || LiveNotifier.enabled)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(AppState.t("fn_notif_blocked"), color = TU.danger, fontSize = 12.sp)
                TextButton(onClick = { openNotificationSettings(context) }) { Text(AppState.t("fn_notif_settings"), color = TU.primary) }
            }
        }
        if (LiveNotifier.enabled) {
            TextButton(onClick = { LiveNotifier.test(context) }, modifier = Modifier.padding(start = 4.dp)) {
                Text(AppState.t("notif_test"), color = TU.primary)
            }
        }
        Toggle(AppState.t("ntfy_live"), AppState.t("ntfy_sub_android"), Ntfy.enabled) { on ->
            scope.launch { if (on) Ntfy.enable(context) else Ntfy.disable() }
        }
        if (Ntfy.enabled) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(if (Ntfy.synced) AppState.tn("fn_ntfy_status", Ntfy.channels).replace("{n}", Ntfy.channels.toString())
                     else AppState.t("ntfy_pending"), color = TU.muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { uri.openUri(Ntfy.subscribeUrl) }) { Text(AppState.t("ntfy_subscribe"), color = TU.text) }
                    OutlinedButton(onClick = {
                        scope.launch {
                            // Texte gardé (et non sa clé) : clés vues par gen-i18n.
                            ntfyResult = when (Ntfy.test()) {
                                "sent" -> AppState.t("fn_ntfy_test_sent")
                                "limited" -> AppState.t("fn_ntfy_limited")
                                else -> AppState.t("fn_ntfy_failed")
                            }
                        }
                    }) { Text(AppState.t("notif_test"), color = TU.text) }
                }
                ntfyResult?.let { Text(it, color = TU.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        // Chaînes notifiées : les suivies, moins celles coupées (ici, par leur
        // cloche ou par l'action d'une notification).
        if (LiveNotifier.enabled || Ntfy.enabled) {
            val muted = NotifChannels.muted.size
            Column(Modifier.fillMaxWidth().focusCard({ channelsOpen = true }, RoundedCornerShape(0.dp)).padding(12.dp)) {
                Text(AppState.t("notif_channels"), color = TU.text, fontSize = 15.sp)
                Text(if (muted == 0) AppState.t("notif_channels_all")
                     else AppState.t("notif_channels_muted").replace("{n}", muted.toString()), color = TU.muted, fontSize = 12.sp)
            }
        }
    }
    if (channelsOpen) NotifChannelsDialog { channelsOpen = false }
    Group(AppState.t("privacy")) {
        Toggle(AppState.t("share_usage"), AppState.t("share_usage_sub"), Usage.enabled) { Usage.updateEnabled(it) }
        var checked by remember { mutableStateOf(false) }
        TextButton(onClick = { scope.launch { Updates.check(force = true); checked = true } }, enabled = !Updates.checking,
                   modifier = Modifier.padding(start = 4.dp)) {
            Text(AppState.t("update_check"), color = TU.primary)
        }
        if (checked && Updates.available == null) {
            // Vérification ratée : on le dit, pas « l'app est à jour ».
            Text(AppState.t(if (Updates.failed) "update_check_failed" else "update_none"), color = TU.muted, fontSize = 12.sp,
                 modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
        } else if (checked) {
            // Version écartée par « Plus tard » : l'avis ne revient pas, on la
            // dit ici (rien ne s'affichait).
            Updates.available?.let {
                Text(AppState.t("update_title") + " · " + it.name, color = TU.primary, fontSize = 12.sp,
                     modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
            }
        }
    }
}

/** Signalements : en envoyer un, et suivre leurs réponses. */
@Composable
fun FeedbackScreen(nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Ouvert par le bouton d'une annonce : sur son type (Feedback.pendingKind), lu une fois.
    var kind by remember {
        mutableStateOf(Feedback.pendingKind.also { Feedback.pendingKind = null }?.takeIf { it in listOf("bug", "idea", "other") } ?: "bug")
    }
    var message by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<String>() }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    // Photos préparées en arrière-plan (Feedback.photoBase64) : ajout et envoi
    // attendent la fin, avec un indicateur.
    var adding by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        adding = true
        scope.launch {
            for (u in uris) if (photos.size < 3) Feedback.photoBase64(context, u)?.let { photos += it }
            adding = false
        }
    }
    // Liste à jour toute seule tant qu'elle est affichée (états, réponses) ;
    // les signalements signés ailleurs avec le compte arrivent d'abord.
    LaunchedEffect(Unit) {
        Feedback.recoverFromAccount()
        while (true) {
            Feedback.refresh(force = true)
            delay(30_000)
        }
    }
    // À l'écran, une réponse s'y voit : pas de bandeau par-dessus.
    DisposableEffect(Unit) {
        Feedback.inboxViewers++
        onDispose { Feedback.inboxViewers-- }
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(AppState.t("feedback"), nav)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).imePadding()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((k, key) in listOf("bug" to "fb_bug", "idea" to "fb_idea", "other" to "fb_other")) {
                    TabChip(AppState.t(key), kind == k) { kind = k }
                }
            }
            val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TU.primary, unfocusedBorderColor = TU.line,
                                                          focusedTextColor = TU.text, unfocusedTextColor = TU.text)
            OutlinedTextField(
                value = message, onValueChange = { if (it.length <= 2000) message = it }, minLines = 4,
                placeholder = { Text(AppState.t("fb_ph_$kind"), color = TU.muted) }, colors = colors,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            // Nom joint, comme l'iPhone : connecté, signé avec le compte
            // Twitch (interrupteur allumé d'office) ; sinon un pseudo facultatif.
            val signLogin = Feedback.signLogin
            if (signLogin != null) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(TU.surface)) {
                    Toggle(AppState.t("fb_sign"), AppState.t("fb_sign_sub").replace("{login}", signLogin),
                           Feedback.signWithTwitch.value) { Feedback.signWithTwitch.set(it) }
                }
            } else {
                OutlinedTextField(
                    value = Feedback.pseudo.value, onValueChange = { Feedback.pseudo.set(it.take(30)) }, singleLine = true,
                    placeholder = { Text(AppState.t("fb_name_ph"), color = TU.muted) }, colors = colors,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            OutlinedTextField(
                value = contact, onValueChange = { if (it.length <= 100) contact = it }, singleLine = true,
                placeholder = { Text(AppState.t("fb_contact_ph"), color = TU.muted) }, colors = colors,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                               enabled = photos.size < 3 && !adding) {
                    Text(AppState.t("fb_add_photos") + if (photos.isNotEmpty()) " (${photos.size})" else "", color = TU.text)
                }
                if (adding) {
                    androidx.compose.material3.CircularProgressIndicator(color = TU.primary, strokeWidth = 2.dp,
                                                                         modifier = Modifier.padding(start = 8.dp).size(18.dp))
                }
                if (photos.isNotEmpty()) {
                    TextButton(onClick = { photos.clear() }) { Text(AppState.t("remove"), color = TU.danger) }
                }
            }
            Text(AppState.t("fb_info_android"), color = TU.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            // Réglage « Journal détaillé » actif : dit avant l'envoi.
            if (Logger.detailed) {
                val lines = minOf(400, Logger.snapshot().size + Logger.traceCount())
                Text(AppState.t("fb_journal_attached").replace("{n}", lines.toString()), color = TU.muted, fontSize = 12.sp)
            }
            Button(
                onClick = {
                    sending = true
                    result = null
                    scope.launch {
                        val error = Feedback.send(kind, message.trim(), contact.trim(), photos.toList())
                        sending = false
                        result = error ?: "fb_thanks_follow"
                        if (error == null) { message = ""; photos.clear() }
                    }
                },
                enabled = !sending && !adding && message.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                modifier = Modifier.padding(top = 10.dp),
            ) { Text(AppState.t("fb_send")) }
            result?.let { Text(AppState.t(it), color = TU.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }

            if (Feedback.reports.isNotEmpty()) {
                Text(AppState.t("fb_mine"), color = TU.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                     modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                for (r in Feedback.reports) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(TU.surface)
                        .focusCard({ nav.push(Screen.FeedbackThread(r.id)) }, RoundedCornerShape(10.dp)).padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AppState.t("fb_${r.kind}"), color = TU.primary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(AppState.t("fb_status_${r.status}") + if (r.unread) "  ●" else "",
                                 color = if (r.unread) TU.live else TU.muted, fontSize = 12.sp)
                        }
                        Text(r.text, color = TU.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Une discussion de signalement : messages, photos, réponse. */
@Composable
fun FeedbackThreadScreen(id: String, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val report = Feedback.reports.firstOrNull { it.id == id }
    var reply by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    // Photos préparées en arrière-plan, comme FeedbackScreen.
    var adding by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        adding = true
        scope.launch {
            for (u in uris) if (photos.size < 3) Feedback.photoBase64(context, u)?.let { photos += it }
            adding = false
        }
    }
    // Discussion relue toute seule tant qu'elle est ouverte ; terminée, elle
    // n'est lue qu'à l'ouverture (une réponse d'ici la remet au suivi).
    LaunchedEffect(id) {
        Feedback.markSeen(id)
        var opening = true
        while (true) {
            Feedback.refresh(force = true, including = if (opening) setOf(id) else emptySet())
            opening = false
            Feedback.markSeen(id)
            delay(20_000)
        }
    }
    DisposableEffect(id) {
        Feedback.inboxViewers++
        onDispose { Feedback.inboxViewers-- }
    }
    if (report == null) {
        Column(Modifier.fillMaxSize()) {
            PageHeader(AppState.t("fb_mine"), nav)
            MessageBox(AppState.t("fb_gone"))
        }
        return
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        PageHeader(AppState.t("fb_mine"), nav)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(report.messages) { m ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    if (m.status != null) {
                        Text(AppState.t("fb_status_line").replace("{s}", AppState.t("fb_status_${m.status}")) + " · " +
                                 Format.shortDate(m.at), color = TU.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        Column(
                            Modifier.align(if (m.fromTeam) Alignment.Start else Alignment.End).clip(RoundedCornerShape(12.dp))
                                .background(if (m.fromTeam) TU.surface else TU.primaryDim).padding(10.dp),
                        ) {
                            if (m.text.isNotEmpty()) Text(m.text, color = TU.text, fontSize = 14.sp)
                            for (n in m.photos) {
                                AsyncImage(model = Feedback.photoUrl(report, n), contentDescription = null, contentScale = ContentScale.Fit,
                                           modifier = Modifier.padding(top = 4.dp).size(200.dp))
                            }
                            Text((if (m.fromTeam) AppState.t("fb_team") else AppState.t("fb_you")) + " · " + Format.shortDate(m.at),
                                 color = TU.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (report.closed || report.full) {
            Text(AppState.t(if (report.closed) "fb_closed_note" else "fb_full_note"), color = TU.muted, fontSize = 13.sp,
                 modifier = Modifier.fillMaxWidth().background(TU.surface).padding(12.dp))
        } else {
            Column(Modifier.fillMaxWidth().background(TU.surface).padding(8.dp)) {
                error?.let { Text(AppState.t(it), color = TU.danger, fontSize = 12.sp) }
                // Réglage « Journal détaillé » actif : la réponse l'emporte aussi.
                if (Logger.detailed) Text(AppState.t("fb_journal_reply"), color = TU.muted, fontSize = 12.sp)
                OutlinedTextField(
                    value = reply, onValueChange = { if (it.length <= 2000) reply = it },
                    placeholder = { Text(AppState.t("fb_reply_ph"), color = TU.muted) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TU.primary, unfocusedBorderColor = TU.line,
                                                              focusedTextColor = TU.text, unfocusedTextColor = TU.text),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Comme le formulaire principal : 3 photos au plus, et
                    // « Retirer » (les ajouts au-delà étaient ignorés en silence).
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                               enabled = photos.size < 3 && !adding) {
                        Text(AppState.t("fb_add_photos") + if (photos.isNotEmpty()) " (${photos.size}/3)" else "", color = TU.text)
                    }
                    if (photos.isNotEmpty() && !adding) {
                        TextButton(onClick = { photos.clear() }) { Text(AppState.t("remove"), color = TU.danger) }
                    }
                    if (adding) {
                        androidx.compose.material3.CircularProgressIndicator(color = TU.primary, strokeWidth = 2.dp,
                                                                             modifier = Modifier.size(18.dp))
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            sending = true
                            error = null
                            scope.launch {
                                val e = Feedback.reply(id, reply.trim(), photos.toList())
                                sending = false
                                error = e
                                if (e == null) { reply = ""; photos.clear() }
                            }
                        },
                        enabled = !sending && !adding && (reply.isNotBlank() || photos.isNotEmpty()),
                        colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                    ) { Text(AppState.t("fb_reply_send")) }
                }
            }
        }
    }
}
