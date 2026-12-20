package com.mxfia19.twitchunblock.download

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.mxfia19.twitchunblock.core.Config
import com.mxfia19.twitchunblock.core.Http
import com.mxfia19.twitchunblock.core.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Fichiers enregistrés hors de l'app (série 6) : clip téléchargé, VOD
 * exportée. « Enregistrer sous » du système (Storage Access Framework) :
 * aucune autorisation, l'endroit au choix (Téléchargements, Drive, carte SD…).
 */
object MediaFiles {
    /** Copies en cours : elles continuent quand on quitte le lecteur. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Nom de fichier sans caractère refusé par les systèmes de fichiers. */
    fun fileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(80).ifEmpty { "TwitchUnblock" }

    /** Clé fixe de « Enregistrer sous » : l'activité recréée pendant le choix
     *  (langue, taille du texte) la réenregistre (reattach) et reçoit la
     *  réponse. Avec une clé tirée au hasard, elle se perdait : clip ou export
     *  jamais écrit (AN-41, analyse du 29/11). */
    private const val SAVE_KEY = "tu_save_as"
    /** Ce qu'on fera du fichier choisi, gardé ici (le processus survit à la
     *  recréation de l'activité) ; null sans fenêtre ouverte. */
    private var pendingPick: ((Uri) -> Unit)? = null
    private var pendingCancel: (() -> Unit)? = null

    /**
     * Fenêtre « Enregistrer sous » ; `onPicked` reçoit le fichier choisi
     * (rien si on annule). Enregistrée à part sur l'activité et défaite
     * après la réponse : appelable depuis un menu qui se ferme aussitôt.
     */
    fun saveAs(context: Context, name: String, mime: String, onCancel: (() -> Unit)? = null,
               onPicked: (Uri) -> Unit): Boolean {
        val activity = context.findActivity() ?: return false
        // Une fenêtre déjà ouverte et jamais refermée : sa demande est abandonnée.
        pendingCancel?.invoke()
        pendingPick = onPicked
        pendingCancel = onCancel
        val launcher = register(activity, mime)
        return try {
            launcher.launch(name)
            true
        } catch (e: Exception) {
            launcher.unregister()
            pendingPick = null
            pendingCancel = null
            Logger.warn("FILES", "Fenêtre d'enregistrement indisponible", e.message)
            toast(context, com.mxfia19.twitchunblock.core.AppState.t("m6_save_unavailable"))
            false
        }
    }

    /** Activité (re)créée : une fenêtre « Enregistrer sous » encore ouverte
     *  reprend sa clé, pour que la réponse arrive ici (MainActivity.onCreate). */
    fun reattach(activity: ComponentActivity) {
        if (pendingPick != null) register(activity, "*/*")
    }

    private fun register(activity: ComponentActivity, mime: String): ActivityResultLauncher<String> {
        val holder = arrayOfNulls<ActivityResultLauncher<String>>(1)
        val launcher = activity.activityResultRegistry.register(SAVE_KEY, ActivityResultContracts.CreateDocument(mime)) { uri ->
            holder[0]?.unregister()
            val pick = pendingPick
            val cancel = pendingCancel
            pendingPick = null
            pendingCancel = null
            // `onCancel` : fenêtre fermée sans choisir de fichier.
            if (uri != null) pick?.invoke(uri) else cancel?.invoke()
        }
        holder[0] = launcher
        return launcher
    }

    /** Télécharge `url` dans `target` (fichier choisi) ; faux en échec. */
    suspend fun copyUrl(context: Context, url: String, target: Uri): Boolean = withContext(Dispatchers.IO) {
        val ok = try {
            val request = Request.Builder().url(url).header("User-Agent", Config.USER_AGENT).build()
            Http.client.newCall(request).execute().use { r ->
                val body = r.body
                if (!r.isSuccessful || body == null) {
                    Logger.warn("FILES", "Téléchargement refusé", "HTTP ${r.code}")
                    false
                } else {
                    val out = context.contentResolver.openOutputStream(target, "w")
                    if (out == null) false else { out.use { body.byteStream().copyTo(it, 64 * 1024) }; true }
                }
            }
        } catch (e: Exception) {
            Logger.warn("FILES", "Téléchargement interrompu", e.message)
            false
        }
        if (!ok) discard(context, target)
        ok
    }

    /** Fichier choisi resté vide ou partiel après un échec : retiré (il
     *  restait dans le dossier, illisible). */
    fun discard(context: Context, target: Uri) {
        runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, target) }
            .onFailure { e -> Logger.warn("FILES", "Fichier partiel non retiré", "${e.javaClass.simpleName}: ${e.message}") }
    }

    fun toast(context: Context, text: String) {
        Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show()
    }
}

/** Activité derrière un contexte de Compose (LocalContext). */
fun Context.findActivity(): ComponentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    return null
}
