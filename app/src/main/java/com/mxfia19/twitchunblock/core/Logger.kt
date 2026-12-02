package com.mxfia19.twitchunblock.core

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Journal de l'app : logcat, et les 1 000 dernières lignes en mémoire
 *  (écran Journal, signalements).
 *
 *  Réglage « Journal détaillé » (coupé par défaut, comme l'iPhone) : bien
 *  plus de lignes (lecteur, réseau, chat, app) pour comprendre un bug,
 *  rangées à part (3 000 au plus) pour ne jamais pousser les lignes normales
 *  hors du journal. Tant qu'il est actif, un signalement ou une réponse
 *  emporte les 400 dernières lignes (journalForReport). Écrites pour le
 *  développeur, en français, jamais traduites. */
object Logger {
    enum class Level(val mark: String) { DEBUG("·"), INFO("ℹ"), SUCCESS("✓"), WARN("⚠"), ERROR("✕"), TRACE("◎") }

    /** `seq` : ordre commun aux lignes normales et détaillées (filtre « Détail »). */
    class Entry(val time: Long, val level: Level, val tag: String, val message: String, val detail: String?, val seq: Long = 0)

    private val entries = ArrayDeque<Entry>()
    private val traces = ArrayDeque<Entry>()
    private const val MAX = 1000
    private const val MAX_TRACE = 3000
    private const val DETAILED_KEY = "cfg_detailed_log"
    private var seq = 0L
    private var prefs: SharedPreferences? = null

    /** Réglage « Journal détaillé » ; lu de n'importe quel fil. */
    @Volatile var detailed = false
        private set

    /** Au démarrage (AppState.init) : réglage relu, surveillance du fil
     *  principal, et ce que dit Android de l'appareil (mémoire, chauffe,
     *  économie d'énergie) au journal détaillé. */
    fun init(context: Context, sp: SharedPreferences) {
        prefs = sp
        detailed = sp.getBoolean(DETAILED_KEY, false)
        DeviceInfo.watch(context.applicationContext)
        MainWatch.start()
    }

    fun setDetailed(on: Boolean) {
        prefs?.edit()?.putBoolean(DETAILED_KEY, on)?.apply()
        detailed = on
        info("APP", if (on) "Journal détaillé activé" else "Journal détaillé coupé")
        if (on) trace("APP", "Appareil", DeviceInfo.summary())
    }

    @Synchronized
    fun add(level: Level, tag: String, message: String, detail: String? = null) {
        entries.addLast(Entry(System.currentTimeMillis(), level, tag, message, detail, ++seq))
        while (entries.size > MAX) entries.removeFirst()
        val text = if (detail.isNullOrEmpty()) message else "$message — $detail"
        val priority = when (level) {
            Level.DEBUG, Level.TRACE -> Log.DEBUG
            Level.INFO, Level.SUCCESS -> Log.INFO
            Level.WARN -> Log.WARN
            Level.ERROR -> Log.ERROR
        }
        Log.println(priority, "TU/$tag", text)
    }

    fun debug(tag: String, message: String, detail: String? = null) = add(Level.DEBUG, tag, message, detail)
    fun info(tag: String, message: String, detail: String? = null) = add(Level.INFO, tag, message, detail)
    fun success(tag: String, message: String, detail: String? = null) = add(Level.SUCCESS, tag, message, detail)
    fun warn(tag: String, message: String, detail: String? = null) = add(Level.WARN, tag, message, detail)
    fun error(tag: String, message: String, detail: String? = null) = add(Level.ERROR, tag, message, detail)

    /** Ligne du journal détaillé (rien réglage coupé ; un texte coûteux à
     *  construire se garde derrière `if (Logger.detailed)`). Sur le fil
     *  principal, elle devient aussi la dernière étape d'un « Fil principal
     *  bloqué ». */
    fun trace(tag: String, message: String, detail: String? = null) {
        if (!detailed) return
        if (Looper.myLooper() == Looper.getMainLooper()) MainWatch.note("$tag · $message")
        addTrace(tag, message, detail)
    }

    /** Étape du fil principal qui peut le bloquer (lecteur, qualité…) :
     *  retenue pour « Fil principal bloqué » même réglage coupé, notée au
     *  journal détaillé s'il est actif. */
    fun step(tag: String, message: String, detail: String? = null) {
        if (Looper.myLooper() == Looper.getMainLooper()) MainWatch.note("$tag · $message")
        if (detailed) addTrace(tag, message, detail)
    }

    @Synchronized
    private fun addTrace(tag: String, message: String, detail: String?) {
        traces.addLast(Entry(System.currentTimeMillis(), Level.TRACE, tag, message, detail, ++seq))
        while (traces.size > MAX_TRACE) traces.removeFirst()
        Log.println(Log.DEBUG, "TU/$tag", if (detail.isNullOrEmpty()) message else "$message — $detail")
    }

    @Synchronized
    fun snapshot(): List<Entry> = entries.toList()

    /** Nombre de lignes détaillées gardées. */
    @Synchronized
    fun traceCount(): Int = traces.size

    /** Lignes normales et détaillées mêlées, dans l'ordre (plus ancienne d'abord). */
    @Synchronized
    fun merged(): List<Entry> = if (traces.isEmpty()) entries.toList() else (entries + traces).sortedBy { it.seq }

    @Synchronized
    fun clear() {
        entries.clear()
        traces.clear()
    }

    /** Journal joint à un signalement ou à une réponse, réglage actif : les
     *  `limit` dernières lignes, normales et détaillées, telles qu'écrites
     *  (français), jetons et signatures retirés (le Worker refait ce tri).
     *  Vide réglage coupé. */
    fun journalForReport(limit: Int = 400): List<String> {
        if (!detailed) return emptyList()
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return merged().takeLast(limit).map { e ->
            val line = "${e.level.mark} ${time.format(Date(e.time))} · ${e.tag} · ${e.message}" +
                (e.detail?.let { " — $it" } ?: "")
            scrub(line.replace('\n', ' '))
        }
    }

    private val SECRET_PARAM = Regex(
        "([?&;](?:token|sig|signature|auth|access_token|oauth_token|refresh_token|client_secret|password|pwd|apikey|api_key)=)[^&\\s\"']+",
        RegexOption.IGNORE_CASE)
    private val AUTH_HEADER = Regex("\\b(OAuth|Bearer)\\s+[A-Za-z0-9._~+/-]{8,}=*", RegexOption.IGNORE_CASE)

    /** Jetons, signatures et en-têtes d'autorisation retirés d'une ligne. */
    fun scrub(line: String): String = AUTH_HEADER.replace(SECRET_PARAM.replace(line, "$1…"), "$1 …")
}

/** Ce que dit Android de l'appareil, pour le journal détaillé : modèle,
 *  mémoire, chauffe, économie d'énergie ; et leurs changements. */
object DeviceInfo {
    @Volatile private var app: Context? = null

    fun watch(context: Context) {
        if (app != null) return
        app = context
        // Premier plan (une activité visible) : seul moment où un fil
        // principal muet est bloqué — en arrière-plan, Android peut geler
        // tout le processus, ce qui n'est pas un gel de l'app.
        (context as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var visible = 0
            override fun onActivityStarted(a: Activity) {
                if (visible++ == 0) MainWatch.foreground(true)
            }
            override fun onActivityStopped(a: Activity) {
                if (visible > 0 && --visible == 0) MainWatch.foreground(false)
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                Logger.trace("APP", "Mémoire demandée par Android", "niveau $level · ${memory()}")
            }
            override fun onConfigurationChanged(newConfig: Configuration) {}
            @Deprecated("Remplacé par onTrimMemory")
            override fun onLowMemory() {
                Logger.trace("APP", "Mémoire faible (Android)", memory())
            }
        })
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (Build.VERSION.SDK_INT >= 29 && power != null) {
            power.addThermalStatusListener { status -> Logger.trace("APP", "Chauffe de l'appareil", thermalName(status)) }
        }
        try {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    Logger.trace("APP", "Économie d'énergie", if (power?.isPowerSaveMode == true) "activée" else "coupée")
                }
            }
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            // Annonce du système : reçue même non exportée (Android 13 et plus le demandent).
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(receiver, filter)
        } catch (e: Exception) {
            Logger.debug("APP", "Économie d'énergie non suivie", e.message)
        }
    }

    fun summary(): String {
        val power = app?.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermal = if (Build.VERSION.SDK_INT >= 29 && power != null) thermalName(power.currentThermalStatus) else "?"
        return "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${memory()}" +
            " · chauffe $thermal · économie d'énergie ${if (power?.isPowerSaveMode == true) "activée" else "coupée"}"
    }

    private fun memory(): String {
        val rt = Runtime.getRuntime()
        return "mémoire Java ${(rt.totalMemory() - rt.freeMemory()) / 1_048_576}/${rt.maxMemory() / 1_048_576} Mo"
    }

    private fun thermalName(status: Int): String = when (status) {
        0 -> "normale"
        1 -> "légère"
        2 -> "modérée"
        3 -> "élevée"
        4 -> "critique"
        5 -> "urgence"
        6 -> "arrêt imminent"
        else -> "?"
    }
}

