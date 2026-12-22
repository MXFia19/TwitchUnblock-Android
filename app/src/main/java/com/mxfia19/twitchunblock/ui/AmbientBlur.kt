package com.mxfia19.twitchunblock.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.mxfia19.twitchunblock.core.Logger

/**
 * Fond flou en plein écran (Paramètres → Lecteur, coupé par défaut) : les
 * bandes noires autour de la vidéo laissent place à une copie floutée et
 * agrandie de l'image, comme le « mode ambiant » d'autres lecteurs.
 *
 * ExoPlayer ne rend la vidéo que sur une seule surface : pas de seconde vue
 * qui jouerait la même image. Une petite capture de l'image (PixelCopy,
 * 96 px de large : la copie et la mise à l'échelle se font sur le GPU) est
 * prise dix fois par seconde pendant la lecture (une fois par seconde en
 * pause), sur un fil à part : ni la lecture ni le fil principal n'attendent.
 * Elle est posée derrière la vidéo, étirée à tout le lecteur, assombrie et
 * floutée par RenderEffect (Android 12 et plus ; avant, pas de fond flou).
 * Le flou très large rend les dix images par seconde fluides à l'œil.
 *
 * Rien n'est capturé quand l'image remplit déjà le lecteur (pas de bandes),
 * en économie d'énergie, lecteur détaché. VideoSurface ne l'allume qu'en
 * plein écran (paysage), avec les commandes : ni en image dans l'image, ni
 * dans le mini-lecteur, ni sur la TV, ni avec « Remplir l'écran ».
 */
@OptIn(UnstableApi::class)
class AmbientBackdrop(private val host: PlayerView) {
    private val main = Handler(Looper.getMainLooper())
    private val density = host.resources.displayMetrics.density
    private val image = ImageView(host.context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.GONE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        // Assombri : le fond reste un fond, la vidéo garde l'œil.
        setColorFilter(Color.argb(110, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
    }

    /** Demandé par VideoSurface (réglage, plein écran, Android 12 et plus). */
    private var wanted = false
    private var looping = false
    /** Une capture en cours sur le fil à part : pas de seconde par-dessus. */
    private var busy = false
    /** Captures refusées d'affilée (avant la première image, surface qui
     *  change : passager ; en continu : pilote ou contenu protégé). */
    private var failures = 0
    private var failureTold = false
    private var powerSave = false
    private var powerReadAt = 0L
    private val tick = Runnable { step() }

    init {
        // Derrière tout le reste du lecteur : la surface de la vidéo, posée
        // par-dessus, laisse voir l'image ; le fond n'apparaît que dans les bandes.
        host.addView(image, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT))
        if (Build.VERSION.SDK_INT >= 31) {
            val radius = BLUR_DP * density
            image.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        }
    }

    /** Relu à chaque recomposition du lecteur (VideoSurface). */
    fun setEnabled(on: Boolean) {
        val ok = on && Build.VERSION.SDK_INT >= 31
        if (on && !ok && !unsupportedTold) {
            unsupportedTold = true
            Logger.info("PLAYER", "Fond flou indisponible", "Android 12 ou plus")
        }
        if (ok == wanted) return
        wanted = ok
        Logger.trace("PLAYER", if (ok) "Fond flou : allumé" else "Fond flou : éteint")
        if (ok) resume() else stop()
    }

    /** Lecteur rattaché à l'écran (ou fond flou rallumé) : les captures reprennent. */
    fun resume() {
        if (!wanted || looping || !host.isAttachedToWindow) return
        looping = true
        main.post(tick)
    }

    /** Lecteur retiré ou fond flou éteint : plus de capture, plus d'image gardée. */
    fun stop() {
        looping = false
        main.removeCallbacks(tick)
        image.visibility = View.GONE
        image.setImageDrawable(null)
    }

    private fun step() {
        if (!looping) return
        if (!wanted || !host.isAttachedToWindow) {
            stop()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - powerReadAt > 2_000) {
            powerReadAt = now
            val saver = (host.context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
            if (saver != powerSave) {
                powerSave = saver
                if (saver) Logger.info("PLAYER", "Fond flou coupé : économie d'énergie")
                else Logger.trace("PLAYER", "Fond flou repris : économie d'énergie coupée")
            }
        }
        val surface = host.videoSurfaceView as? SurfaceView
        // Cadre de l'image (au format de la vidéo, centré) : plus petit que le
        // lecteur, il reste des bandes à remplir.
        val frame = surface?.parent as? View
        val slop = 2f * density
        val bars = frame != null && host.width > 0 && host.height > 0 &&
            (host.width - frame.width > slop || host.height - frame.height > slop)
        if (surface == null && !failureTold) {
            failureTold = true
            Logger.warn("PLAYER", "Fond flou indisponible", "pas de surface vidéo à capturer")
        }
        if (powerSave || surface == null || !bars || surface.width <= 0 || surface.height <= 0 || failures >= MAX_FAILURES) {
            image.visibility = View.GONE
            // Refusée en continu : un essai de temps en temps seulement.
            if (failures >= MAX_FAILURES && surface != null && bars && !powerSave && !busy) capture(surface)
            main.postDelayed(tick, if (failures >= MAX_FAILURES) 3_000L else 1_000L)
            return
        }
        if (!busy) capture(surface)
        main.postDelayed(tick, if (host.player?.isPlaying == true) FRAME_MS else 1_000L)
    }

    private fun capture(view: SurfaceView) {
        val surface = view.holder.surface
        if (surface == null || !surface.isValid || view.width <= 0) return
        val w = CAPTURE_WIDTH
        val h = (w.toLong() * view.height / view.width).toInt().coerceIn(8, 4 * CAPTURE_WIDTH)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        busy = true
        Capture.handler.post {
            try {
                PixelCopy.request(surface, bitmap, PixelCopy.OnPixelCopyFinishedListener { result ->
                    main.post { done(bitmap, result) }
                }, Capture.handler)
            } catch (e: Exception) {
                // Surface libérée entre-temps (changement de source, lecteur retiré).
                main.post { done(null, -1) }
            }
        }
    }

    private fun done(bitmap: Bitmap?, result: Int) {
        busy = false
        if (!looping || !wanted) return
        if (bitmap != null && result == PixelCopy.SUCCESS) {
            if (failures >= MAX_FAILURES) Logger.trace("PLAYER", "Fond flou : capture de nouveau acceptée")
            failures = 0
            image.setImageBitmap(bitmap)
            if (image.visibility != View.VISIBLE) image.visibility = View.VISIBLE
            return
        }
        failures++
        if (failures == MAX_FAILURES) {
            image.visibility = View.GONE
            if (!failureTold) {
                failureTold = true
                Logger.warn("PLAYER", "Fond flou indisponible : capture de l'image refusée", "code $result")
            }
        }
    }

    /** Fil des captures, commun à tous les lecteurs ; arrêté avec l'app. */
    private object Capture {
        val handler: Handler by lazy { Handler(HandlerThread("TU-ambient-blur").apply { start() }.looper) }
    }

    private companion object {
        /** Largeur de la capture (px) : le flou efface tout détail plus fin. */
        const val CAPTURE_WIDTH = 96
        /** Intervalle des captures pendant la lecture (ms). */
        const val FRAME_MS = 100L
        /** Rayon du flou (dp). */
        const val BLUR_DP = 36f
        /** Captures refusées d'affilée avant de le dire et de ralentir. */
        const val MAX_FAILURES = 30
        /** « Android 12 ou plus » dit une fois par lancement. */
        var unsupportedTold = false
    }
}
