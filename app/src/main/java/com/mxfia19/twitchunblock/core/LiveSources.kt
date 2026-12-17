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

    /** Ordre des réglages, complété (la liste du Worker peut couper une source,
     *  puis la remettre : ce qui est rangé ne change pas pour autant). */
    fun order(): List<String> = complete(chosen())

    /** Ordre rangé. Une première source choisie ailleurs depuis le dernier
     *  rangement (TV, sauvegarde importée) passe en tête ; « Automatique »
     *  remet l'ordre par défaut. */
    private fun chosen(): List<String> {
        val first = AppState.liveSource
        val list = parse(saved.value)
        if (list.isEmpty()) return if (first in Config.LIVE_SOURCES) listOf(first) else emptyList()
        if (first == "auto") return emptyList()
        if (first !in Config.LIVE_SOURCES || first == list.firstOrNull { !isPersonal(it) }) return list
        // Sources à soi (Ma source, Mon proxy) gardées devant.
        val head = list.takeWhile { isPersonal(it) }
        return head + first + list.filter { it != first && it !in head }
    }

    /** Ordre pour la sauvegarde et la synchro : tel que rangé. */
    fun toBackup(): List<String> = chosen()
        .takeIf { l -> l.size > 1 && l.any { it in Config.LIVE_SOURCES } && l.none { it in Config.RETIRED_LIVE_SOURCES } }
        ?: SourceRules.toSave(order(), Config.LIVE_SOURCES)

    /** Choix affiché sur la TV : « Automatique » tant que c'est l'ordre
     *  automatique rangé d'ailleurs, ou que la source choisie est coupée. */
    fun shownChoice(): String {
        val first = AppState.liveSource
        val untouched = saved.value.isNotEmpty() && first == SourceRules.BUILT_IN.first().id && order() == defaultOrder()
        return if (untouched || first !in Config.LIVE_SOURCES) "auto" else first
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

    /** Ordre reçu (sauvegarde, synchro) : gardé tel quel, complété à la lecture. */
    fun setOrder(list: List<String>) {
        if (list.none { it in Config.LIVE_SOURCES || isPersonal(it) }) return
        store(list.filter { SourceRules.isId(it) }.distinct().take(24))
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

    private fun save(list: List<String>) = store(SourceRules.toSave(list, Config.LIVE_SOURCES))

    private fun store(list: List<String>) {
        saved.set(list.joinToString(","))
        // Première vraie source : celle que lisent la TV et la sauvegarde.
        val first = list.firstOrNull { !isPersonal(it) } ?: "auto"
        if (AppState.liveSource != first) AppState.updateLiveSource(first)
    }

    private fun parse(raw: String): List<String> = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Ordre complet (SourceRules.complete). Ma source réglée mais jamais
     *  rangée : en tête, Mon proxy réglé mais jamais rangé : juste après elle
     *  (sinon en tête). Un ordre qui contient un proxy retiré reprend l'ordre
     *  automatique (Ma source et Mon proxy gardés). */
    private fun complete(saved: List<String>): List<String> {
        val customs = StreamPrefs.customIds
        val proxies = MyProxy.configuredIds
        val kept = if (saved.any { it in Config.RETIRED_LIVE_SOURCES }) saved.filter { isPersonal(it) } else saved
        val list = (customs.filter { it !in kept } + kept).toMutableList()
        list.addAll(list.takeWhile { StreamPrefs.customSlot(it) != null }.size, proxies.filter { it !in kept })
        return SourceRules.complete(list, Config.LIVE_SOURCES) { it in customs || it in proxies }
    }
}
