package com.mxfia19.twitchunblock.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mxfia19.twitchunblock.App
import com.mxfia19.twitchunblock.BuildConfig
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.AuthExpiredException
import com.mxfia19.twitchunblock.core.BrowseApi
import com.mxfia19.twitchunblock.core.Config
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.Links
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.TwitchStream
import com.mxfia19.twitchunblock.core.parseJsonArray
import com.mxfia19.twitchunblock.core.strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * « Chaîne suivie en live » : vérifié toutes les 15 minutes par WorkManager
 * (même app fermée), notification pour chaque nouveau direct (vignette,
 * « Regarder », « Ne plus notifier cette chaîne »), sauf pour les chaînes
 * coupées dans « Chaînes notifiées ». Comme LiveNotifier (iOS). Dans la
 * minute : le site ajouté à l'écran d'accueil (ntfy, qui prévenait à sa
 * place, est retiré : Ntfy).
 */
object LiveNotifier {
    private const val ENABLED = "notif_live"
    private const val KNOWN = "notif_known_live"
    /** Compte Twitch dont KNOWN contient les directs suivis ("" : aucun). */
    private const val KNOWN_USER = "notif_known_user"
    private const val CHANNEL = "lives"
    private const val WORK = "live-check"
    /** Action « Ne plus notifier cette chaîne » (LiveActionReceiver). */
    const val ACTION_MUTE = "com.mxfia19.twitchunblock.LIVE_MUTE"
    const val EXTRA_LOGIN = "login"

    var enabled by mutableStateOf(false)
        private set

    fun init(context: Context) {
        enabled = AppState.prefs.getBoolean(ENABLED, false)
        NotifChannels.init()
        if (enabled || Ntfy.enabled) schedule(context) else cancelIfUnused(context)
    }

    fun setEnabled(context: Context, on: Boolean) {
        // Rallumées : la liste des directs connus date de la coupure. Effacée,
        // le premier passage la refait sans notifier ; sinon, chaque direct
        // déjà en cours partait comme nouveau. Comme enable() sur l'iPhone.
        if (on && !enabled) AppState.prefs.edit().remove(KNOWN).apply()
        enabled = on
        AppState.prefs.edit().putBoolean(ENABLED, on).apply()
        Logger.info("NOTIF", if (on) "Notifications de live activées" else "Notifications de live coupées",
                    if (canNotify(context)) "permission accordée" else "permission refusée")
        if (on || Ntfy.enabled) schedule(context) else cancelIfUnused(context)
    }

