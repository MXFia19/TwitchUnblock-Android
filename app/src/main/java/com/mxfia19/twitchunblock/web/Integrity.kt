package com.mxfia19.twitchunblock.web

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.core.NetFail
import com.mxfia19.twitchunblock.core.long
import com.mxfia19.twitchunblock.core.parseJson
import com.mxfia19.twitchunblock.core.str
import com.mxfia19.twitchunblock.core.int
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Jeton « Client-Integrity » de Twitch, exigé par les mutations (coffres,
 * rachats, paris, votes, drops, suivre) : obtenu par twitch.tv lui-même,
 * dans une page cachée (le script anti-robots de Twitch y signe la
 * requête), puis réutilisé en natif jusqu'à son expiration (~1 h). Un seul
 * à la fois. Comme TwitchWebGQL.mintIntegrity (iOS).
 */
object Integrity {
    class Token(val token: String, val deviceId: String, val expiry: Long, val forToken: String)

    private lateinit var app: Context
    private val mutex = Mutex()
    @Volatile
    private var cached: Token? = null

    fun init(context: Context) {
        app = context.applicationContext
    }

    fun invalidate() {
        if (cached != null) Logger.trace("INTEGRITY", "Jeton d'intégrité oublié")
        cached = null
    }

    /** Dernier échec, et pour quelle session web (voir get). */
    @Volatile
    private var failedAt = 0L
    @Volatile
    private var failedFor: String? = null

