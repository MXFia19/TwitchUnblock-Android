package com.mxfia19.twitchunblock.core

import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * Chaînes et catégories masquées : plus dans le top ni dans les catégories
 * (la recherche les trouve toujours, ce qu'on suit n'est jamais masqué).
 * Même format que le site et l'app iPhone (`at` en millisecondes), pour la
 * sauvegarde. Fil principal.
 */
object Hidden {
    data class Channel(val login: String, val name: String, val at: Long)
    data class Cat(val id: String, val name: String, val box: String, val at: Long)

    val channels = mutableStateListOf<Channel>()
    val categories = mutableStateListOf<Cat>()

    // Tags masqués (demande fb_mwpac0z4, « vtuber »), comme le site et
    // l'iPhone : un direct qui en porte un sort du top et des catégories.
    // Minuscules, sans « # », lettres et chiffres (25 au plus), 100 au plus ;
    // « hiddenTags » : section « common » de la synchro et sauvegarde.
    const val MAX_TAGS = 100
    val tags = mutableStateListOf<String>()

    fun init() {
        channels.clear()
        categories.clear()
        merge(parseJson(AppState.prefs.getString("hidden_content", null)))
        tags.clear()
        runCatching { JSONArray(AppState.prefs.getString("hidden_tags", "[]")) }
            .onFailure { Logger.warn("MASQUÉS", "Tags masqués illisibles, ignorés", it.javaClass.simpleName) }
            .getOrNull()?.let { a ->
            tags.addAll(cleanTags((0 until a.length()).map { a.optString(it) }))
        }
    }

    /** Tag nettoyé comme sur le site : minuscules, sans « # », lettres et
     *  chiffres seulement (25 au plus), sinon null. */
    fun cleanTag(s: String): String? {
        val v = s.trim().trimStart('#').lowercase()
        return if (v.isNotEmpty() && v.length <= 25 && v.all { it.isLetterOrDigit() }) v else null
    }
    fun cleanTags(list: List<String>): List<String> = list.mapNotNull { cleanTag(it) }.distinct().take(MAX_TAGS)
    /** Le direct porte-t-il un tag masqué ? Twitch les compare sans la casse. */
    fun hasHiddenTag(s: TwitchStream): Boolean = tags.isNotEmpty() && s.tags.any { it.lowercase() in tags }

    fun replaceTags(list: List<String>) {
        val clean = cleanTags(list)
        if (clean == tags.toList()) return
        Logger.trace("MASQUÉS", "Tags masqués remplacés", "${tags.size} → ${clean.size}")
        tags.clear()
        tags.addAll(clean)
        AppState.prefs.edit().putString("hidden_tags", JSONArray(clean).toString()).apply()
    }

    /** Masque les directs qui portent ce tag (appui long sur une carte). */
    fun hideTag(tag: String) {
        val t = cleanTag(tag) ?: return
        if (t in tags) return
        replaceTags(listOf(t) + tags)
        Logger.info("MASQUÉS", "Tag masqué", "#$t")
    }

    val isEmpty: Boolean get() = channels.isEmpty() && categories.isEmpty()

    fun hidesChannel(login: String) = channels.any { it.login == login.lowercase() }
    fun hidesCategory(id: String) = id.isNotEmpty() && categories.any { it.id == id }

    /** Un direct qu'on peut montrer dans le top ou une catégorie : ce qu'on
     *  suit ou épingle passe toujours (BrowseRules, comme le téléphone). */
    fun allows(s: TwitchStream, followed: Set<String> = emptySet()) = BrowseRules.shows(s, followed)

    fun hideChannel(login: String, name: String) {
        val l = login.lowercase()
        if (!Links.isValidLogin(l)) {
            Logger.warn("MASQUÉS", "Chaîne non masquée : pseudo invalide", l.take(30))
            return
        }
        Logger.info("MASQUÉS", "Chaîne masquée", l)
        channels.removeAll { it.login == l }
        channels.add(0, Channel(l, name.ifEmpty { l }.take(100), System.currentTimeMillis()))
        while (channels.size > 500) channels.removeAt(channels.lastIndex)
        save()
    }

