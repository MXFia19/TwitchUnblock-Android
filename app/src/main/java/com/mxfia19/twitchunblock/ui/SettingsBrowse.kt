package com.mxfia19.twitchunblock.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.BrowsePrefs
import com.mxfia19.twitchunblock.core.I18n
import com.mxfia19.twitchunblock.core.Lang
import com.mxfia19.twitchunblock.feedback.Feedback

/** Langue de l'app. Celles traduites avec l'IA le disent dans la liste (dans
 *  la langue elle-même, pour ses lecteurs) ; choisie, une note et de quoi
 *  signaler une erreur, comme sur l'iPhone. `nav` null (TV) : la note seule. */
@Composable
fun LanguageChoice(nav: Navigator?) {
    Choice(AppState.t("language"),
           Lang.entries.map { it.code to it.label + if (it.machineTranslated) " · " + I18n.t("lang_ai_badge", it) else "" },
           AppState.lang.code) { code ->
        Lang.of(code)?.let { AppState.updateLang(it) }
    }
    if (!AppState.lang.machineTranslated) return
    Text(AppState.t("lang_ai_note"), color = TU.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
    if (nav != null) LinkRow(AppState.t("lang_ai_report")) {
        Feedback.pendingKind = "bug"
        nav.push(Screen.Feedback)
    }
}

/** Réglages de la navigation : accueil, listes, recommandations, onglets (groupe Général). */
@Composable
fun BrowseSettings(nav: Navigator) {
    Toggle(AppState.t("home_list"), AppState.t("br_home_list_sub"), BrowsePrefs.homeList.value) { BrowsePrefs.homeList.set(it) }
    // Chaînes live pour toi, et « Les spectateurs de … regardent aussi » (Recommendations).
    Toggle(AppState.t("reco_setting"), AppState.t("reco_setting_sub"), BrowsePrefs.recommendations.value) {
        BrowsePrefs.recommendations.set(it)
    }
    // Les mêmes en tête du fil de Découvrir (DiscoverFeed).
    if (BrowsePrefs.recommendations.value) {
        Toggle(AppState.t("discover_reco"), AppState.t("discover_reco_sub"), BrowsePrefs.discoverRecommended.value) {
            BrowsePrefs.discoverRecommended.set(it)
        }
    }
    LinkRow(AppState.t("cust_title") + " · " + AppState.t("br_cust_open")) { nav.push(Screen.Customize) }
}