    /** Ni notifications Android ni ntfy : plus de vérification périodique
     *  (WorkManager relançait l'app toutes les 15 min pour rien). */
    fun cancelIfUnused(context: Context) {
        if (!enabled && !Ntfy.enabled) {
            Logger.trace("NOTIF", "Vérification des lives annulée")
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<LiveCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        Logger.trace("NOTIF", "Vérification des lives programmée", "toutes les 15 min")
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, AppState.t("notif_channel_lives"), NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    /** Relit les directs suivis ; notifie les nouveaux si `notify`. */
    suspend fun check(context: Context, notify: Boolean): Boolean {
        if (!enabled) return false
        val streams = mutableListOf<TwitchStream>()
        var reached = false
        var accountRead = AppState.user == null
        // Liste du compte incomplète (une page suivante sans réponse) : un
        // direct qui n'y est pas n'est pas fini pour autant. Le retirer des
        // connus le faisait notifier de nouveau au passage suivant.
        var accountPartial = false
        if (AppState.user != null) {
            try {
                BrowseApi.followedStreamsPaged()?.let { (list, complete) ->
                    streams += list
                    accountPartial = !complete
                    reached = true
                    accountRead = true
                }
            } catch (e: AuthExpiredException) {
                Logger.warn("NOTIF", "Session Twitch expirée")
            }
        }
        val local = AppState.localFollows.toList()
        var localRead = local.isEmpty()
        if (local.isNotEmpty()) {
            val known = streams.map { it.login.lowercase() }.toHashSet()
            BrowseApi.liveByLogins(local)?.let { live ->
                streams += live.filter { it.login.lowercase() !in known }
                reached = true
                localRead = true
            }
        }
        if (!reached) {
            Logger.warn("NOTIF", "Lives suivis non relus", if (AppState.user != null) "compte et appareil sans réponse" else "appareil sans réponse")
            return false
        }
        val before = parseJsonArray(AppState.prefs.getString(KNOWN, null))?.strings()?.toSet()
        val now = streams.map { it.login.lowercase() }.toSet()
        // Autre compte (changement, connexion, déconnexion) : les directs
        // connus étaient ceux de l'ancien. Ce passage les refait sans
        // notifier ; sinon, tous ceux du nouveau partaient en rafale.
        val user = AppState.user?.id ?: ""
        val knownUser = AppState.prefs.getString(KNOWN_USER, null)
        val sameUser = knownUser == null || knownUser == user
        if (notify && sameUser && before != null && canNotify(context)) {
            // Chaînes coupées dans « Chaînes notifiées » : connues quand même
            // (plus bas), pour ne pas notifier un direct en cours le jour où
            // on les rallume. En parallèle : la vignette lente d'une chaîne ne
            // retarde pas les autres notifications.
            val fresh = streams.filter {
                it.login.lowercase() !in before && NotifChannels.notifies(it.login)
            }
            Logger.trace("NOTIF", "Lives suivis relus", "${streams.size} en direct · ${fresh.size} nouveau(x)" +
                if (accountPartial) " · liste du compte incomplète" else "")
            if (fresh.isNotEmpty()) {
                ensureChannel(context)
                coroutineScope { for (s in fresh) launch { post(context, s) } }
            }
        } else if (notify && sameUser && before != null) {
            // Permission refusée : les nouveaux directs ne sont pas notifiés.
            val missed = streams.count { it.login.lowercase() !in before && NotifChannels.notifies(it.login) }
            if (missed > 0) Logger.info("NOTIF", "Notification de live non envoyée : permission refusée", "$missed direct(s)")
        } else if (notify) {
            Logger.trace("NOTIF", "Lives suivis relus sans notifier",
                         (if (before == null) "première vérification" else "autre compte") + " · ${streams.size} en direct")
        }
        // Seule la partie relue (compte ou appareil) est remplacée : sinon,
        // le compte injoignable une fois, tous ses directs déjà en cours
        // étaient notifiés comme nouveaux à la vérification suivante.
        // Liste du compte partielle : ses anciens connus restent (union).
        val localSet = local.map { it.lowercase() }.toHashSet()
        val kept = before.orEmpty().filter { if (it in localSet) !localRead else (!accountRead || accountPartial) }
        val edit = AppState.prefs.edit().putString(KNOWN, JSONArray((now + kept).toList()).toString())
        // Le compte de la liste ne change qu'une fois ses directs relus.
        if (accountRead) edit.putString(KNOWN_USER, user)
        edit.apply()
        return true
    }

    /** Notification d'une chaîne : une seule à la fois (un nouveau direct
     *  remplace l'ancien), retirée par « Ne plus notifier cette chaîne ». */
    fun notificationId(login: String): Int = "live-${login.lowercase()}".hashCode()

    /** Notification d'un direct : vignette si elle arrive à temps, un groupe
     *  par chaîne, « Regarder » (même lien que la notification) et « Ne plus
     *  notifier cette chaîne » (LiveActionReceiver, sans ouvrir l'app). */
    private suspend fun post(context: Context, s: TwitchStream) {
        val login = s.login.lowercase()
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("${BuildConfig.APP_SCHEME}://live/$login"))
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(context, s.login.hashCode(), open,
                                           PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val mute = Intent(context, LiveActionReceiver::class.java)
            .setAction(ACTION_MUTE)
            .putExtra(EXTRA_LOGIN, login)
        val mutePi = PendingIntent.getBroadcast(context, login.hashCode(), mute,
                                                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val body = listOf(s.title, s.game).filter { it.isNotEmpty() }.joinToString(" · ")
        val picture = thumbnail(s)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(AppState.t("notif_live_title").replace("{u}", s.name))
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setGroup("live-$login")
            .addAction(android.R.drawable.ic_media_play, AppState.t("notif_action_watch"), pi)
            .addAction(android.R.drawable.ic_lock_silent_mode, AppState.t("notif_action_mute"), mutePi)
        if (picture != null) {
            // Repliée : la vignette à droite ; dépliée : en grand, sans la répéter.
            builder.setLargeIcon(picture)
                .setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?))
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId(login), builder.build())
            Logger.info("NOTIF", "Notification de live envoyée", "@$login" + if (picture == null) " · sans vignette" else "")
        } catch (e: SecurityException) {
            Logger.warn("NOTIF", "Notification refusée par Android", "@$login · ${e.message}")
        }
    }

