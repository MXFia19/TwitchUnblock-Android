package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mxfia19.twitchunblock.chat.ChatClient
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger

/*
 * Multi-live : « un chat sous chaque vidéo » (réglage coupé par défaut, comme
 * l'iPhone). Avec exactement deux vidéos, le chat du multi-live allumé et un
 * écran plus large que haut, deux colonnes : la vidéo en haut (16:9, au plus
 * 60 % de la hauteur), son propre chat dessous (le direct, ou rejoué pour une
 * VOD), sans onglets. Sinon, la disposition habituelle (MultiLiveScreen.kt).
 * Deux chats en direct : deux connexions à l'IRC, chacune son ChatClient
 * (rien de partagé entre eux, sauf les emotes et les badges, rangés par
 * chaîne, et BetterTTV en direct, compté par chaîne).
 */

/** Le mode peut s'appliquer : chat permis et montré, deux vidéos, paysage. */
fun multiSplitPossible(model: MultiLiveModel, landscape: Boolean): Boolean =
    landscape && AppState.showChat && MultiPrefs.chat.value && model.tiles.size == 2

/** Le mode s'applique : possible, et le réglage allumé. */
fun multiSplitActive(model: MultiLiveModel, landscape: Boolean): Boolean =
    MultiPrefs.splitChat.value && multiSplitPossible(model, landscape)

/** Deux colonnes, chacune sa vidéo et son chat. `buttons` : le bouton du
 *  chat et celui de ce mode, posés au bord droit des vidéos comme sur la
 *  mosaïque. Clavier ouvert : tout se resserre au-dessus (la saisie reste
 *  visible) plutôt que d'écraser le seul chat. */
@Composable
fun MultiSplitChat(model: MultiLiveModel, nav: Navigator, onOpen: (MultiLiveModel.Tile) -> Unit,
                   buttons: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(TU.bg).imePadding()) {
        val column = (maxWidth - 1.dp) / 2
        val videoHeight = minOf(column * 9f / 16f, maxHeight * 0.6f)
        Row(Modifier.fillMaxSize()) {
            model.tiles.forEachIndexed { i, t ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(TU.line))
                // La colonne suit sa vidéo (⇄) : son chat n'est pas rouvert.
                key(t.key) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        MultiGridTile(model, i, Modifier.fillMaxWidth().height(videoHeight), onOpen = onOpen)
                        Box(Modifier.fillMaxWidth().height(1.dp).background(TU.line))
                        TileChat(t, nav, Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
        // Deux boutons de 36 dp et 6 dp d'écart : centrés sur la hauteur des vidéos.
        buttons(Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = maxOf(videoHeight / 2 - 39.dp, 4.dp)))
    }
}

/** Chat d'une colonne : celui du direct (sa propre connexion), ou rejoué pour
 *  une VOD ; fermé quand la colonne part (vidéo retirée, mode quitté). */
@Composable
private fun TileChat(tile: MultiLiveModel.Tile, nav: Navigator, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val login = if (tile.isVod) null else tile.login.takeIf { it.isNotEmpty() }
    val chat = remember(login) { login?.let { ChatClient(it, scope) } }
    DisposableEffect(chat) {
        chat?.start(tile.session.channelId)
        if (chat != null) Logger.trace("MULTI", "Chat d'une colonne ouvert", tile.key)
        onDispose { chat?.stop() }
    }
    val vodChat = if (tile.isVod) rememberVodChat(tile.session, true) else null
    when {
        chat != null -> ChatPanel(chat, modifier) { nav.push(Screen.Login) }
        vodChat != null -> VodChatList(vodChat, modifier)
        else -> Box(modifier.background(TU.bg))
    }
}

/** Bouton du chat (montré ou replié) et, quand il peut s'appliquer, « un chat
 *  sous chaque vidéo », l'un sous l'autre sur la mosaïque en paysage. */
@Composable
fun MultiChatButtons(chat: Boolean, split: Boolean, modifier: Modifier) {
    if (!chat && !split) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (split) {
            val on = MultiPrefs.splitChat.value
            RoundMultiButton(if (on) MediaIcons.splitFill else MediaIcons.split, AppState.t("multi_split_chat"), on) {
                MultiPrefs.splitChat.set(!on)
                Logger.info("MULTI", if (!on) "Un chat sous chaque vidéo" else "Un seul chat à côté de la mosaïque")
            }
        }
        if (chat) {
            RoundMultiButton(MediaIcons.chat, AppState.t("multi_chat"), MultiPrefs.chat.value) {
                MultiPrefs.chat.set(!MultiPrefs.chat.value)
            }
        }
    }
}

@Composable
private fun RoundMultiButton(icon: ImageVector, description: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x99000000)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = if (on) TU.primary else Color.White, modifier = Modifier.size(18.dp))
    }
}
