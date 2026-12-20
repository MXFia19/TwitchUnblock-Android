package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mxfia19.twitchunblock.chat.ChatClient
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.player.PlayRequest
import kotlinx.coroutines.delay

/** Chat d'une chaîne hors ligne (to-do du 05/11, comme l'iPhone et le site) :
 *  Twitch le garde ouvert entre deux streams, on y lit et on y écrit comme
 *  pendant un live. Sans direct, ni points ni événements : seul le chat est
 *  lancé. Identifiant inconnu : le ROOMSTATE de Twitch le donne.
 *
 *  Chaîne passée en direct pendant qu'on est sur son chat : toutes les 30 s
 *  (app au premier plan), une petite requête regarde si elle l'est ; oui, un
 *  bandeau « … est en direct » avec Regarder, qui ferme la fenêtre et lance
 *  le live (pas d'office : on était peut-être en train d'écrire). */
@Composable
fun OfflineChatWindow(login: String, channelId: String?, nav: Navigator, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val chat = remember(login) { ChatClient(login.lowercase(), scope) }
    DisposableEffect(chat) {
        chat.start(channelId)
        onDispose { chat.stop() }
    }
    // Nom affiché de la chaîne, une fois passée en direct.
    var liveName by remember(login) { mutableStateOf<String?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(login) {
        while (liveName == null) {
            delay(30_000)
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) continue
            liveName = BrowseApi.liveByLogins(listOf(login.lowercase()))?.firstOrNull()?.name
            if (liveName != null) Logger.info("CHAT", "Chat hors ligne : la chaîne est passée en direct", login)
        }
    }
    val name = liveName
    ChatOnlyWindow(chat, onOpenChannel = { nav.push(Screen.Channel(it)) }, onLogin = { nav.push(Screen.Login) },
                   onClose = onClose, notice = AppState.t("chat_offline_open"),
                   banner = if (name == null) null else {
                       { LiveNowBanner(name) { onClose(); nav.play(PlayRequest.Live(login)) } }
                   })
}

/** « … est en direct » et Regarder (rouge, comme l'iPhone). */
@Composable
private fun LiveNowBanner(name: String, onWatch: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(TU.live.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(TU.live, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(AppState.t("went_live").replace("{c}", name), color = TU.text, fontSize = 14.sp,
             fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Button(onClick = onWatch, colors = ButtonDefaults.buttonColors(containerColor = TU.live, contentColor = Color.White),
               contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            Text(AppState.t("notif_action_watch"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
