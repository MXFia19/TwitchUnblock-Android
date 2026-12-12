package com.mxfia19.twitchunblock.core

/**
 * Taille du texte de l'app (Réglages → Général → Apparence, fb_mxcdvvfe),
 * à la place de celle du système : 0 = celle du système, sinon un
 * pourcentage. Appliquée par TUTheme (fontScale de LocalDensity), sans
 * refaire l'interface. Dans la sauvegarde (« android_textScale »), pas
 * synchronisée : elle dépend de l'écran. Comme TextSize (iPhone).
 */
object TextScale {
    /** Pourcentages proposés. */
    val steps = listOf(80, 90, 100, 110, 120, 130, 150, 175, 200)
    val percent = intPref("text_scale", 0, 0..200)

    /** Facteur imposé ; null : celui du système. */
    val factor: Float? get() = percent.value.takeIf { it in steps }?.let { it / 100f }

    fun set(p: Int) {
        val v = if (p in steps) p else 0
        if (v == percent.value) return
        percent.set(v)
        Logger.info("SETTINGS", "Taille du texte", if (v == 0) "taille du système" else "$v %")
    }
}
