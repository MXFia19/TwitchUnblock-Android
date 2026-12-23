package com.mxfia19.twitchunblock.points

import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Features
import com.mxfia19.twitchunblock.core.Gql
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.arr
import com.mxfia19.twitchunblock.core.bool
import com.mxfia19.twitchunblock.core.int
import com.mxfia19.twitchunblock.core.obj
import com.mxfia19.twitchunblock.core.objects
import com.mxfia19.twitchunblock.core.str
import com.mxfia19.twitchunblock.web.WebGql
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ChannelReward(
    val id: String,
    val title: String,
    val cost: Int,
    val isEnabled: Boolean,
    val isInStock: Boolean,
    val isPaused: Boolean,
    val isUserInputRequired: Boolean,
    val prompt: String?,
    val backgroundColor: String,
    val imageUrl: String?,
    /** Récompense automatique de Twitch (null : récompense de la chaîne). */
    val auto: AutoReward? = null,
) {
    val canRedeem: Boolean get() = isEnabled && isInStock && !isPaused
    /** Nom affiché : celui de la chaîne, ou le nôtre (traduit) pour une
     *  récompense automatique. */
    val displayTitle: String get() = auto?.let { AppState.t(it.titleKey) } ?: title
}

/** Récompenses automatiques de Twitch gardées : un message envoyé avec des
 *  points, par sa propre mutation (erreur SendCopoMessageError). */
enum class AutoReward(val type: String, val mutation: String, val titleKey: String, val subKey: String) {
    /** « Highlight My Message » : le message arrive surligné dans le chat. */
    HIGHLIGHT("SEND_HIGHLIGHTED_MESSAGE", "sendHighlightedChatMessage", "points_auto_highlight", "points_auto_highlight_sub"),
    /** « Send a Message in Sub-Only Mode » : un message malgré le mode abonnés. */
    SUB_MODE("SINGLE_MESSAGE_BYPASS_SUB_MODE", "sendChatMessageThroughSubscriberMode", "points_auto_submode", "points_auto_submode_sub");

    companion object {
        /** Longueur d'un message, en points de code. */
        const val MAX_MESSAGE = 500

        fun of(type: String?): AutoReward? = AutoReward.entries.firstOrNull { it.type == type }

        /** Message tel qu'il part : une ligne (espaces et retours à la ligne
         *  repliés en un espace, caractères de contrôle retirés), bords coupés,
         *  500 points de code au plus (un emoji n'est jamais coupé en deux). */
        fun message(input: String): String {
            val out = StringBuilder()
            var count = 0
            var space = false
            var i = 0
            while (i < input.length) {
                val cp = input.codePointAt(i)
                i += Character.charCount(cp)
                if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                    space = out.isNotEmpty()
                    continue
                }
                if (Character.isISOControl(cp)) continue
                if (space) {
                    if (count + 2 > MAX_MESSAGE) break
                    out.append(' ')
                    count++
                    space = false
                }
                if (count >= MAX_MESSAGE) break
                out.appendCodePoint(cp)
                count++
            }
            return out.toString()
        }
    }
}

/**
 * Points de chaîne d'un direct : récompenses (publiques), solde et coffres
 * (session web), présence « minute-watched » pour gagner des points en
 * regardant, coffres réclamés tout seuls, rachats. Comme
 * ChannelPointsService (iOS). `scope` : fil principal.
 */
class ChannelPoints(private val scope: CoroutineScope) {
    var balance by mutableStateOf(0)
        private set
    /** Solde lu au moins une fois pour ce compte et cette chaîne. */
    var balanceKnown by mutableStateOf(false)
        private set
    var rewards by mutableStateOf<List<ChannelReward>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var pendingClaimId by mutableStateOf<String?>(null)
        private set
    /** Dernier gain (+N), affiché un moment. */
    var lastGain by mutableStateOf(0)
        private set
    /** Session web absente ou refusée : connexion nécessaire pour le solde. */
    var needsWebLogin by mutableStateOf(false)
        private set
    var redeeming by mutableStateOf<String?>(null)
        private set
    /** Réclamation du coffre en cours (bouton ou automatique) : le bouton
     *  montre une roue et ne répond plus jusqu'au résultat. */
    var claiming by mutableStateOf(false)
        private set
    /** Compte abonné à la chaîne (session web) : lu seulement quand la chaîne
     *  propose le message en mode abonnés ; null tant qu'on ne sait pas. */
    var subscribed by mutableStateOf<Boolean?>(null)
        private set

