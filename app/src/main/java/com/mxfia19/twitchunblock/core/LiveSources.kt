package com.mxfia19.twitchunblock.core

import java.util.Collections

/**
 * Ordre des sources du direct (série 6), comme liveSourceOrder (iOS) et le
 * site : chaque source à la place choisie, Ma source et Mon proxy (série 7)
 * compris quand ils sont réglés, le Worker toujours en dernier. Avant lui, seule la première source
 * se choisissait (AppState.liveSource, gardée pour la TV et la sauvegarde) :
 * un ordre jamais rangé part d'elle.
 */
object LiveSources {
    /** Ordre rangé (identifiants séparés par des virgules) ; vide : jamais rangé. */
    val saved = stringPref("live_source_order", "")

    /** Chaînes lues sans le compte jusqu'au prochain lancement : une source
     *  choisie dans le lecteur pendant une lecture par le compte (comme l'iPhone). */
    private val accountSkipped: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun skipsAccount(login: String): Boolean = login.lowercase() in accountSkipped

    fun skipAccount(login: String) {
        if (accountSkipped.add(login.lowercase())) Logger.info("LIVE", "Compte mis de côté pour $login", "jusqu'au prochain lancement")
    }

    /** Ordre essayé par getLive : celui des réglages, puis le Worker. */
    fun steps(): List<String> = order() + "worker"

    /** Ordre des réglages. Une première source choisie ailleurs depuis le
     *  dernier rangement (TV, sauvegarde importée) passe en tête ;
     *  « Automatique » remet l'ordre par défaut. */
    fun order(): List<String> {
        val chosen = AppState.liveSource
        var list = parse(saved.value)
        if (list.isNotEmpty()) {
            val first = list.firstOrNull { it in Config.LIVE_SOURCES }
            if (chosen == "auto") {
                list = emptyList()
            } else if (chosen in Config.LIVE_SOURCES && chosen != first) {
                // Sources à soi (Ma source, Mon proxy) gardées devant.
                val head = list.takeWhile { isPersonal(it) }
                list = head + chosen + list.filter { it != chosen && it !in head }
            }
        } else if (chosen in Config.LIVE_SOURCES) {
            list = listOf(chosen)
        }
        return complete(list)
    }

    /** Ordre par défaut : l'automatique, Ma source puis Mon proxy en tête quand ils sont réglés. */
    fun defaultOrder(): List<String> = complete(emptyList())

    /** Monte (−1) ou descend (+1) une source d'un cran. */
    fun move(id: String, delta: Int) {
        val list = order().toMutableList()
        val i = list.indexOf(id)
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list[i] = list[j]
        list[j] = id
        save(list)
    }

    /** En tête de l'ordre (choisie dans le menu du lecteur). */
    fun prefer(id: String) {
        val list = order()
        if (list.firstOrNull() == id || id !in list) return
        save(listOf(id) + list.filter { it != id })
        Logger.info("SETTINGS", "Source du direct en tête", id)
    }

    fun reset() {
        saved.set("")
        if (AppState.liveSource != "auto") AppState.updateLiveSource("auto")
        Logger.info("SETTINGS", "Ordre des sources", "par défaut")
    }

    /** Ordre reçu (sauvegarde, synchro) : complété, comme le reste. */
    fun setOrder(list: List<String>) {
        if (list.none { it in Config.LIVE_SOURCES || isPersonal(it) }) return
        save(complete(list))
    }

    /** Source à soi : Ma source n (« custom », « custom2 »…) ou Mon proxy n
     *  (« proxy », « proxy2 »…), réglée ou non. */
    fun isPersonal(id: String): Boolean = StreamPrefs.customSlot(id) != null || MyProxy.slotOf(id) != null

    /** Nom de source pour /stats : les Ma source et Mon proxy suivants sous
     *  « custom » et « proxy ». */
    fun statsId(id: String): String = when {
        StreamPrefs.customSlot(id) != null -> "custom"
        MyProxy.slotOf(id) != null -> Config.MY_PROXY_SOURCE
        else -> id
    }

    /** Ma source n ajoutée ou changée : en tête (comme l'iPhone et le site) ;
     *  retirée : enlevée de l'ordre rangé. */
    fun onCustomChanged(slot: Int = 1) {
        val list = parse(saved.value)
        if (list.isEmpty()) return
        val id = StreamPrefs.customId(slot)
        if (StreamPrefs.customSourceHost(slot) != null) prefer(id)
        else saved.set(list.filter { it != id }.joinToString(","))
    }

    /** Mon proxy n réglé ou changé : en tête de l'ordre rangé ; retiré : enlevé. */
    fun onMyProxyChanged(slot: Int = 1) {
        val list = parse(saved.value)
        if (list.isEmpty()) return
        val id = MyProxy.id(slot)
        if (MyProxy.of(slot).configured) prefer(id)
        else saved.set(list.filter { it != id }.joinToString(","))
    }

    private fun save(list: List<String>) {
        saved.set(list.joinToString(","))
        // Première vraie source : celle que lisent la TV et la sauvegarde.
        val first = list.firstOrNull { it in Config.LIVE_SOURCES } ?: "auto"
        if (AppState.liveSource != first) AppState.updateLiveSource(first)
    }

    private fun parse(raw: String): List<String> = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Sources inconnues retirées, doublons aussi ; Ma source réglée mais
     *  jamais rangée : en tête, Mon proxy réglé mais jamais rangé : juste
     *  après elle (sinon en tête) ; chaque source oubliée juste après celle
     *  qu'elle secourt, sinon à la fin. Comme completeLiveSourceOrder (iOS).
     *  Un ordre qui contient un proxy retiré reprend l'ordre automatique (Ma
     *  source et Mon proxy gardés). */
    private fun complete(saved: List<String>): List<String> {
        val customs = StreamPrefs.customIds
        val proxies = MyProxy.configuredIds
        val kept = if (saved.any { it in Config.RETIRED_LIVE_SOURCES }) saved.filter { isPersonal(it) } else saved
        val order = mutableListOf<String>()
        for (id in kept) {
            val known = id in Config.LIVE_SOURCES || id in customs || id in proxies
            if (known && id !in order) order += id
        }
        // Réglées mais jamais rangées : les Ma source en tête, les Mon proxy
        // juste après elles (comme avant avec une seule de chaque).
        order.addAll(0, customs.filter { it !in order })
        val afterCustoms = order.takeWhile { StreamPrefs.customSlot(it) != null }.size
        order.addAll(afterCustoms, proxies.filter { it !in order })
        for (id in Config.LIVE_SOURCES) {
            if (id in order) continue
            val parent = Config.LIVE_SOURCE_BACKUP_OF[id]
            val i = if (parent != null) order.indexOf(parent) else -1
            if (i >= 0) order.add(i + 1, id) else order.add(id)
        }
        return order
    }
}
