package com.mxfia19.twitchunblock.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.mxfia19.twitchunblock.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Réglages envoyés d'une app à l'autre : TwitchUnblock ↔ TU Test,
 * installées côte à côte sous des identifiants différents, donc avec des
 * données à part. Comme l'iPhone (BackupTransfer), sans lien à rallonge ni
 * presse-papiers :
 *
 * - Réglages → Sauvegarde : « Envoyer mes réglages à TU Test » (« … à
 *   TwitchUnblock » dans TU Test), seulement si l'autre app est installée
 *   (<queries> du manifeste) ;
 * - la sauvegarde (format de Backup, celui d'un fichier exporté) est écrite
 *   dans le cache, puis prêtée en lecture seule à l'autre app seule
 *   (FileProvider), qui s'ouvre par <schéma>://import-settings?v=1&from=… ;
 * - l'app qui reçoit lit le fichier (2 Mo au plus, Backup.readFrom) et
 *   demande toujours avant d'importer (Tout, Chaînes seulement, Annuler) :
 *   n'importe quelle app peut ouvrir un lien twitchunblock://, rien n'est
 *   repris sans un oui.
 *
 * Comme dans le fichier : jamais de jetons, de sessions ni de Worker
 * personnel. Interface du téléphone seulement (MainActivity, BackupRows).
 */
object SettingsTransfer {
    class Peer(val scheme: String, val pkg: String, val name: String)

    private const val HOST = "import-settings"

    /** Apps de la famille (build.gradle.kts : TU Test sur la branche de test). */
    private val apps = listOf(
        Peer("twitchunblock", "com.mxfia19.twitchunblock", "TwitchUnblock"),
        Peer("twitchunblock-test", "com.mxfia19.twitchunblock.test", "TU Test"),
    )
    private val others: List<Peer> get() = apps.filter { it.scheme != BuildConfig.APP_SCHEME }

    /** Réglages reçus, en attente du choix (TransferDialogs). */
    var pending by mutableStateOf<Backup.Pending?>(null)
    /** Réglages reçus illisibles : un avis. */
    var unreadable by mutableStateOf(false)

    /** Les autres apps de la famille installées : un bouton chacune. */
    fun targets(context: Context): List<Peer> =
        others.filter { context.packageManager.getLaunchIntentForPackage(it.pkg) != null }

    /** Envoie toute la sauvegarde à `peer` ; false : l'autre app ne s'ouvre pas. */
    suspend fun send(context: Context, peer: Peer): Boolean {
        val text = Backup.export(Backup.accountFollows())
        val file = withContext(Dispatchers.IO) {
            try {
                File(context.cacheDir, "transfer").apply { mkdirs() }.resolve("settings.json").apply { writeText(text) }
            } catch (e: Exception) {
                Logger.warn("BACKUP", "Envoi des réglages impossible", e.message)
                null
            }
        } ?: return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.transfer", file)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("${peer.scheme}://$HOST?v=1&from=${BuildConfig.APP_SCHEME}"))
                .setPackage(peer.pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Les droits de lecture valent aussi pour l'adresse jointe ici.
            intent.clipData = ClipData.newRawUri("", uri)
            context.startActivity(intent)
            Logger.info("BACKUP", "Réglages envoyés à une autre app", peer.name)
            true
        } catch (e: Exception) {
            Logger.warn("BACKUP", "L'autre app ne s'ouvre pas", "${peer.name} · ${NetFail.describe(e)}")
            false
        }
    }

    /** Lien <schéma>://import-settings reçu : true si c'en est un. La
     *  sauvegarde jointe n'est lue que si c'est le fichier prêté par une
     *  autre app de la famille (jamais un fichier de cette app-ci). */
    fun receive(context: Context, intent: Intent?, scope: CoroutineScope): Boolean {
        val link = intent?.data ?: return false
        if (link.scheme != BuildConfig.APP_SCHEME || link.host != HOST) return false
        val uri = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            ?.takeIf { u -> u.scheme == "content" && others.any { u.authority == "${it.pkg}.transfer" } }
        val app = context.applicationContext
        scope.launch {
            val read = uri?.let { Backup.readFrom(app, it) }?.let { Backup.read(it) }
            if (read == null) {
                Logger.warn("BACKUP", "Réglages reçus illisibles", if (uri == null) "fichier absent ou d'une autre app" else null)
                unreadable = true
            } else {
                Logger.info("BACKUP", "Réglages reçus d'une autre app")
                pending = read
            }
        }
        return true
    }
}