    private var channelLogin = ""
    private var channelId = ""
    private var token = ""
    private var viewerId = ""
    private val jobs = mutableListOf<Job>()
    private val failedClaims = HashSet<String>()
    private val claimAttempts = HashMap<String, Int>()
    private var generation = 0
    /** Dernières erreurs GQL notées par auth() (pas une ligne par sondage). */
    private var lastAuthError: String? = null

    fun load(login: String, id: String) {
        stop()
        val gen = generation
        channelLogin = login.lowercase()
        channelId = id
        token = WebSession.token ?: ""
        needsWebLogin = false
        // Rien de la chaîne précédente (raid) : ni son solde (pari, gains), ni
        // son coffre (réclamé sinon avec l'identifiant de la nouvelle).
        balance = 0
        balanceKnown = false
        pendingClaimId = null
        lastGain = 0
        subscribed = null
        loading = true
        error = null
        jobs += scope.launch {
            rewards = fetchRewards().sortedBy { it.cost }
            if (token.isEmpty() || WebSession.expired) {
                Logger.info("POINTS", "Solde sans session web", "$channelLogin · " + if (token.isEmpty()) "pas de session" else "session expirée")
                needsWebLogin = true
                loading = false
                return@launch
            }
            val b = fetchBalance(quiet = false)
            if (b != null) {
                balance = b.first
                balanceKnown = true
                pendingClaimId = b.second?.takeIf { it !in failedClaims }
            }
            // Message en mode abonnés : jamais pour un abonné (ses points
            // seraient perdus), même quand le chat ne le dit pas encore.
            if (rewards.any { it.auto == AutoReward.SUB_MODE }) fetchSubscribed()?.let { if (gen == generation) subscribed = it }
            loading = false
            if (gen != generation) return@launch
            if (needsWebLogin) return@launch
            Logger.success("POINTS", "Points chargés", "$channelLogin · ${format(balance)} pts · ${rewards.size} récompenses")
            jobs += scope.launch { loop(90_000) { refreshBalance() } }
            jobs += scope.launch { loop(30_000) { checkForBonus() } }
            jobs += scope.launch { presence(gen) }
            if (Features.autoClaimChest.value && pendingClaimId != null) {
                delay(2_000)
                claimBonus()
            }
        }
    }

    fun stop() {
        generation++
        if (jobs.isNotEmpty() && channelLogin.isNotEmpty()) Logger.debug("POINTS", "Suivi des points arrêté", channelLogin)
        jobs.forEach { it.cancel() }
        jobs.clear()
        if (channelLogin.isNotEmpty()) PointsTracker.end(channelLogin)
    }

    private suspend fun loop(every: Long, work: suspend () -> Unit) {
        while (scope.isActive) {
            delay(every)
            work()
        }
    }

    // ── Solde et coffres ──
    private suspend fun refreshBalance() {
        val b = fetchBalance(quiet = true) ?: return
        val delta = b.first - balance
        if (!balanceKnown) {
            // Première lecture réussie (celle de l'ouverture avait échoué) : le
            // solde posé tel quel, pas compté comme un gain (« +250 000 »).
            Logger.info("POINTS", "Solde lu après un échec", "$channelLogin · ${format(b.first)} pts")
            balance = b.first
            balanceKnown = true
        } else if (delta > 0) {
            Logger.success("POINTS", "Points gagnés", "+$delta · total ${format(b.first)}")
            PointsTracker.addGain(delta, channelLogin)
            balance = b.first
            showGain(delta)
        } else if (delta < 0) {
            balance = b.first
        }
        if (b.second == null && pendingClaimId != null) {
            Logger.info("POINTS", "Coffre plus disponible", channelLogin)
            pendingClaimId = null
        }
        val cid = b.second
        if (pendingClaimId == null && cid != null && cid !in failedClaims) {
            pendingClaimId = cid
            Logger.success("POINTS", "Coffre disponible", channelLogin)
            if (Features.autoClaimChest.value) claimBonus()
        }
    }