    /** Vignette du direct (640×360), téléchargée hors du fil principal, 6 s
     *  au plus. null (pas encore prête, réseau, image illisible) : la
     *  notification part sans elle. */
    private suspend fun thumbnail(s: TwitchStream): Bitmap? = withContext(Dispatchers.IO) {
        val login = s.login.lowercase()
        // Sans aperçu, le repli de la chaîne (TwitchStream.thumb).
        val url = s.thumb(640, 360)
        val bitmap = try {
            val request = Request.Builder().url(url).build()
            Http.client.newBuilder().callTimeout(6, TimeUnit.SECONDS).build().newCall(request).execute().use { r ->
                // Direct à peine lancé : Twitch renvoie vers son image « 404 ».
                if (!r.isSuccessful || r.request.url.encodedPath.contains("404_preview")) return@use null
                val bytes = r.body?.bytes() ?: return@use null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (e: Exception) {
            Logger.trace("NOTIF", "Vignette du live en échec", "@$login · ${e.javaClass.simpleName}")
            null
        }
        if (bitmap == null) Logger.debug("NOTIF", "Vignette du live indisponible", "@$login")
        bitmap
    }

    /** Notification immédiate, pour vérifier autorisation et affichage. */
    fun test(context: Context): Boolean {
        if (!canNotify(context)) {
            Logger.info("NOTIF", "Notification de test non envoyée : permission refusée")
            return false
        }
        ensureChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(AppState.t("notif_test_title"))
            .setContentText(AppState.t("notif_test_body"))
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(1, n)
            Logger.info("NOTIF", "Notification de test envoyée")
            true
        } catch (e: SecurityException) {
            Logger.warn("NOTIF", "Notification de test refusée par Android", e.message)
            false
        }
    }
}

/** Vérification périodique : lives suivis (et ntfy d'une version d'avant retiré). */
class LiveCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        val began = android.os.SystemClock.elapsedRealtime()
        Logger.trace("NOTIF", "Tâche de fond « lives suivis » : début", "essai ${runAttemptCount + 1}")
        val read = LiveNotifier.check(applicationContext, notify = true)
        Ntfy.retire()
        Logger.trace("NOTIF", "Tâche de fond « lives suivis » : fin",
                     "succès · ${if (read) "lives relus" else "rien relu"} · ${android.os.SystemClock.elapsedRealtime() - began} ms")
        Result.success()
    }
}

/** Ancien envoi de la liste ntfy : n'en reste qu'un travail en attente
 *  d'une version d'avant, qui retire ntfy (Ntfy.retire). */
class NtfySyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        Logger.trace("NTFY", "Tâche de fond « ancien envoi ntfy » : début", "essai ${runAttemptCount + 1}")
        Ntfy.retire()
        Logger.trace("NTFY", "Tâche de fond « ancien envoi ntfy » : fin", "succès")
        Result.success()
    }
}

/** ntfy retiré : désabonnement renvoyé (délai croissant) jusqu'à la réponse du Worker. */
class NtfyUnsubscribeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        val began = android.os.SystemClock.elapsedRealtime()
        Logger.trace("NTFY", "Tâche de fond « désabonnement ntfy » : début", "essai ${runAttemptCount + 1}")
        val done = Ntfy.unsubscribe()
        Logger.trace("NTFY", "Tâche de fond « désabonnement ntfy » : fin",
                     (if (done) "succès" else "réessai") + " · ${android.os.SystemClock.elapsedRealtime() - began} ms")
        if (done) Result.success() else Result.retry()
    }
}

