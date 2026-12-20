package com.mxfia19.twitchunblock.core

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import com.mxfia19.twitchunblock.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal des plantages. La trace d'un plantage (n'importe quel fil, et
 * n'importe quel processus de l'app : écran ouvert, service relancé par
 * Android, tâche de fond) est écrite dans un fichier au moment même : le
 * journal ordinaire n'existe qu'en mémoire et part avec le processus. À la
 * première ouverture d'un écran qui suit, chaque plantage gardé devient une
 * erreur du journal (« Plantage »), jointe au prochain signalement comme les
 * autres. S'y ajoutent les fins du processus qu'Android a notées depuis
 * (Android 11 et plus) : plantage, blocage, mémoire, délai du premier plan…
 * Rien ne quitte l'appareil sans signalement.
 */
object CrashLog {
    private const val FILE = "crashes.txt"
    private const val SEP = "\n=====\n"
    /** Plantages gardés en attendant un écran (une boucle de relances en arrière-plan en écrit plusieurs). */
    private const val KEEP = 3
    private const val TRACE_MAX = 4000
    private const val SEEN_KEY = "exit_reasons_seen_at"

    /** Écrans démarrés : un plantage app ouverte ou en arrière-plan. */
    @Volatile private var visible = 0
    @Volatile private var reported = false

    /** Tout début de App.onCreate : avant tout ce qui peut planter. */
    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                save(app, thread, e)
            } catch (t: Throwable) {
                // Rien de plus à faire : le plantage suit son cours.
            }
            if (previous != null) {
                previous.uncaughtException(thread, e)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) {
                // Une fois par processus, quand quelqu'un peut lire le
                // journal : pas dans un processus relancé sans écran, où
                // les lignes se perdraient avec lui.
                if (reported) return
                reported = true
                report(app)
            }
            override fun onActivityStarted(a: Activity) { visible++ }
            override fun onActivityStopped(a: Activity) { if (visible > 0) visible-- }
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    /** Appelé par le fil qui plante : court, sans rien de l'app qui pourrait replanter. */
    private fun save(app: Application, thread: Thread, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val record = listOf(
            System.currentTimeMillis().toString(),
            BuildConfig.VERSION_NAME,
            if (visible > 0) "fg" else "bg",
            thread.name.replace('\n', ' '),
            sw.toString().take(TRACE_MAX),
        ).joinToString("\n")
        val file = File(app.filesDir, FILE)
        val old = if (file.exists()) file.readText().split(SEP).filter { it.isNotBlank() } else emptyList()
        file.writeText((old.takeLast(KEEP - 1) + record).joinToString(SEP))
    }

    private fun report(app: Application) {
        try {
            val file = File(app.filesDir, FILE)
            if (file.exists()) {
                file.readText().split(SEP).filter { it.isNotBlank() }.forEach { logRecord(it) }
                file.delete()
            }
        } catch (e: Exception) {
            Logger.warn("APP", "Journal des plantages illisible", "${e.javaClass.simpleName}: ${e.message}")
        }
        if (Build.VERSION.SDK_INT >= 30) exitReasons(app)
    }

    private fun logRecord(record: String) {
        val lines = record.split('\n')
        if (lines.size < 5) return
        val at = lines[0].toLongOrNull() ?: 0L
        val where = if (lines[2] == "fg") "app ouverte" else "en arrière-plan"
        Logger.error("APP", "Plantage", "${stamp(at)} · ${lines[1]} · $where · fil « ${lines[3]} » — ${condense(lines.drop(4))}")
    }

    /** L'exception, ses 6 premières lignes de pile, puis la cause d'origine
     *  et ses 3 premières : de quoi trouver l'endroit sans tout le texte. */
    private fun condense(trace: List<String>): String {
        val t = trace.map { it.trim() }.filter { it.isNotEmpty() }
        val head = t.firstOrNull() ?: return "?"
        val frames = t.drop(1).takeWhile { it.startsWith("at ") }.take(6)
        val rootAt = t.indexOfLast { it.startsWith("Caused by:") }
        val root = if (rootAt >= 0) listOf(t[rootAt]) + t.drop(rootAt + 1).takeWhile { it.startsWith("at ") }.take(3)
                   else emptyList()
        return (listOf(head) + frames + root).joinToString(" | ").take(1800)
    }

    /** Fins du processus notées par Android depuis la dernière lecture
     *  (7 jours au plus) : celles qui ne sont ni voulues ni normales. */
    @RequiresApi(30)
    private fun exitReasons(app: Application) {
        try {
            val am = app.getSystemService(ActivityManager::class.java) ?: return
            val seen = AppState.prefs.getLong(SEEN_KEY, 0L)
            val since = System.currentTimeMillis() - 7 * 24 * 3600_000L
            val list = am.getHistoricalProcessExitReasons(app.packageName, 0, 16)
            list.filter { it.timestamp > seen && it.timestamp > since }.sortedBy { it.timestamp }.take(6).forEach { info ->
                val name = reasonName(info.reason) ?: return@forEach
                val detail = "$name · ${stamp(info.timestamp)} · ${importanceName(info.importance)}" +
                    (info.description?.takeIf { it.isNotBlank() }?.let { " — ${it.take(300)}" } ?: "")
                if (info.reason == ApplicationExitInfo.REASON_LOW_MEMORY ||
                    info.reason == ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE) {
                    Logger.warn("APP", "Fin du processus notée par Android", detail)
                } else {
                    Logger.error("APP", "Fin du processus notée par Android", detail)
                }
            }
            list.maxOfOrNull { it.timestamp }?.takeIf { it > seen }?.let { AppState.prefs.edit().putLong(SEEN_KEY, it).apply() }
        } catch (e: Exception) {
            Logger.warn("APP", "Fins du processus illisibles", "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** null : fin voulue (arrêt forcé, app balayée, mise à jour…) ou normale. */
    @RequiresApi(30)
    private fun reasonName(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "plantage"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "plantage natif"
        ApplicationExitInfo.REASON_ANR -> "blocage (ANR)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "échec au démarrage"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "mémoire faible"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "trop de ressources"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dépendance arrêtée"
        else -> null
    }

    @RequiresApi(30)
    private fun importanceName(importance: Int): String = when {
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "app ouverte"
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "service au premier plan"
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE -> "visible"
        else -> "en arrière-plan"
    }

    private fun stamp(at: Long): String = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(at))
}