/** Fil principal bloqué (gel de l'app, ANR à venir) : un fil à part lui
 *  demande un signe de vie toutes les demi-secondes ; sans réponse depuis
 *  3 s, le blocage est retenu, puis noté avec sa durée et la dernière étape
 *  notée avant lui (Logger.step / trace) une fois le fil libre. Comme
 *  MainThreadWatch de l'iPhone. */
private object MainWatch {
    private const val THRESHOLD_MS = 3000L
    @Volatile private var lastPong = SystemClock.uptimeMillis()
    @Volatile private var lastStep: Pair<String, Long>? = null
    @Volatile private var blockedStep: String? = null
    @Volatile private var started = false
    /** Au premier plan depuis (uptime) ; 0 en arrière-plan. */
    @Volatile private var foregroundSince = 0L
    private val main = Handler(Looper.getMainLooper())

    fun note(what: String) {
        lastStep = what.take(160) to SystemClock.uptimeMillis()
    }

    fun foreground(on: Boolean) {
        lastPong = SystemClock.uptimeMillis()
        foregroundSince = if (on) SystemClock.uptimeMillis() else 0L
    }

    fun start() {
        if (started) return
        started = true
        Thread({
            var hangStart = 0L
            while (true) {
                try { Thread.sleep(500) } catch (e: InterruptedException) { return@Thread }
                main.post { pong() }
                val since = SystemClock.uptimeMillis() - lastPong
                if (foregroundSince == 0L) {
                    hangStart = 0L
                } else if (since >= THRESHOLD_MS && hangStart == 0L) {
                    hangStart = SystemClock.uptimeMillis() - since
                    // Le fil principal est bloqué : aucune étape notée depuis.
                    blockedStep = lastStep?.let { (what, at) ->
                        "$what (${String.format(Locale.US, "%.1f", maxOf(0L, hangStart - at) / 1000.0)} s avant)"
                    }
                } else if (since < THRESHOLD_MS) {
                    hangStart = 0L
                }
            }
        }, "tu-mainwatch").apply { isDaemon = true }.start()
    }

    private fun pong() {
        val now = SystemClock.uptimeMillis()
        val before = lastPong
        val gap = now - before
        lastPong = now
        // Attente commencée au premier plan, et toujours au premier plan.
        val since = foregroundSince
        if (gap < THRESHOLD_MS || since == 0L || before < since) {
            blockedStep = null
            return
        }
        val step = blockedStep
        blockedStep = null
        Logger.warn("APP", "Fil principal bloqué",
            String.format(Locale.US, "%.1f s", gap / 1000.0) + (step?.let { " · dernière étape : $it" } ?: ""))
    }
}