/**
 * « Ne plus notifier cette chaîne » (action d'une notification de live), sans
 * ouvrir l'app : la chaîne passe dans les coupées de « Chaînes notifiées »,
 * sa notification disparaît. Comme LiveNotifier.mute (iOS).
 */
class LiveActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LiveNotifier.ACTION_MUTE) return
        val login = intent.getStringExtra(LiveNotifier.EXTRA_LOGIN)?.lowercase() ?: return
        if (!Links.isValidLogin(login)) return
        NotifChannels.setNotify(context, login, false)
        NotificationManagerCompat.from(context).cancel(LiveNotifier.notificationId(login))
        Logger.info("NOTIF", "Chaîne retirée des notifications", "@$login")
    }
}

/**
 * « Chaînes notifiées » : les notifications de live (vérification de
 * WorkManager) couvrent les chaînes suivies — compte Twitch et
 * appareil —, moins celles coupées ici (cloche d'une chaîne, action d'une
 * notification, liste des réglages). La liste reste sur l'appareil. Une
 * chaîne suivie plus tard est notifiée d'office. Comme NotifChannels (iOS).
 */
object NotifChannels {
    private const val MUTED = "notif_muted"

    /** Chaînes coupées (pseudos en minuscules). */
    var muted by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Chaînes suivies par le compte Twitch, pour les cloches : relues au plus
     *  une fois par heure. */
    var accountFollows by mutableStateOf<Set<String>>(emptySet())
        private set
    private var accountUser: String? = null
    private var accountAt = 0L
    private var accountLoading = false

    fun init() {
        muted = parseJsonArray(AppState.prefs.getString(MUTED, null))?.strings()?.map { it.lowercase() }?.toSet() ?: emptySet()
    }

    /** Notifications de live actives : les cloches s'affichent. */
    val active: Boolean get() = LiveNotifier.enabled

    fun notifies(login: String): Boolean = login.lowercase() !in muted

    /** Chaîne suivie sur l'appareil, ou par le compte (dernière liste lue). */
    fun followed(login: String): Boolean {
        val l = login.lowercase()
        return AppState.isFollowedLocally(l) || (AppState.user?.id == accountUser && l in accountFollows)
    }

    /** Une seule chaîne (cloche, action d'une notification, liste) : notifiée ou coupée. */
    fun setNotify(context: Context, login: String, on: Boolean) {
        val l = login.lowercase()
        if (l.isEmpty()) return
        update(context, if (on) muted - l else muted + l)
    }

    /** Plusieurs chaînes à la fois (« Tout activer », « Tout couper »). */
    fun setNotifyAll(context: Context, logins: Collection<String>, on: Boolean) {
        val list = logins.map { it.lowercase() }
        update(context, if (on) muted - list.toSet() else muted + list)
    }

    private fun update(context: Context, next: Set<String>) {
        if (next == muted) return
        muted = next
        AppState.prefs.edit().putString(MUTED, JSONArray(next.sorted()).toString()).apply()
    }

    /** Suivis du compte qui viennent d'être lus (liste des réglages). */
    fun rememberAccount(logins: List<String>) {
        accountFollows = logins.map { it.lowercase() }.toSet()
        accountUser = AppState.user?.id
        accountAt = System.currentTimeMillis()
    }

    /** Suivis du compte relus sur Twitch, au plus une fois par heure. */
    suspend fun loadAccountFollows() {
        val user = AppState.user?.id ?: return
        if (accountLoading || (user == accountUser && System.currentTimeMillis() - accountAt < 3_600_000L)) return
        accountLoading = true
        try {
            BrowseApi.followedLogins()?.let { rememberAccount(it) }
        } finally {
            accountLoading = false
        }
    }
}