    private suspend fun checkForBonus() {
        val pending = pendingClaimId
        if (pending != null) {
            if (Features.autoClaimChest.value && claimAttempts[pending] != null) claimBonus()
            return
        }
        val q = "{ channel(name: \"${Gql.str(channelLogin)}\") { self { communityPoints { availableClaim { id } } } } }"
        val cid = auth(q)?.obj("channel")?.obj("self")?.obj("communityPoints")?.obj("availableClaim")?.str("id") ?: return
        if (cid in failedClaims) return
        pendingClaimId = cid
        Logger.success("POINTS", "Coffre disponible", channelLogin)
        if (Features.autoClaimChest.value) claimBonus()
    }

    /** Une réclamation à la fois ; true si Twitch l'a accordée. */
    suspend fun claimBonus(): Boolean {
        val claimId = pendingClaimId ?: return false
        if (claiming || token.isEmpty()) return false
        claiming = true
        try {
            val body = WebGql.persisted("ClaimCommunityPoints",
                JSONObject().put("input", JSONObject().put("channelID", channelId).put("claimID", claimId)), CLAIM_HASH)
            val claim = WebGql.mutation(body, token, "claimBonus")?.obj("data")?.obj("claimCommunityPoints")
            if (claim == null) {
                // Échec passager : le coffre reste réclamable, abandon au 4e essai.
                val n = (claimAttempts[claimId] ?: 0) + 1
                claimAttempts[claimId] = n
                Logger.warn("POINTS", "Réclamation du coffre échouée", "essai $n/4")
                if (n >= 4) {
                    failedClaims += claimId
                    pendingClaimId = null
                }
                return false
            }
            claim.obj("error")?.str("code")?.let { code ->
                Logger.warn("POINTS", "Réclamation refusée", code)
                failedClaims += claimId
                pendingClaimId = null
                return false
            }
            pendingClaimId = null
            PointsTracker.addChest(channelLogin)
            val pts = claim.int("currentPoints")
            if (pts != null && !balanceKnown) {
                // Solde encore inconnu : posé tel quel, sans gain du coffre compté.
                Logger.success("POINTS", "Coffre réclamé")
                balance = pts
                balanceKnown = true
            } else if (pts != null) {
                val gained = pts - balance
                Logger.success("POINTS", "Coffre réclamé", "+$gained")
                PointsTracker.addGain(gained, channelLogin)
                balance = pts
                balanceKnown = true
                showGain(gained)
            } else {
                Logger.success("POINTS", "Coffre réclamé")
                refreshBalance()
            }
            return true
        } finally {
            claiming = false
        }
    }

    private fun showGain(delta: Int) {
        lastGain = delta
        scope.launch {
            delay(3_000)
            if (lastGain == delta) lastGain = 0
        }
    }