    fun hideCategory(id: String, name: String, box: String) {
        if (id.isEmpty() || id.length > 20 || !id.all { it.isDigit() }) {
            Logger.warn("MASQUÉS", "Catégorie non masquée : identifiant invalide", name.take(60))
            return
        }
        Logger.info("MASQUÉS", "Catégorie masquée", name.take(60))
        categories.removeAll { it.id == id }
        // Masquée depuis un live (sans jaquette connue) : celle du CDN de
        // Twitch d'après son identifiant, au lieu d'une ligne sans image.
        val art = if (box.startsWith("https://")) box else "https://static-cdn.jtvnw.net/ttv-boxart/$id-285x380.jpg"
        categories.add(0, Cat(id, name.take(100), art, System.currentTimeMillis()))
        while (categories.size > 200) categories.removeAt(categories.lastIndex)
        save()
    }

    // Détaillé : la synchro et « tout démasquer » en retirent plusieurs d'un coup.
    fun unhideChannel(login: String) {
        if (channels.removeAll { it.login == login.lowercase() }) Logger.trace("MASQUÉS", "Chaîne démasquée", login.lowercase())
        save()
    }

    fun unhideCategory(id: String) {
        if (categories.removeAll { it.id == id }) Logger.trace("MASQUÉS", "Catégorie démasquée", id)
        save()
    }

    fun toJson(): JSONObject {
        val ch = JSONArray()
        channels.forEach { ch.put(JSONObject().put("login", it.login).put("name", it.name).put("at", it.at)) }
        val cats = JSONArray()
        categories.forEach { cats.put(JSONObject().put("id", it.id).put("name", it.name).put("box", it.box).put("at", it.at)) }
        return JSONObject().put("channels", ch).put("categories", cats)
    }

    /** Ajoute ceux d'une sauvegarde (le plus récent l'emporte). */
    fun merge(root: JSONObject?) {
        if (root == null) return
        fun stamp(o: JSONObject): Long = o.dbl("at")?.takeIf { it.isFinite() && it >= 0 && it < 1e14 }?.toLong() ?: 0L
        val chans = LinkedHashMap<String, Channel>()
        channels.forEach { chans[it.login] = it }
        for (e in root.arr("channels")?.objects().orEmpty()) {
            val l = e.str("login")?.lowercase() ?: continue
            if (!Links.isValidLogin(l)) continue
            val item = Channel(l, (e.str("name") ?: "").take(100).ifEmpty { l }, stamp(e))
            val old = chans[l]
            if (old != null && old.at >= item.at) continue
            chans[l] = item
        }
        val cats = LinkedHashMap<String, Cat>()
        categories.forEach { cats[it.id] = it }
        for (e in root.arr("categories")?.objects().orEmpty()) {
            val id = e.str("id") ?: continue
            if (id.isEmpty() || id.length > 20 || !id.all { it.isDigit() }) continue
            val box = e.str("box") ?: ""
            val item = Cat(id, (e.str("name") ?: "").take(100), if (box.startsWith("https://") && box.length <= 500) box else "", stamp(e))
            val old = cats[id]
            if (old != null && old.at >= item.at) continue
            cats[id] = item
        }
        val before = channels.size + categories.size
        channels.clear()
        channels.addAll(chans.values.sortedByDescending { it.at }.take(500))
        categories.clear()
        categories.addAll(cats.values.sortedByDescending { it.at }.take(200))
        Logger.trace("MASQUÉS", "Masqués fusionnés", "$before → ${channels.size + categories.size}")
        save()
    }

    private fun save() {
        AppState.prefs.edit().putString("hidden_content", toJson().toString()).apply()
    }
}