    /** Jeton valide pour cette session web (fabriqué si besoin), ou null.
     *  `force` : geste de l'utilisateur (pari, vote, rachat, clip), toujours
     *  essayé. Sans lui (drops, coffres, lecture par le compte), pas de
     *  nouvelle page pendant 2 min après un échec pour la même session :
     *  Twitch qui refuse l'environnement en faisait relancer une (15 à 30 s)
     *  à chaque essai. */
    suspend fun get(webToken: String, force: Boolean = false): Token? = mutex.withLock {
        cached?.let { c ->
            if (c.forToken == webToken && c.expiry > System.currentTimeMillis() + 60_000) return@withLock c
        }
        if (!force && failedFor == webToken && System.currentTimeMillis() - failedAt < 120_000) {
            Logger.trace("INTEGRITY", "Jeton d'intégrité en pause", "échec il y a moins de 2 min")
            return@withLock null
        }
        Logger.info("INTEGRITY", "Jeton d'intégrité…", "page twitch.tv cachée, quelques secondes")
        val fresh = withTimeoutOrNull(30_000) { mint(webToken) }
        if (fresh == null) Logger.warn("INTEGRITY", "Jeton d'intégrité indisponible")
        else Logger.success("INTEGRITY", "Jeton d'intégrité obtenu")
        if (fresh == null) { failedAt = System.currentTimeMillis(); failedFor = webToken } else failedFor = null
        cached = fresh
        fresh
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun mint(webToken: String): Token? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val main = Handler(Looper.getMainLooper())
            // WebView indisponible (mise à jour par le Play Store en cours,
            // désactivée) : pas de jeton, plutôt qu'un plantage de l'app
            // (lecteur compris), comme WebSession.clearCookies.
            val web = try {
                WebView(app)
            } catch (e: Throwable) {
                Logger.warn("INTEGRITY", "WebView indisponible", e.javaClass.simpleName)
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            var finished = false
            var started = false

            fun finish(result: Token?) {
                if (finished) return
                finished = true
                main.post {
                    try {
                        web.stopLoading()
                        web.destroy()
                    } catch (e: Exception) {
                        Logger.warn("INTEGRITY", "Page cachée non détruite", NetFail.describe(e))
                    }
                }
                if (cont.isActive) cont.resume(result)
            }

            // Pont visible de toutes les frames de la page (pubs, iframes
            // tierces) : seule compte la réponse qui porte le secret du script.
            val secret = java.util.UUID.randomUUID().toString()
            try {
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.userAgentString = WebSession.UA
                web.addJavascriptInterface(IntegrityBridge(secret) { text -> main.post { finish(parse(text, webToken)) } }, "TUBridge")
            } catch (e: Throwable) {
                // Même cas : WebView remplacée pendant son réglage.
                Logger.warn("INTEGRITY", "WebView indisponible", e.javaClass.simpleName)
                finish(null)
                return@suspendCancellableCoroutine
            }

            fun request() {
                if (started || finished) return
                started = true
                // Jeton du compte dans le script : seulement sur une page de
                // twitch.tv, pas après une redirection vers un autre site.
                val host = Uri.parse(web.url ?: "").host
                if (!WebSession.isTwitchHost(host)) {
                    Logger.warn("INTEGRITY", "Page hors de twitch.tv", host)
                    finish(null)
                    return
                }
                // Identifiant d'appareil de twitch.tv (cookie unique_id) : le
                // jeton y est lié, les mutations l'enverront avec lui.
                val device = WebSession.cookies()["unique_id"]?.takeIf { it.isNotEmpty() } ?: WebSession.deviceId
                val js = """
                    (async () => {
                      try {
                        const r = await fetch('https://gql.twitch.tv/integrity', { method: 'POST', headers: {
                          'Client-ID': ${JSONObject.quote(WebSession.CLIENT_ID)},
                          'Authorization': ${JSONObject.quote("OAuth $webToken")},
                          'X-Device-Id': ${JSONObject.quote(device)} } });
                        const body = await r.text();
                        TUBridge.done(${JSONObject.quote(secret)}, JSON.stringify({ status: r.status, body: body, device: ${JSONObject.quote(device)} }));
                      } catch (e) {
                        TUBridge.done(${JSONObject.quote(secret)}, JSON.stringify({ error: String(e) }));
                      }
                    })();
                """.trimIndent()
                web.evaluateJavascript(js, null)
            }

            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    Logger.debug("INTEGRITY", "Page cachée chargée", NetFail.safeUrl(url))
                    // Le script anti-robots de twitch.tv se met en place après
                    // le chargement : 3 s avant la requête.
                    main.postDelayed({ request() }, 3_000)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        Logger.warn("INTEGRITY", "Page cachée en échec",
                            "${error.errorCode} ${error.description} · ${NetFail.safeUrl(request.url.toString())}")
                    }
                    super.onReceivedError(view, request, error)
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (request.isForMainFrame) {
                        Logger.warn("INTEGRITY", "Page cachée refusée",
                            "HTTP ${errorResponse.statusCode} · ${NetFail.safeUrl(request.url.toString())}")
                    }
                    super.onReceivedHttpError(view, request, errorResponse)
                }
            }
            // Erreurs de la console de la page : les 10 premières au journal,
            // la suite au journal détaillé (twitch.tv en écrit beaucoup).
            var consoleErrors = 0
            web.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                    if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        val text = NetFail.noIp(Logger.scrub(consoleMessage.message() ?: "")).take(300)
                        val where = "${NetFail.safeUrl(consoleMessage.sourceId() ?: "")}:${consoleMessage.lineNumber()}"
                        if (++consoleErrors <= 10) Logger.debug("INTEGRITY", "Erreur de la console", "$text · $where")
                        else Logger.trace("INTEGRITY", "Erreur de la console", "$text · $where")
                    }
                    return super.onConsoleMessage(consoleMessage)
                }
            }
            // Page jamais finie (réseau lent) : la requête part quand même.
            main.postDelayed({
                if (!started && !finished) Logger.debug("INTEGRITY", "Page cachée lente : requête sans attendre sa fin")
                request()
            }, 15_000)
            main.postDelayed({
                if (!finished) Logger.warn("INTEGRITY", "Pas de réponse de la page cachée en 28 s")
                finish(null)
            }, 28_000)
            cont.invokeOnCancellation { main.post { finish(null) } }
            web.loadUrl("https://www.twitch.tv/")
        }
    }

    private fun parse(text: String, webToken: String): Token? {
        val outer = parseJson(text)
        if (outer == null) {
            Logger.warn("INTEGRITY", "Réponse de la page illisible", "${text.length} caractères")
            return null
        }
        outer.str("error")?.let {
            Logger.warn("INTEGRITY", "Requête refusée", it)
            return null
        }
        val status = outer.int("status") ?: 0
        val body = parseJson(outer.str("body"))
        val token = body?.str("token")
        if (status != 200 || token.isNullOrEmpty()) {
            Logger.warn("INTEGRITY", "Réponse inattendue", "HTTP $status")
            return null
        }
        val expiry = body.long("expiration")?.takeIf { it > System.currentTimeMillis() }
            ?: (System.currentTimeMillis() + 30 * 60_000L)
        return Token(token, outer.str("device") ?: WebSession.deviceId, expiry, webToken)
    }
}

/** Réponse de la page cachée (appelée par son script, hors du fil principal).
 *  Sans le secret du script injecté (appel d'une autre frame) : ignorée. */
class IntegrityBridge(private val secret: String, private val onDone: (String) -> Unit) {
    @JavascriptInterface
    fun done(key: String, text: String) {
        if (key == secret) onDone(text)
    }
}