    // ── Rachat ──
    suspend fun redeem(reward: ChannelReward, input: String?): Boolean {
        if (redeeming != null) return false
        if (!balanceKnown) {
            Logger.info("POINTS", "Rachat impossible", if (needsWebLogin) "session web nécessaire" else "solde inconnu")
            error = AppState.t(if (needsWebLogin) "points_connect_title" else "points_network_error")
            return false
        }
        if (balance < reward.cost) {
            Logger.info("POINTS", "Rachat impossible", "solde insuffisant · ${reward.cost - balance} pts manquants")
            val missing = reward.cost - balance
            error = "${AppState.t("points_missing")} ${format(missing)} ${AppState.tn("points_unit", missing)}"
            return false
        }
        reward.auto?.let { auto ->
            redeeming = reward.id
            try {
                return sendMessage(reward, auto, input.orEmpty())
            } finally {
                redeeming = null
            }
        }
        redeeming = reward.id
        try {
            // Anti-triche : coût, titre et invite identiques à la récompense.
            val promptText = if (reward.isUserInputRequired) input ?: "" else reward.prompt ?: ""
            val promptField = if (promptText.isEmpty()) "prompt: null" else "prompt: ${JSONObject.quote(promptText)}"
            val mutation = "mutation { redeemCommunityPointsCustomReward(input: { channelID: \"${Gql.str(channelId)}\", " +
                "cost: ${reward.cost}, $promptField, rewardID: \"${Gql.str(reward.id)}\", " +
                "title: ${JSONObject.quote(reward.title)}, transactionID: \"${UUID.randomUUID()}\" }) " +
                "{ redemption { id } error { code } } }"
            val result = WebGql.mutation(WebGql.written(mutation), token, "redeem")
                ?.obj("data")?.obj("redeemCommunityPointsCustomReward")
            if (result == null) {
                Logger.warn("POINTS", "Rachat sans réponse", reward.title)
                error = AppState.t("points_network_error")
                return false
            }
            result.obj("error")?.str("code")?.let { code ->
                Logger.warn("POINTS", "Rachat refusé", code)
                error = redeemError(code)
                return false
            }
            balance = maxOf(0, balance - reward.cost)
            error = null
            Logger.success("POINTS", "Rachat confirmé", reward.title)
            return true
        } finally {
            redeeming = null
        }
    }

    /** Récompense automatique : le message part par sa mutation, au prix lu
     *  (un autre prix : refusée par Twitch), avec le jeton d'intégrité. Il
     *  revient ensuite tout seul dans le chat par l'IRC (msg-id
     *  highlighted-message ou skip-subs-mode-message). */
    private suspend fun sendMessage(reward: ChannelReward, auto: AutoReward, input: String): Boolean {
        val message = AutoReward.message(input)
        if (message.isEmpty()) return false
        if (auto == AutoReward.SUB_MODE && subscribed == true) {
            Logger.info("POINTS", "Message en mode abonnés pas envoyé", "compte abonné")
            error = AppState.t("err_reward_not_found")
            return false
        }
        val mutation = "mutation { ${auto.mutation}(input: { channelID: \"${Gql.str(channelId)}\", " +
            "cost: ${reward.cost}, message: \"${Gql.str(message)}\", transactionID: \"${UUID.randomUUID()}\" }) " +
            "{ error { code } } }"
        val result = WebGql.mutation(WebGql.written(mutation), token, "redeem")?.obj("data")?.obj(auto.mutation)
        if (result == null) {
            Logger.warn("POINTS", "Message sans réponse", auto.type)
            error = AppState.t("points_network_error")
            return false
        }
        result.obj("error")?.str("code")?.let { code ->
            Logger.warn("POINTS", "Message refusé", "${auto.type} · $code")
            error = messageError(code)
            return false
        }
        balance = maxOf(0, balance - reward.cost)
        error = null
        Logger.success("POINTS", "Message envoyé avec des points",
                       "${auto.type} · ${message.codePointCount(0, message.length)} caractères · ${reward.cost} pts")
        return true
    }

    /** Pari placé ailleurs (prédiction) : le solde suit tout de suite. */
    fun spend(points: Int) {
        balance = maxOf(0, balance - points)
    }

