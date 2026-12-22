package com.mxfia19.twitchunblock.ui

import android.os.Build
import androidx.compose.runtime.Composable
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.PlayerExtraPrefs
import com.mxfia19.twitchunblock.core.PlayerPrefs

/** Réglages du lecteur : commandes, affichage et son (groupe Lecteur). */
@Composable
fun PlayerControlsSettings() {
    // Paysage : image jusqu'aux bords (haut et bas coupés). Comme l'iPhone.
    Toggle(AppState.t("fill_screen"), AppState.t("fill_screen_sub"), PlayerPrefs.fillScreen.value) {
        PlayerPrefs.fillScreen.set(it)
    }
    // Plein écran : fond flou au lieu des bandes noires (AmbientBlur.kt).
    // Le flou passe par RenderEffect : Android 12 et plus seulement.
    if (Build.VERSION.SDK_INT >= 31) {
        Toggle(AppState.t("pl_ambient_blur"), AppState.t("pl_ambient_blur_sub"), PlayerPrefs.ambientBlur.value) {
            PlayerPrefs.ambientBlur.set(it)
        }
    }
    // Série 7 : volume et luminosité en glissant, en paysage (PlayerGestures.kt).
    Toggle(AppState.t("s7_swipe_levels"), AppState.t("s7_swipe_levels_sub"), PlayerPrefs.swipeLevels.value) {
        PlayerPrefs.swipeLevels.set(it)
    }
    // Carte de dave (21/11) : en portrait, le chat gagne la place des infos sous la vidéo.
    Toggle(AppState.t("pl_autohide_info"), AppState.t("pl_autohide_info_sub"), PlayerPrefs.autoHideInfo.value) {
        PlayerPrefs.autoHideInfo.set(it)
    }
    // Comme le site (menu du lecteur) : directs et VODs, multi-live compris.
    Toggle(AppState.t("pl_audio_comp"), AppState.t("pl_audio_comp_sub"), PlayerPrefs.audioCompressor.value) {
        PlayerPrefs.setCompressor(it)
    }
    // Comme l'iPhone : le seul choix qu'Android laisse à une app (12L et plus).
    if (Build.VERSION.SDK_INT >= 32) {
        Choice(AppState.t("tv_spatial"),
               listOf("auto" to AppState.t("spatial_auto"), "off" to AppState.t("spatial_off")),
               PlayerPrefs.spatialAudio.value, AppState.t("an_spatial_sub")) { PlayerPrefs.setSpatialAudio(it) }
    }
    // Série 6 : arrière-plan en son seul (avec « Lecture en arrière-plan »),
    // PiP en quittant le lecteur, pastille de la latence. Comme l'iPhone.
    if (AppState.backgroundPlay) {
        Toggle(AppState.t("p6_bg_audio_only"), AppState.t("p6_bg_audio_only_sub"), PlayerExtraPrefs.bgAudioOnly.value) {
            PlayerExtraPrefs.bgAudioOnly.set(it)
        }
    }
    if (Build.VERSION.SDK_INT >= 26) {
        Toggle(AppState.t("pip_on_leave"), AppState.t("p6_pip_on_leave_sub"), PlayerExtraPrefs.pipOnLeave.value) {
            PlayerExtraPrefs.pipOnLeave.set(it)
        }
    }
    Toggle(AppState.t("dbg_latency"), AppState.t("dbg_latency_sub"), PlayerExtraPrefs.showLatency.value) {
        PlayerExtraPrefs.showLatency.set(it)
    }
}
