package com.mxfia19.twitchunblock.core

import android.media.MediaCodecList
import android.os.Build

/**
 * Réglages des sources et des flux du direct (série 5) : Ma source, image
 * verticale retenue, qualités supérieures. Mêmes clés de sauvegarde que
 * l'app iPhone (customSource, cfg_prefer_vertical, cfg_higher_qualities).
 */
object StreamPrefs {
    /** Ma source : « https://hôte/chemin » d'un serveur luminous-ttv, vide sans. */
    val customSource = stringPref("custom_source", "")

    /** Plusieurs Ma source (carte du 30/11) : 1 (« custom », clé d'avant) puis
     *  2 à 5 (« custom2 »…, clés suffixées « _2 »…). Comme kCustomSourceSlots (iOS). */
    val CUSTOM_SLOTS = 1..5
    private val extraCustom = (2..CUSTOM_SLOTS.last).map { stringPref("custom_source_$it", "") }

    /** Réglage de Ma source n. */
    fun customPref(slot: Int) = if (slot == 1) customSource else extraCustom[slot - 2]

    /** Source de Ma source n : « custom », puis « custom2 »… */
    fun customId(slot: Int): String = if (slot == 1) "custom" else "custom$slot"

    /** Numéro de Ma source d'une source (« custom3 » → 3), null pour une autre. */
    fun customSlot(id: String): Int? {
        if (id == "custom") return 1
        if (!id.startsWith("custom")) return null
        val n = id.removePrefix("custom").toIntOrNull() ?: return null
        return n.takeIf { it >= 2 && it in CUSTOM_SLOTS }
    }

    /** Sources « Ma source » réglées, dans l'ordre des réglages. */
    val customIds: List<String> get() = CUSTOM_SLOTS.filter { customSourceHost(it) != null }.map { customId(it) }

    /** Image verticale choisie : les directs suivants qui en ont une partent dessus. */
    val preferVertical = boolPref("prefer_vertical", false)

    /** Qualités supérieures (1440p…) par le compte : coupé par défaut, comme sur iPhone. */
    val higherQualities = boolPref("higher_qualities", false)

    /** Ma source n saisie : enregistrée si l'adresse est valable (sinon faux,
     *  l'ancienne reste) ; vide = retirée. */
    fun setCustomSource(raw: String, slot: Int = 1): Boolean {
        if (slot !in CUSTOM_SLOTS) return false
        val pref = customPref(slot)
        val trimmed = raw.trim()
        val was = customSourceHost(slot)
        if (trimmed.isEmpty()) {
            pref.set("")
        } else {
            val base = customSourceBase(trimmed) ?: return false
            pref.set(base)
        }
        // Ordre des sources rangé : Ma source y entre en tête, ou en sort.
        if (customSourceHost(slot) != was) LiveSources.onCustomChanged(slot)
        return true
    }

    /** Hôte et chemin de Ma source n, sans « https:// » (comme les autres proxys), null sans. */
    fun customSourceHost(slot: Int = 1): String? =
        customSourceBase(customPref(slot).value)?.removePrefix("https://")

    /**
     * Adresse d'un serveur luminous-ttv à soi : https://, un nom de domaine,
     * sans port ni paramètres (ni adresse IP ni réseau local). Rend
     * « https://hôte/chemin » sans « / » final, ou null. Mêmes règles que
     * customSourceBase (iOS et site).
     */
    fun customSourceBase(value: String): String? {
        val v = value.trim()
        if (v.isEmpty() || v.length > 200) return null
        val u = try { java.net.URI(v) } catch (e: Exception) { return null }
        if (u.scheme?.lowercase() != "https" || u.rawUserInfo != null || u.rawQuery != null || u.rawFragment != null) return null
        if (u.port != -1 && u.port != 443) return null
        val host = u.host?.lowercase() ?: return null
        if (!host.contains('.') || host.startsWith("[") || host.all { it.isDigit() || it == '.' }) return null
        val local = listOf("localhost", "local", "internal", "lan", "home", "arpa")
        if (local.any { host == it || host.endsWith(".$it") }) return null
        val path = (u.rawPath ?: "").trimEnd('/')
        return "https://$host$path"
    }
}

/**
 * Qualités supérieures (Enhanced Broadcasting) : la demande de playlist du
 * direct par le compte annonce à Twitch les codecs que l'appareil décode
 * (`supported_codecs`), et les chaînes concernées y ajoutent leurs 1440p et
 * plus. Jamais pour un jeton anonyme (proxys, Worker, Twitch sans compte) :
 * Twitch le plafonne à 1080p. Comme HigherQualities (iOS), mais seulement
 * pour un compte sans pub sur la chaîne (abonné, Turbo) : la bascule pendant
 * les pauses pub d'un compte qui en a n'est pas portée.
 */
object HigherQualities {
    /** H.264 toujours ; HEVC et AV1 seulement décodés en matériel. Le plus efficace d'abord. */
    val codecs: List<String> by lazy {
        val list = mutableListOf<String>()
        if (hardwareDecoder("video/av01")) list += "av1"
        if (hardwareDecoder("video/hevc")) list += "h265"
        list += "h264"
        Logger.debug("PLAYER", "Codecs décodés en matériel", list.joinToString(","))
        list
    }

    /** Valeur de `supported_codecs` si le réglage est actif, sinon null. */
    fun requested(): String? = if (StreamPrefs.higherQualities.value) codecs.joinToString(",") else null

    /** « H.264 · HEVC · AV1 » (Réglages). */
    val label: String
        get() = codecs.reversed().joinToString(" · ") {
            when (it) { "h264" -> "H.264"; "h265" -> "HEVC"; "av1" -> "AV1"; else -> it }
        }

    private fun hardwareDecoder(mime: String): Boolean = try {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            if (info.isEncoder || info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) return@any false
            if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated
            else {
                // Avant Android 10 : les décodeurs logiciels se reconnaissent à leur nom.
                val n = info.name.lowercase()
                !n.startsWith("omx.google.") && !n.startsWith("c2.android.") && !n.contains(".sw.")
            }
        }
    } catch (e: Exception) {
        Logger.warn("PLAYER", "Liste des décodeurs illisible", "$mime · ${NetFail.describe(e)}")
        false
    }
}