    // ── Présence minute-watched ──
    // Twitch ne crédite les points passifs et ne crée les coffres que pour
    // un spectateur : un événement « minute-watched » par minute, comme le
    // site.
    private suspend fun presence(gen: Int) {
        val (bcast, spade, viewer) = coroutineScope {
            val b = async { fetchBroadcastId() }
            val s = async { resolveSpadeUrl() }
            val v = async { if (viewerId.isEmpty()) fetchViewerId() else viewerId }
            Triple(b.await(), s.await(), v.await())
        }
        if (gen != generation) return
        if (bcast == null || spade == null || viewer == null || viewer.isEmpty()) {
            Logger.warn("POINTS", "Présence désactivée",
                        "diffusion ${bcast != null} · spade ${spade != null} · compte ${viewer != null}")
            return
        }
        viewerId = viewer
        Logger.success("POINTS", "Présence active", "minute-watched toutes les 60 s")
        PointsTracker.begin(channelLogin)
        var broadcast: String = bcast
        var minutes = 0
        while (scope.isActive && gen == generation) {
            val accepted = sendMinuteWatched(spade, broadcast)
            minutes++
            delay(60_000)
            // broadcast_id relu toutes les 10 min, et après une minute refusée :
            // un direct coupé puis relancé (chat resté ouvert) en a un nouveau,
            // et les minutes partaient avec l'ancien (ni points ni coffres).
            if (gen == generation && (!accepted || minutes % 10 == 0)) fetchBroadcastId()?.let {
                if (it != broadcast) Logger.info("POINTS", "Nouvelle diffusion", "$channelLogin · minutes envoyées avec son broadcast_id")
                broadcast = it
            }
        }
    }

