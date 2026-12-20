package com.mxfia19.twitchunblock.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Compte Twitch par code (Device Code Flow), sur le téléphone comme sur la
 * TV : l'app affiche un code, on le valide sur twitch.tv/activate (le lien
 * le préremplit). Même client public que l'app iPhone et l'Apple TV ; le
 * jeton de renouvellement évite de se reconnecter quand le jeton expire.
 */
object Auth {
    /** Suivis (Helix), chat (lire, écrire), couleur du pseudo. */
    const val SCOPES = "user:read:follows chat:read chat:edit user:manage:chat_color"
    /** Outils de modération du chat (liste des présents, exclure, bannir,
     *  retirer un message) : jamais demandés à la connexion ordinaire,
     *  seulement par « Activer les outils de modération » (ModToolsDialog). */
    const val MOD_SCOPES = "moderator:read:chatters moderator:manage:banned_users moderator:manage:chat_messages"
    /** Une connexion a accordé les outils de modération : les suivantes les
     *  redemandent (sinon se reconnecter les perdait). Retiré à la déconnexion. */
    val modTools = boolPref("auth_mod_tools", false)

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        /** Lien qui préremplit le code (QR code de la TV, bouton du téléphone). */
        val verificationUri: String,
        val interval: Int,
        val expiresAt: Long,
        /** Droits demandés : les mêmes au moment de prendre le jeton. */
        val scopes: String = SCOPES,
    )

    enum class Renewal { RENEWED, REFUSED, UNREACHABLE }

    /** Déconnexion ou changement de compte déjà faits : la connexion suivante
     *  passe d'abord par la page de l'app aux cookies vidés (ActivatePage),
     *  où Twitch demande le compte au lieu de reprendre celui du navigateur.
     *  Gardé ensuite, comme la session privée de l'iPhone. */
    val chooseAccount = boolPref("auth_private_session", false)

    /** `mod` : droits des outils de modération en plus (ModToolsDialog),
     *  redemandés ensuite à chaque connexion jusqu'à la déconnexion. */
    suspend fun requestCode(mod: Boolean = false): DeviceCode? {
        val scopes = if (mod || modTools.value) "$SCOPES $MOD_SCOPES" else SCOPES
        val r = Http.postForm("https://id.twitch.tv/oauth2/device",
                              mapOf("client_id" to Config.HELIX_CLIENT_ID, "scopes" to scopes)) ?: return null
        val j = parseJson(r.body)
        val device = j?.str("device_code")
        val user = j?.str("user_code")
        if (j == null || device == null || user == null) {
            // Refus (4xx/5xx) déjà noté par NetFail ; ici, une réponse sans code.
            if (r.ok) Logger.warn("AUTH", "Code de connexion illisible", "HTTP ${r.code}")
            return null
        }
        val uri = j.str("verification_uri") ?: "https://www.twitch.tv/activate"
        Logger.info("AUTH", "Code de connexion demandé", if (scopes != SCOPES) "avec les outils de modération" else null)
        return DeviceCode(device, user, uri, j.int("interval") ?: 5,
                          System.currentTimeMillis() + (j.int("expires_in") ?: 1800) * 1000L, scopes)
    }

    /** Attend la validation du code. true une fois connecté ; false si le
     *  code expire ou est refusé (annulable : coroutine annulée). */
    suspend fun waitForApproval(code: DeviceCode): Boolean {
        var interval = maxOf(code.interval, 1).toLong()
        while (System.currentTimeMillis() < code.expiresAt) {
            delay(interval * 1000)
            val r = Http.postForm("https://id.twitch.tv/oauth2/token", mapOf(
                "client_id" to Config.HELIX_CLIENT_ID,
                "scopes" to code.scopes,
                "device_code" to code.deviceCode,
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            ))
            val j = parseJson(r?.body)
            val access = j?.str("access_token")
            if (access != null) {
                // Un autre compte que celui en place le garde de côté
                // (changement de compte) au lieu de l'oublier. Mené à terme
                // même si l'écran de connexion se ferme entre-temps : le code
                // est déjà consommé, la connexion était perdue.
                val refresh = j.str("refresh_token")
                withContext(NonCancellable) { Accounts.adoptLogin(access, refresh) }
                // Twitch ne donne le jeton qu'avec tous les droits demandés.
                if (code.scopes != SCOPES) modTools.set(true)
                Logger.success("AUTH", "Connecté par code", AppState.user?.login)
                return true
            }
            val message = j?.str("message")?.lowercase() ?: ""
            if (message.contains("slow_down")) {
                interval += 5
                Logger.trace("AUTH", "Twitch demande d'attendre plus entre deux essais", "$interval s")
            } else if (message.isNotEmpty() && !message.contains("authorization_pending")) {
                Logger.warn("AUTH", "Connexion par code refusée", message)
                return false
            }
        }
        Logger.warn("AUTH", "Code de connexion expiré sans validation")
        return false
    }

    /** Un seul renouvellement à la fois : Twitch n'accepte qu'une fois un
     *  jeton de renouvellement (client public), un second appel avec le même
     *  était refusé et déconnectait le compte. */
    private val renewal = Mutex()
    /** Révocations, envoyées sans faire attendre la déconnexion. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Changement des jetons du compte (Accounts), jamais pendant un
     *  renouvellement : sinon le jeton renouvelé d'un compte mis de côté
     *  était perdu, et son jeton de renouvellement (à usage unique) avec. */
    suspend fun <T> exclusive(block: () -> T): T = withContext(NonCancellable) {
        renewal.withLock { block() }
    }

    /** Nouveau jeton depuis le jeton de renouvellement. `stale` : le jeton
     *  refusé ; déjà remplacé pendant l'attente du verrou, rien à refaire.
     *  Le compte n'est retiré que si Twitch refuse (400, 401), jamais sur
     *  une panne (réseau, 5xx). Mené à terme même si l'appelant est annulé :
     *  le jeton consommé serait perdu. */
    suspend fun renew(stale: String): Renewal = withContext(NonCancellable) {
        renewal.withLock {
            val current = AppState.token ?: return@withLock Renewal.REFUSED
            if (current != stale) return@withLock Renewal.RENEWED
            val refresh = AppState.refreshToken
            if (refresh == null) {
                Logger.warn("AUTH", "Session expirée", "pas de jeton de renouvellement")
                AppState.clearAuth()
                return@withLock Renewal.REFUSED
            }
            val r = Http.postForm("https://id.twitch.tv/oauth2/token", mapOf(
                "client_id" to Config.HELIX_CLIENT_ID,
                "grant_type" to "refresh_token",
                "refresh_token" to refresh,
            ))
            if (r == null) {
                Logger.warn("AUTH", "Renouvellement du jeton sans réponse", "session gardée")
                return@withLock Renewal.UNREACHABLE
            }
            val j = parseJson(r.body)
            val access = j?.str("access_token")
            if (access == null) {
                // Refus explicite seulement : une panne de Twitch n'efface rien.
                if (r.code != 400 && r.code != 401) {
                    Logger.warn("AUTH", "Renouvellement du jeton impossible", "HTTP ${r.code} · session gardée")
                    return@withLock Renewal.UNREACHABLE
                }
                Logger.warn("AUTH", "Session expirée", "renouvellement refusé (HTTP ${r.code}), reconnexion nécessaire")
                AppState.clearAuth()
                return@withLock Renewal.REFUSED
            }
            if (AppState.token != current) {
                // Déconnecté pendant la requête : le compte ne revient pas avec
                // ce jeton, révoqué aussitôt (reconnecté : le nouveau reste).
                if (AppState.token != null) return@withLock Renewal.RENEWED
                Logger.info("AUTH", "Déconnecté pendant le renouvellement", "nouveau jeton révoqué")
                revoke(access)
                return@withLock Renewal.REFUSED
            }
            AppState.saveTokens(access, j?.str("refresh_token"))
            Logger.success("AUTH", "Jeton renouvelé")
            Renewal.RENEWED
        }
    }

    /** Au lancement : jeton vérifié, renouvelé s'il a expiré, compte relu. */
    suspend fun restore() {
        val token = AppState.token ?: return
        val r = Http.get("https://id.twitch.tv/oauth2/validate", mapOf("Authorization" to "OAuth $token"), timeout = 10)
        if (r == null) {
            Logger.info("AUTH", "Jeton non vérifié au lancement (pas de réponse)", "session gardée")
            return   // pas de réseau : la session reste
        }
        if (r.code == 401) Logger.info("AUTH", "Jeton expiré au lancement", "renouvellement")
        else if (r.ok) Logger.trace("AUTH", "Jeton vérifié au lancement")
        // Refus : compte déjà retiré par renew ; panne : la session reste.
        if (r.code == 401 && renew(token) != Renewal.RENEWED) return
        loadUser()
    }

    suspend fun loadUser() {
        val token = AppState.token ?: return
        val r = helix("https://api.twitch.tv/helix/users") ?: return
        if (r.code != 200) return
        val u = parseJson(r.body)?.arr("data")?.objects()?.firstOrNull()
        if (u == null) {
            Logger.warn("AUTH", "Profil du compte illisible", "${r.body.length} caractères")
            return
        }
        val id = u.str("id") ?: ""
        // Autre compte en place depuis la requête (changement rapide) : réponse
        // périmée, ignorée. Jeton renouvelé entre-temps : même compte, gardée.
        if (AppState.token != token && AppState.user?.id != id) {
            Logger.trace("AUTH", "Profil d'un compte remplacé entre-temps, ignoré")
            return
        }
        AppState.updateUser(TwitchUser(id, u.str("login") ?: "",
                                       u.str("display_name") ?: "", u.str("profile_image_url") ?: ""))
    }

    /** Déconnexion : jetons effacés de l'appareil, et le jeton révoqué chez
     *  Twitch (sinon valable jusqu'à son expiration). Ce qui attendait
     *  (historique, réglages) part d'abord sur ce compte, avec ce jeton. Un
     *  renouvellement en cours (verrou) ne remet pas le compte derrière : voir renew. */
    fun logout() {
        Logger.info("AUTH", "Déconnexion")
        chooseAccount.set(true)
        // Le compte suivant (appareil partagé) active lui-même ses outils de modération.
        modTools.set(false)
        val token = AppState.token
        val flushes = listOfNotNull(SettingsSync.finalFlush(), CloudSync.finalFlush())
        AppState.clearAuth()
        if (token != null) background.launch {
            // Révoqué après les derniers envois : le Worker vérifie ce jeton.
            flushes.forEach { it.join() }
            revoke(token)
        }
    }

    /** Révocation chez Twitch, sans attendre (échec sans conséquence ici). */
    private fun revoke(token: String) {
        background.launch {
            val r = Http.postForm("https://id.twitch.tv/oauth2/revoke",
                                  mapOf("client_id" to Config.HELIX_CLIENT_ID, "token" to token))
            if (r?.code != 200) Logger.warn("AUTH", "Révocation du jeton échouée", r?.code?.let { "HTTP $it" } ?: "réseau")
        }
    }

    /** Requête Helix avec le jeton du compte, renouvelé une fois s'il est
     *  refusé (401). null : pas de compte, ou pas de réponse (renouvellement
     *  injoignable compris : une panne ne passe pas pour un refus). */
    suspend fun helix(url: String): HttpResult? {
        val token = AppState.token ?: return null
        val r = Http.get(url, helixHeaders(token)) ?: return null
        if (r.code != 401) return r
        return when (renew(token)) {
            Renewal.RENEWED -> AppState.token?.let { Http.get(url, helixHeaders(it)) }
            Renewal.REFUSED -> r
            Renewal.UNREACHABLE -> null
        }
    }

    /** Requête Helix d'une autre méthode (POST, DELETE…) ou un GET de la
     *  modération, avec le jeton du compte renouvelé une fois s'il est refusé
     *  (401) — sauf pour un droit manquant (« Missing scope ») : un nouveau
     *  jeton n'aurait pas plus de droits. null : pas de compte, pas de réponse. */
    suspend fun helixSend(method: String, url: String, json: String? = null): HttpResult? {
        val token = AppState.token ?: return null
        val r = Http.request(method, url, helixHeaders(token), json) ?: return null
        if (r.code != 401 || r.body.contains("scope", ignoreCase = true)) return r
        return when (renew(token)) {
            Renewal.RENEWED -> AppState.token?.let { Http.request(method, url, helixHeaders(it), json) }
            Renewal.REFUSED -> r
            Renewal.UNREACHABLE -> null
        }
    }

    fun helixHeaders(token: String) = mapOf("Authorization" to "Bearer $token", "Client-Id" to Config.HELIX_CLIENT_ID)
}
