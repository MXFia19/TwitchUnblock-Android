package com.mxfia19.twitchunblock.core

/** Constantes partagées avec l'app iPhone (Constants.swift). */
object Config {
    /** Worker principal (base D1 : sauvegarde, retours, annonces…). */
    const val API_URL = "https://test2.kurzmathis4.workers.dev"
    /** Workers de secours (lives et VODs seulement) : le principal est limité
     *  à 100 000 requêtes par jour (« error code: 1027 » jusqu'à minuit UTC). */
    val API_FALLBACKS = listOf("https://test2-fallback.vxcraftmanpetit.workers.dev")

    const val HELIX_CLIENT_ID = "1e68ku2ehgzy5cy0di3xvfy82sxpf6"
    const val GQL_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
    /** Client-ID public de l'app Android de Twitch : pages suivantes des
     *  listes seulement (sans jeton), la page 1 reste sur le web. */
    const val GQL_NEXT_CLIENT_ID = "kd1unb4b3q4t58fwlpcbzcbnm76a8fp"

    /** Proxys retirés le 18/11 (Luminous, PerfProd, nadeko/TTV.LOL) : ils
     *  laissaient passer des centaines de pubs par jour. Un ordre rangé qui en
     *  contient encore reprend l'ordre automatique (Ma source gardée). */
    val RETIRED_LIVE_SOURCES = setOf("as", "pp", "al", "al2", "eu", "eu2")
    /** Sources du direct, dans l'ordre automatique : la liste du Worker
     *  (LiveSourceList) ; jamais reçue, Moldavie (test) puis Twitch officiel.
     *  « Moldavie » (bg, en test depuis le 18/11 ; « Bulgarie » jusqu'au
     *  15/12/2026, à Sofia) et les relais ajoutés depuis : un serveur
     *  TwitchUnblock à nous (LIVE_SOURCE=twitch, README du site), qui prend le
     *  jeton, la liste maîtresse et les playlists de la vidéo depuis son pays,
     *  les segments restant en direct. Le Worker toujours en dernier. */
    val LIVE_SOURCES: List<String> get() = LiveSourceList.ids
    val LIVE_SOURCE_CHOICES: List<String> get() = listOf("auto") + LIVE_SOURCES
    /** Source « Mon proxy » (série 7, MyProxy.kt) : proposée seulement quand
     *  un proxy est réglé, comme Ma source (« custom »). */
    const val MY_PROXY_SOURCE = "proxy"

    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Safari/537.36"
    val TWITCH_HEADERS = mapOf(
        "User-Agent" to USER_AGENT,
        "Referer" to "https://www.twitch.tv/",
        "Origin" to "https://www.twitch.tv",
    )

    const val DISCORD_URL = "https://discord.gg/cEsMRdxsVq"
    /** Ko-fi : me soutenir (Réglages → À propos, sous Discord). */
    const val KOFI_URL = "https://ko-fi.com/mxfia19"
    /** Notifications dans la minute : le guide du site ajouté à l'écran
     *  d'accueil (ntfy retiré). Comme kNotifInstallURL (iOS). */
    const val NOTIF_INSTALL_URL = "https://twitchunblock-web.pages.dev/?install=notifications"
    const val REPO = "TwitchUnblock/TwitchUnblock-Android"
}