    /** false si Twitch a refusé la minute (true : comptée, ou pas partie du tout). */
    private suspend fun sendMinuteWatched(spade: String, broadcastId: String): Boolean {
        val uid = viewerId.toLongOrNull() ?: return true
        val payload = JSONArray().put(JSONObject()
            .put("event", "minute-watched")
            .put("properties", JSONObject()
                .put("channel_id", channelId)
                .put("broadcast_id", broadcastId)
                .put("channel", channelLogin)
                .put("user_id", uid)
                .put("player", "site")
                .put("live", true)))
        val b64 = Base64.encodeToString(payload.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        // En direct, ou par le Worker quand un bloqueur coupe l'adresse (Spade).
        val login = channelLogin
        val sent = Spade.send(spade, b64) ?: return true
        if (sent.first in 200..299) {
            Logger.trace("POINTS", "Minute regardée comptée", login + if (sent.second) " · par le Worker" else "")
            PointsTracker.addMinute(login)
            return true
        }
        Logger.debug("POINTS", "minute-watched non compté", "HTTP ${sent.first}" + if (sent.second) " · par le Worker" else "")
        return false
    }

    private suspend fun fetchViewerId(): String? = auth("{ currentUser { id } }")?.obj("currentUser")?.str("id")

    private suspend fun fetchBroadcastId(): String? =
        Gql.raw("{ user(login: \"${Gql.str(channelLogin)}\") { stream { id } } }")?.obj("data")?.obj("user")?.obj("stream")?.str("id")

    /** Adresse « spade » (statistiques de Twitch), lue dans la page de la chaîne. */
    private suspend fun resolveSpadeUrl(): String? {
        val headers = mapOf("User-Agent" to WebSession.UA)
        val html = Http.get("https://www.twitch.tv/$channelLogin", headers, timeout = 15)?.body ?: return null
        val spadeRe = Regex("\"spade_url\"\\s*:\\s*\"(https:[^\"]+)\"")
        spadeRe.find(html)?.groupValues?.get(1)?.let { return it.replace("\\/", "/") }
        val settings = Regex("(https://[^\"']+?/config/settings\\.[A-Za-z0-9]+\\.js)").find(html)?.groupValues?.get(1)
        if (settings == null) {
            Logger.debug("POINTS", "Adresse spade introuvable", "ni spade_url ni fichier de réglages dans la page de la chaîne")
            return null
        }
        val js = Http.get(settings, headers, timeout = 15)?.body ?: return null
        val found = spadeRe.find(js)?.groupValues?.get(1)?.replace("\\/", "/")
        if (found == null) Logger.debug("POINTS", "Adresse spade introuvable", "fichier de réglages sans spade_url")
        return found
    }

    // ── Lectures ──
    private suspend fun fetchRewards(): List<ChannelReward> {
        val q = "{ channel(name: \"${Gql.str(channelLogin)}\") { communityPointsSettings { isEnabled customRewards { " +
            "id title cost isEnabled isPaused isInStock isUserInputRequired prompt backgroundColor " +
            "image { url2x } defaultImage { url2x } } " +
            "automaticRewards { id type cost defaultCost isEnabled isHiddenForSubs backgroundColor defaultBackgroundColor " +
            "image { url2x } defaultImage { url2x } } } } }"
        val json = Gql.raw(q)
        val settings = json?.obj("data")?.obj("channel")?.obj("communityPointsSettings")
        if (settings == null) {
            if (json?.has("errors") == true) Logger.warn("POINTS", "Récompenses refusées", "${Gql.errorSummary(json)} · $channelLogin")
            return emptyList()
        }
        if (json?.has("errors") == true) Logger.debug("POINTS", "Récompenses lues avec des erreurs", "${Gql.errorSummary(json)} · $channelLogin")
        if (settings.bool("isEnabled") != true) return emptyList()
        return customRewards(settings) + automaticRewards(settings)
    }

    /** Récompenses automatiques allumées : message mis en évidence et message
     *  en mode abonnés (les autres types ne sont pas gardés). Prix null : celui
     *  de Twitch par défaut (la chaîne ne l'a pas changé). */
    private fun automaticRewards(settings: JSONObject): List<ChannelReward> =
        settings.arr("automaticRewards")?.objects().orEmpty().mapNotNull { r ->
            val auto = AutoReward.of(r.str("type")) ?: return@mapNotNull null
            if (r.bool("isEnabled") != true) return@mapNotNull null
            val id = r.str("id") ?: return@mapNotNull null
            val cost = (r.int("cost") ?: r.int("defaultCost"))?.takeIf { it > 0 } ?: return@mapNotNull null
            val color = r.str("backgroundColor")?.takeIf { it.isNotBlank() } ?: r.str("defaultBackgroundColor")
            ChannelReward(
                id, auto.type, cost,
                isEnabled = true, isInStock = true, isPaused = false,
                isUserInputRequired = true, prompt = null,
                backgroundColor = (color ?: "9147FF").trimStart('#'),
                imageUrl = r.obj("image")?.str("url2x") ?: r.obj("defaultImage")?.str("url2x"),
                auto = auto,
            )
        }.distinctBy { it.auto }

    private fun customRewards(settings: JSONObject): List<ChannelReward> =
        settings.arr("customRewards")?.objects().orEmpty().mapNotNull { r ->
            val id = r.str("id") ?: return@mapNotNull null
            val title = r.str("title") ?: return@mapNotNull null
            val cost = r.int("cost") ?: return@mapNotNull null
            ChannelReward(
                id, title, cost,
                isEnabled = r.bool("isEnabled") ?: false,
                isInStock = r.bool("isInStock") ?: true,
                isPaused = r.bool("isPaused") ?: false,
                isUserInputRequired = r.bool("isUserInputRequired") ?: false,
                prompt = r.str("prompt"),
                backgroundColor = (r.str("backgroundColor") ?: "9147FF").trimStart('#'),
                imageUrl = r.obj("image")?.str("url2x") ?: r.obj("defaultImage")?.str("url2x"),
            )
        }.filter { it.isEnabled }

    /** (solde, coffre) ; null si Twitch n'a pas répondu (le solde affiché reste). */
    private suspend fun fetchBalance(quiet: Boolean): Pair<Int, String?>? {
        val q = "{ channel(name: \"${Gql.str(channelLogin)}\") { self { communityPoints { balance availableClaim { id } } } } }"
        val self = auth(q)?.obj("channel")?.obj("self") ?: run {
            if (!quiet) Logger.warn("POINTS", "Solde illisible")
            return null
        }
        val pts = self.obj("communityPoints") ?: return Pair(0, null)
        return Pair(pts.int("balance") ?: 0, pts.obj("availableClaim")?.str("id"))
    }

    /** Requête écrite avec la session web ; `data`, null sans réponse. Refusée
     *  (401) : la session est à rétablir, les sondages s'arrêtent. */
    private suspend fun auth(query: String): JSONObject? {
        if (token.isEmpty()) return null
        val r = WebGql.raw(query, token = token)
        if (r.code == 401) {
            Logger.warn("POINTS", "Session web refusée (401)", "suivi des points arrêté · $channelLogin")
            needsWebLogin = true
            stop()
            return null
        }
        // Erreurs GQL dans un 200 : notées une fois par message (sondages toutes les 30 s).
        val errors = WebGql.errors(r.json)
        if (errors.isNotEmpty() && errors != lastAuthError) {
            lastAuthError = errors
            Logger.warn("POINTS", "Lecture refusée", "$errors · ${Gql.label(query)}")
        }
        return r.data
    }

    private fun redeemError(code: String): String = when (code.uppercase()) {
        "NOT_ENOUGH_POINTS" -> AppState.t("err_not_enough")
        "REWARD_NOT_FOUND", "NOT_FOUND" -> AppState.t("err_reward_not_found")
        "CHANNEL_POINTS_DISABLED", "DISABLED" -> AppState.t("err_points_disabled")
        "REWARD_NOT_IN_STOCK", "OUT_OF_STOCK" -> AppState.t("points_out_of_stock")
        "ALREADY_CLAIMED" -> AppState.t("err_already_claimed")
        "ON_COOLDOWN", "GLOBAL_COOLDOWN" -> AppState.t("err_cooldown")
        "PROPERTIES_MISMATCH" -> AppState.t("err_properties_mismatch")
        "STREAM_NOT_LIVE" -> AppState.t("err_stream_offline")
        else -> "${AppState.t("points_error")} : $code"
    }

    /** Abonné à la chaîne (session web) ; null si Twitch ne répond pas. */
    private suspend fun fetchSubscribed(): Boolean? {
        if (token.isEmpty()) return null
        val self = auth("{ user(login: \"${Gql.str(channelLogin)}\") { self { subscriptionBenefit { id } } } }")
            ?.obj("user")?.obj("self") ?: return null
        return self.obj("subscriptionBenefit") != null
    }

    /** Refus d'un message envoyé avec des points (SendCopoMessageError) :
     *  codes repérés par leurs mots, message générique sinon. */
    private fun messageError(code: String): String {
        val c = code.uppercase()
        return when {
            c.contains("NOT_ENOUGH") -> AppState.t("err_not_enough")
            c.contains("MISMATCH") -> AppState.t("err_properties_mismatch")
            c.contains("COOLDOWN") || c.contains("LIMIT") -> AppState.t("err_cooldown")
            c == "CHANNEL_POINTS_DISABLED" -> AppState.t("err_points_disabled")
            c.contains("DISABLED") || c.contains("NOT_FOUND") || c.contains("UNAVAILABLE") -> AppState.t("err_reward_not_found")
            c.contains("BANNED") -> AppState.t("chat_rej_banned")
            c.contains("DUPLICATE") -> AppState.t("chat_rej_duplicate")
            else -> "${AppState.t("points_error")} : $code"
        }
    }

    companion object {
        private const val CLAIM_HASH = "46aaeebe02c99afdf4fc97c7c0cba964124bf6b0af229395f1f6d1feed05b3d0"

        /** Groupé comme dans la langue de l'app (« 1 234 », « 1,234 ») ; il
         *  l'était toujours à la française. Espaces insécables rendus simples. */
        fun format(n: Int): String =
            java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag(AppState.lang.code)).format(n)
                .replace('\u202F', ' ').replace('\u00A0', ' ')
    }
}