/**
 * Fin des notifications de live par ntfy (app gratuite) : l'app y publiait
 * les lives des chaînes suivies, dans un sujet secret, et le Worker les
 * envoyait à ntfy.sh. Retiré comme sur l'iPhone (NtfyNotifier) : ça
 * dépendait d'une app tierce et d'un quota d'envois partagé. Les
 * notifications dans la minute passent par le site ajouté à l'écran
 * d'accueil (Paramètres → Notifications, Config.NOTIF_INSTALL_URL) ; celles
 * de l'app (LiveNotifier, toutes les 15 minutes) restent. Le Worker n'envoie
 * plus aux anciens sujets qu'une invitation à passer au site.
 *
 * Pour qui l'avait activé : le Worker est prié d'oublier le sujet
 * (NtfyUnsubscribeWorker, renvoyé jusqu'à sa réponse ; sinon il y publiait
 * encore jusqu'à 60 jours), et un avis le dit une fois (NtfyRetiredDialog).
 */
object Ntfy {
    private const val ENABLED = "ntfy_enabled"
    private const val TOPIC = "ntfy_topic"
    /** Désabonnement pas encore confirmé par le Worker. */
    private const val UNSUB_PENDING = "ntfy_unsub_pending"
    /** Avis « fin de ntfy » pas encore vu. */
    private const val NOTICE = "ntfy_retired_notice"
    private const val UNSUB_WORK = "ntfy-unsubscribe"
    /** Le reste de l'ancien ntfy, effacé au retrait. */
    private val OLD_KEYS = listOf("ntfy_hash", "ntfy_synced", "ntfy_channels", "ntfy_account_follows",
                                  "ntfy_account_user", "ntfy_account_at", "ntfy_sent", "ntfy_failed")

    /** ntfy encore activé par une version d'avant : retiré au prochain passage. */
    var enabled by mutableStateOf(false)
        private set
    /** Avis « fin de ntfy » à montrer (une fois). */
    var retiredNotice by mutableStateOf(false)
        private set

    fun init() {
        val p = AppState.prefs
        enabled = p.getBoolean(ENABLED, false)
        retiredNotice = p.getBoolean(NOTICE, false)
    }

    /** Au retour dans l'app et à la vérification des lives : qui avait ntfy
     *  activé en est désabonné, et l'apprendra une fois. Comme
     *  NtfyNotifier.retire (iOS). */
    fun retire() {
        if (!enabled) return
        enabled = false
        retiredNotice = true
        val edit = AppState.prefs.edit().remove(ENABLED).putBoolean(UNSUB_PENDING, true).putBoolean(NOTICE, true)
        OLD_KEYS.forEach { edit.remove(it) }
        edit.apply()
        Logger.info("NTFY", "Notifications ntfy retirées", "sujet à oublier par le Worker")
        val context: Context = App.instance
        val request = OneTimeWorkRequestBuilder<NtfyUnsubscribeWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNSUB_WORK, ExistingWorkPolicy.REPLACE, request)
        LiveNotifier.cancelIfUnused(context)
    }

    /** Avis vu (fermé, ou « Ouvrir le site »). */
    fun dismissNotice() {
        retiredNotice = false
        AppState.prefs.edit().remove(NOTICE).apply()
    }

    /** Désabonnement en attente envoyé au Worker. false : à renvoyer plus tard. */
    suspend fun unsubscribe(): Boolean {
        val p = AppState.prefs
        if (!p.getBoolean(UNSUB_PENDING, false)) return true
        val topic = p.getString(TOPIC, null)
        if (topic.isNullOrEmpty()) {
            p.edit().remove(UNSUB_PENDING).apply()
            return true
        }
        val code = Http.postJson("${Config.API_URL}/api/push/unsubscribe", JSONObject().put("ntfy", topic).toString(), timeout = 20)?.code
            ?: run {
                Logger.warn("NTFY", "Désabonnement sans réponse du Worker", "nouvel essai plus tard")
                return false
            }
        // 200, ou un refus qui ne changera pas (route absente, sujet inconnu).
        if (code == 200 || (code in 400..499 && code != 429)) {
            p.edit().remove(UNSUB_PENDING).remove(TOPIC).apply()
            Logger.info("NTFY", "Sujet ntfy oublié par le Worker", "HTTP $code")
            return true
        }
        Logger.warn("NTFY", "Désabonnement refusé par le Worker", "HTTP $code — nouvel essai plus tard")
        return false
    }
}
