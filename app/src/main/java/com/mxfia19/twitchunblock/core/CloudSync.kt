package com.mxfia19.twitchunblock.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Historique et reprise des VODs synchronisés avec le compte Twitch, par le
 * Worker (/api/sync/get et /api/sync/post), comme l'app iPhone et le site :
 * même format, même fusion. Rien ne part sans une relecture réussie juste
 * avant (le Worker garde la liste envoyée telle quelle) ; une suppression
 * faite ici ne revient pas du serveur. Au retour dans l'app : relecture au
 * plus toutes les 30 min (date gardée entre deux lancements), sauf pour un
 * autre compte ou des changements d'ici pas encore partis.
 */
object CloudSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutex = Mutex()
    private var pending: Job? = null
    /** Relecture au retour dans l'app : 30 min d'écart au moins (quota du
     *  jour du Worker principal, partagé par tous les appareils). */
    private const val PULL_EVERY = 30 * 60_000L
    /** Date (ms) de la dernière relecture réussie, gardée entre deux lancements. */
    private const val PULLED_AT = "sync_pulled_at"

    /** Dernier échange réussi (ms), null : jamais. */
    var lastSync by mutableStateOf<Long?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    val enabled: Boolean get() = Features.cloudSync.value && AppState.token != null && AppState.user != null

    /** Envoi groupé quelques secondes après un changement. */
    fun scheduleSoon() {
        if (!enabled) return
        pending?.cancel()
        pending = scope.launch {
            delay(5_000)
            sync()
        }
    }

    /** Retour dans l'app, connexion : échange si la dernière relecture date
     *  de plus de 30 min, ou si quelque chose d'ici n'est pas encore parti
     *  (autre compte compris). `force` : réglage rallumé, tout de suite. */
    fun syncNow(force: Boolean = false) {
        // Réglages synchronisés (SettingsSync) : relus au même rythme.
        SettingsSync.refreshIfStale()
        if (!enabled) return
        if (!force && !pullDue() && !unsent()) {
            Logger.trace("SYNC", "Relecture de l'historique pas encore due", "30 min d'écart")
            return
        }
        scope.launch { sync() }
    }

    private fun pullDue(): Boolean {
        val since = System.currentTimeMillis() - AppState.prefs.getLong(PULLED_AT, 0L)
        // Horloge reculée (date dans le futur) : relue aussi.
        return since !in 0..PULL_EVERY
    }

    /** Quelque chose d'ici n'est pas sur le serveur (envoi pas parti avant la
     *  fermeture de l'app), ou pas de base pour ce compte et ce Worker. */
    private fun unsent(): Boolean {
        val user = AppState.user ?: return false
        val base = loadBase(user.id, CustomWorker.base) ?: return true
        if (pendingResets(user.id).isNotEmpty()) return true
        val items = History.items.toList()
        if (items.size != base.history.size ||
            items.any { h -> base.history[h.key]?.let { abs(it - h.addedAt) > 1 } ?: true }) return true
        val vodIds = items.filter { it.type == "vod" }.map { it.term }.toHashSet()
        return AppState.vodPositions().any { (id, ms) -> id in vodIds && Math.round(ms / 1000.0).toDouble() > (base.progress[id] ?: 0.0) }
    }

    /** Relecture, fusion, puis envoi si le serveur n'a pas déjà tout. */
    suspend fun sync(push: Boolean = true): Boolean = mutex.withLock {
        val user = AppState.user ?: return@withLock false
        val token = AppState.token ?: return@withLock false
        if (!Features.cloudSync.value) return@withLock false
        exchange(user, token, push, null)
    }

    /** Données d'ici prises au moment de la déconnexion (dernier envoi). */
    private class Snapshot(val history: List<HistoryItem>, val progress: Map<String, Double>, val base: Base?)

    /** Ce que le serveur avait au dernier échange : dates des éléments,
     *  positions, et génération des VODs effacées (WEB-2). */
    private class Base(val history: Map<String, Double>, val progress: Map<String, Double>, val gens: Map<String, Int>)

    /** « Retirer de la liste » (Continuer à regarder) : la position est aussi
     *  effacée sur le compte au prochain envoi. Sans ça, le Worker gardait la
     *  plus avancée, et un autre appareil la renvoyait (WEB-2). */
    fun queueReset(vodId: String) {
        val user = AppState.user?.id ?: return
        if (!enabled) return
        val ids = pendingResets(user).toMutableList()
        if (vodId !in ids) ids.add(vodId)
        Logger.trace("SYNC", "Reprise à effacer sur le compte", vodId)
        savePendingResets(user, ids.takeLast(50))
        scheduleSoon()
    }

    /** Effacements demandés ici pas encore partis, au nom du compte. */
    private fun pendingResets(userId: String): List<String> {
        val o = parseJson(AppState.prefs.getString("sync_resets", null)) ?: return emptyList()
        if (o.str("user") != userId) return emptyList()
        val arr = o.optJSONArray("ids") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotEmpty() } }
    }

    private fun savePendingResets(userId: String, ids: List<String>) {
        val e = AppState.prefs.edit()
        if (ids.isEmpty()) e.remove("sync_resets")
        else e.putString("sync_resets", JSONObject().put("user", userId).put("ids", JSONArray(ids)).toString())
        e.apply()
    }

    /** Déconnexion (Auth.logout) : ce qui attendait part sur le compte qui
     *  s'en va, avec son jeton et les données d'ici prises maintenant ; rien
     *  de son serveur n'entre plus ici. Comme finalCloudFlush sur iOS. */
    fun finalFlush(): Job? {
        if (!enabled) return null
        val user = AppState.user ?: return null
        val token = AppState.token ?: return null
        pending?.cancel()
        Logger.info("SYNC", "Dernier envoi de l'historique avant déconnexion", "${History.items.size} élément(s)")
        val snapshot = Snapshot(History.items.toList(), AppState.vodPositions().mapValues { it.value / 1000.0 },
                                loadBase(user.id, CustomWorker.base))
        return scope.launch { mutex.withLock { exchange(user, token, true, snapshot) } }
    }

    /** Un échange. `snapshot` : dernier envoi d'un compte déconnecté, qui ne
     *  change rien ici. */
    private suspend fun exchange(user: TwitchUser, token: String, push: Boolean, snapshot: Snapshot?): Boolean {
        val live = snapshot == null
        val headers = mapOf("Authorization" to "Bearer $token")
        // Worker de la synchro : le personnel avec « Tout passer par ce Worker ».
        val api = CustomWorker.base
        val r = Http.get("$api/api/sync/get?userId=${user.id}", headers, timeout = 15)
        val json = if (r != null && r.code == 200) parseJson(r.body) else null
        if (json == null) {
            Logger.warn("SYNC", "Relecture impossible", r?.code?.let { "HTTP $it" } ?: "réseau")
            if (live) failed = true
            return false
        }
        if (live && AppState.user?.id != user.id) {
            Logger.info("SYNC", "Compte changé pendant la relecture, échange abandonné")
            return false
        }
        if (live) AppState.prefs.edit().putLong(PULLED_AT, System.currentTimeMillis()).apply()
        val remoteHistory = json.arr("history")?.objects().orEmpty().mapNotNull { HistoryItem.from(it) }
        val remoteProgress = HashMap<String, Double>()
        json.obj("progress")?.let { p ->
            val keys = p.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val v = (p.opt(id) as? Number)?.toDouble() ?: continue
                if (v.isFinite() && v > 0) remoteProgress[id] = minOf(v, 7 * 24 * 3600.0)
            }
        }
        // Génération des VODs effacées (WEB-2) ; absente d'un Worker d'avant.
        val remoteGens = HashMap<String, Int>()
        json.obj("gens")?.let { g ->
            val keys = g.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val n = (g.opt(id) as? Number)?.toInt() ?: continue
                if (n > 0) remoteGens[id] = n
            }
        }
        val base = if (snapshot != null) snapshot.base else loadBase(user.id, api)
        val merged = mergeHistory(snapshot?.history ?: History.items.toList(), remoteHistory, base?.history)
        val localProgress = HashMap(snapshot?.progress ?: AppState.vodPositions().mapValues { it.value / 1000.0 })
        // Effacée sur un autre appareil (génération plus haute que celle de la
        // base) : la position d'ici date d'avant, celle du serveur la remplace
        // — même plus basse, ou aucune. Sauf un effacement d'ici pas encore
        // parti : la position d'avant du serveur ne revient pas.
        val pending: Set<String> = if (live) pendingResets(user.id).toHashSet() else emptySet()
        val gens = HashMap(base?.gens ?: emptyMap())
        for ((id, g) in remoteGens) {
            if (g <= (gens[id] ?: 0)) continue
            gens[id] = g
            if (id in pending) continue
            val r = remoteProgress[id]
            if (r != null) localProgress[id] = r else localProgress.remove(id)
        }
        val progress = mergeProgress(localProgress, remoteProgress.filterKeys { it !in pending }, base?.progress)
        Logger.trace("SYNC", "Relecture de l'historique", "serveur ${remoteHistory.size} élément(s), ${remoteProgress.size} reprise(s) · " +
            "fusion ${merged.size} · effacements en attente ${pending.size} · " + (if (base == null) "sans base" else "avec base"))

        val revision = History.revision
        if (live) {
            val known = History.items.map { it.key }.toHashSet()
            History.replace(merged)
            AppState.replaceVodPositions(progress.mapValues { (it.value * 1000).toLong() })
            saveBase(user.id, remoteHistory, remoteProgress, gens, api)
            val added = merged.count { it.key !in known }
            if (added > 0) Logger.info("SYNC", "Historique relu", "+$added")
        }

        val vodIds = merged.filter { it.type == "vod" }.map { it.term }.toHashSet()
        val sent = progress.filter { it.key in vodIds && it.value.isFinite() }.mapValues { Math.round(it.value).toDouble() }
        // Date et infos aussi : revoir un élément (addedAt plus récent) ne
        // partait pas, et l'ordre restait l'ancien sur les autres appareils.
        val remoteByKey = remoteHistory.associateBy { it.key }
        val changed = merged.map { it.key }.toSet() != remoteHistory.map { it.key }.toSet() ||
            merged.any { m ->
                val r = remoteByKey[m.key]
                r == null || r.addedAt != m.addedAt || r.display != m.display || r.thumb != m.thumb
            } ||
            sent.any { it.value > (remoteProgress[it.key] ?: 0.0) } ||
            pending.isNotEmpty()
        if (!push || !changed) {
            Logger.trace("SYNC", if (changed) "Envoi non demandé" else "Rien à envoyer, le serveur a tout")
            if (live) {
                lastSync = System.currentTimeMillis()
                failed = false
            }
            return true
        }
        val hist = JSONArray()
        merged.forEach { hist.put(it.toJson()) }
        val prog = JSONObject()
        sent.forEach { (id, t) -> prog.put(id, t) }
        // Générations connues (même vides : le Worker sait alors que l'app les
        // suit) et VODs effacées ici (WEB-2).
        val resets = pending.toList()
        val gensJson = JSONObject()
        gens.forEach { (id, g) -> gensJson.put(id, g) }
        val data = JSONObject().put("history", hist).put("progress", prog).put("gens", gensJson)
        if (resets.isNotEmpty()) data.put("reset", JSONArray(resets))
        val body = JSONObject().put("userId", user.id).put("data", data)
        val post = Http.postJson("$api/api/sync/post", body.toString(), headers, timeout = 20)
        if (post == null || post.code !in 200..299) {
            Logger.warn("SYNC", "Envoi refusé", post?.code?.let { "HTTP $it" } ?: "réseau")
            if (live) failed = true
            return false
        }
        // Le serveur a maintenant cette liste ; la progression, il garde la plus avancée.
        val nextProgress = HashMap(remoteProgress)
        sent.forEach { (id, t) -> nextProgress[id] = maxOf(nextProgress[id] ?: 0.0, t) }
        // VODs effacées par cet envoi : plus de position au serveur, et leur
        // nouvelle génération. Celle d'une VOD effacée ailleurs attend la
        // relecture, qui remplace d'abord la position d'ici (sinon elle
        // repartirait comme neuve).
        if (resets.isNotEmpty()) {
            val got = parseJson(post.body)?.obj("gens")
            for (id in resets) {
                nextProgress.remove(id)
                val g = (got?.opt(id) as? Number)?.toInt() ?: continue
                if (g > (gens[id] ?: 0)) gens[id] = g
            }
            // Compte changé pendant l'envoi : ce qui attend est au nouveau.
            if (AppState.user?.id == user.id) savePendingResets(user.id, pendingResets(user.id).filter { it !in resets })
            Logger.info("SYNC", "Reprises effacées sur le compte", "${resets.size}")
        }
        Logger.success("SYNC", "Historique envoyé", "${merged.size} éléments")
        if (!live) {
            // Toujours déconnecté : sa base suit ce dernier envoi (reprise s'il revient).
            if (AppState.token == null && parseJson(AppState.prefs.getString("sync_base", null))?.str("user") == user.id) {
                saveBase(user.id, merged, nextProgress, gens, api)
            }
            return true
        }
        // Compte changé pendant l'envoi : la base et l'état affichés sont au nouveau.
        if (AppState.user?.id != user.id) {
            Logger.info("SYNC", "Compte changé pendant l'envoi", "rien de l'ancien n'est gardé ici")
            return true
        }
        saveBase(user.id, merged, nextProgress, gens, api)
        if (History.revision != revision) scheduleSoon()
        lastSync = System.currentTimeMillis()
        failed = false
        return true
    }

    /**
     * Fusion de l'historique d'ici et du serveur. Tout ce qui est ici reste ;
     * ce qui manque ici mais que la base connaissait (sans ajout là-bas
     * depuis) a été supprimé ici et ne revient pas. Sans base : union.
     */
    private fun mergeHistory(local: List<HistoryItem>, remote: List<HistoryItem>, base: Map<String, Double>?): List<HistoryItem> {
        val out = LinkedHashMap<String, HistoryItem>()
        local.forEach { out[it.key] = it }
        for (r in remote) {
            val l = out[r.key]
            if (l != null) {
                out[r.key] = if (r.addedAt > l.addedAt) r.filled(l) else l.filled(r)
                continue
            }
            val b = base?.get(r.key)
            if (b != null && r.addedAt <= b + 1) continue
            out[r.key] = r
        }
        return out.values.sortedByDescending { it.addedAt }.take(50)
    }

    private fun mergeProgress(local: Map<String, Double>, remote: Map<String, Double>, base: Map<String, Double>?): Map<String, Double> {
        val out = HashMap(local)
        for ((id, r) in remote) {
            val l = local[id]
            val b = base?.get(id)
            if (l != null) {
                out[id] = if (b != null && abs(r - b) < 1 && abs(l - b) >= 1 && l >= 30) l else maxOf(l, r)
            } else if (b == null || abs(r - b) >= 1) {
                out[id] = r
            }
        }
        return out
    }

    /** Ce que le serveur avait au dernier échange de ce compte : dates des
     *  éléments, progression. Celle d'un autre Worker ne vaut rien ici (sans
     *  « worker » : le principal, seul utilisé avant) : réunion simple. */
    private fun loadBase(userId: String, api: String): Base? {
        val o = parseJson(AppState.prefs.getString("sync_base", null)) ?: return null
        if (o.str("user") != userId) return null
        if ((o.str("worker") ?: Config.API_URL) != api) {
            Logger.trace("SYNC", "Base de la synchro d'un autre Worker, ignorée", "réunion simple")
            return null
        }
        fun map(name: String): Map<String, Double> {
            val m = HashMap<String, Double>()
            val obj = o.obj(name) ?: return m
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                (obj.opt(k) as? Number)?.let { m[k] = it.toDouble() }
            }
            return m
        }
        return Base(map("history"), map("progress"), map("gens").mapValues { it.value.toInt() })
    }

    private fun saveBase(userId: String, history: List<HistoryItem>, progress: Map<String, Double>,
                         gens: Map<String, Int>, api: String) {
        val h = JSONObject()
        history.forEach { h.put(it.key, it.addedAt) }
        val p = JSONObject()
        progress.forEach { (k, v) -> p.put(k, v) }
        val g = JSONObject()
        gens.forEach { (k, v) -> g.put(k, v) }
        AppState.prefs.edit().putString("sync_base", JSONObject().put("user", userId).put("worker", api)
            .put("history", h).put("progress", p).put("gens", g).toString()).apply()
    }

    /** « Reprendre les VODs » rallumé : la base oublie les positions, pour
     *  que celles du compte reviennent au prochain échange (sinon prises
     *  pour des suppressions faites ici). */
    fun forgetProgressBase() {
        val o = parseJson(AppState.prefs.getString("sync_base", null)) ?: return
        o.put("progress", JSONObject())
        AppState.prefs.edit().putString("sync_base", o.toString()).apply()
    }
}
