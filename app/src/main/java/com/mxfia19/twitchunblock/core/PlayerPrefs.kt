package com.mxfia19.twitchunblock.core

/**
 * Réglages du lecteur (série 5) : vitesse des VODs, remplir l'écran,
 * compresseur audio. Mêmes valeurs par défaut que l'app iPhone et le site.
 */
object PlayerPrefs {
    /** Vitesse des VODs en centièmes (25 = 0,25×, 200 = 2×), gardée d'une
     *  VOD à l'autre ; sert aussi à rattraper un direct reculé. Même réglage
     *  que l'iPhone et le site (« vodSpeed » dans la sauvegarde). */
    val vodSpeed = intPref("vod_speed", 100, 25..200)

    /** Paysage : l'image remplit l'écran (haut et bas coupés). */
    val fillScreen = boolPref("fill_screen", false)

    /** Plein écran (paysage) : une copie floutée de l'image à la place des
     *  bandes noires autour de la vidéo (AmbientBlur.kt). Android 12 et plus,
     *  coupé par défaut, en économie d'énergie, en image dans l'image et sur
     *  la TV. « android_ambientBlur » dans la sauvegarde. */
    val ambientBlur = boolPref("ambient_blur", false)

    /** Compresseur audio (comme celui du site) : pics rabotés, passages calmes remontés. */
    val audioCompressor = boolPref("audio_compressor", false)

    /** Volume (moitié droite) et luminosité (moitié gauche) en glissant
     *  verticalement dans le lecteur, en paysage seulement (série 7,
     *  PlayerGestures). Allumé par défaut : aucun geste vertical n'existait en
     *  paysage. « android_swipeLevels » dans la sauvegarde. */
    val swipeLevels = boolPref("swipe_levels", true)

    /** Portrait : barre de la diffusion, ligne du titre et barre des points
     *  masquées avec les commandes du lecteur, pour laisser la place au chat
     *  (carte de dave, 21/11). Coupé par défaut. « android_autoHideInfo »
     *  dans la sauvegarde. */
    val autoHideInfo = boolPref("autohide_info", false)

    /** Audio spatial (écouteurs compatibles, Android 12L et plus) : « auto » =
     *  choix d'Android, « off » = jamais spatialisé dans l'app, suivi de la
     *  tête compris (PlayerFactory). Comme l'iPhone (SpatialAudio).
     *  « android_spatialAudio » dans la sauvegarde. */
    val spatialAudio = stringPref("spatial_audio", "auto")

    fun setSpatialAudio(v: String) {
        if (v != "auto" && v != "off") return
        spatialAudio.set(v)
        com.mxfia19.twitchunblock.player.PlayerFactory.applySpatialAudio()
        Logger.info("PLAYER", "Audio spatial", if (v == "off") "désactivé" else "automatique")
    }

    fun setCompressor(on: Boolean) {
        audioCompressor.set(on)
        com.mxfia19.twitchunblock.player.AudioCompressor.enabled = on
        Logger.info("PLAYER", "Compresseur audio", if (on) "activé" else "désactivé")
    }
}
