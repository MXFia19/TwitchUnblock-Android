package com.mxfia19.twitchunblock.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mxfia19.twitchunblock.core.AppState
import com.mxfia19.twitchunblock.core.Logger
import com.mxfia19.twitchunblock.web.WebSession
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Ce qui s'est passé sur la page de connexion, pour le journal : compteurs
 *  (pas plus de lignes que nécessaire) et état du moteur web. */
private class WebLoginTrace {
    var consoleErrors = 0
    var resourceErrors = 0
    var pageStartedAt = 0L
    var slowWarned = false
    var disposed = false
    var pages = 0
}

/** Hôte + chemin, sans paramètres ni fragment (jetons possibles) : 120
 *  caractères au plus. */
private fun bareUrl(url: String?): String {
    if (url.isNullOrEmpty()) return "?"
    return try {
        val u = Uri.parse(url)
        ((u.host ?: "") + (u.path ?: "")).ifEmpty { "?" }.take(120)
    } catch (e: Exception) {
        "?"
    }
}

private fun chromeVersion(ua: String?): String =
    ua?.let { Regex("Chrome/([0-9.]+)").find(it)?.groupValues?.get(1) } ?: "?"

/** Moteur web de l'appareil et identité annoncée à twitch.tv. */
private fun webEngineInfo(ctx: Context): String {
    val real = try { WebSettings.getDefaultUserAgent(ctx) } catch (e: Exception) { null }
    val pkg = if (Build.VERSION.SDK_INT >= 26) {
        try { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } } catch (e: Exception) { null }
    } else null
    return "moteur web ${pkg ?: "?"} · Chrome ${chromeVersion(real)} réel, ${chromeVersion(WebSession.UA)} annoncé · Android ${Build.VERSION.RELEASE}"
}

/** Ce que la page montre (sans rien de personnel : titre, tailles, et un
 *  court extrait seulement si la page est presque vide). */
private const val PAGE_PROBE = "(function(){try{var b=document.body;var t=b?(b.innerText||''):'';" +
    "return {title:(document.title||'').slice(0,80),text:t.length," +
    "inputs:document.querySelectorAll('input').length,frames:document.querySelectorAll('iframe').length," +
    "nodes:document.getElementsByTagName('*').length,ready:document.readyState," +
    "snippet:t.length<400?t.replace(/\\s+/g,' ').trim().slice(0,120):''};}catch(e){return {err:String(e).slice(0,120)};}})()"

/** `page` : la page regardée (une plus récente a sa propre sonde) ;
 *  `again` : sans champ, regardée une 2e fois avant de le noter en erreur
 *  (Twitch construit sa page en plusieurs fois, et la recharge souvent). */
private fun probePage(view: WebView, trace: WebLoginTrace, page: Int, again: Boolean, done: () -> Boolean) {
    if (trace.disposed || done() || trace.pages != page) return
    val where = bareUrl(view.url)
    try {
        view.evaluateJavascript(PAGE_PROBE) { result ->
            if (trace.disposed || done() || trace.pages != page) return@evaluateJavascript
            try {
                val o = JSONObject(result ?: "null")
                if (o.has("err")) {
                    Logger.warn("WEB", "Page de connexion illisible", "${o.optString("err")} · $where")
                    return@evaluateJavascript
                }
                val inputs = o.optInt("inputs")
                val snippet = o.optString("snippet")
                val detail = "« ${o.optString("title")} » · ${o.optInt("text")} car. · $inputs champ(s) · " +
                    "${o.optInt("frames")} cadre(s) · ${o.optInt("nodes")} éléments · ${o.optString("ready")} · $where" +
                    (if (snippet.isNotEmpty()) " · « $snippet »" else "")
                // Sans champ, la page ne permet pas de se connecter : en
                // erreur, pour partir avec un signalement (après un 2e regard).
                if (inputs == 0 && again) {
                    Logger.trace("WEB", "Page de connexion sans champ pour l'instant", detail)
                    view.postDelayed({ probePage(view, trace, page, false, done) }, 6_000)
                } else if (inputs == 0) Logger.warn("WEB", "Page de connexion sans champ", detail)
                else Logger.info("WEB", "Page de connexion affichée", detail)
            } catch (e: Exception) {
                Logger.warn("WEB", "Page de connexion illisible", "${e.javaClass.simpleName}: ${e.message} · $where")
            }
        }
    } catch (e: Exception) {
        Logger.warn("WEB", "Page de connexion illisible", "${e.javaClass.simpleName}: ${e.message} · $where")
    }
}

/**
 * Connexion à twitch.tv dans l'app : la session web (cookie « auth-token »)
 * est prise dès qu'elle apparaît. Un autre compte que celui de l'app est
 * refusé (cookies effacés, page rechargée). Comme TwitchWebAuthManager (iOS).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginScreen(nav: Navigator) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    val trace = remember { WebLoginTrace() }
    // Moteur web planté : une nouvelle WebView à « Réessayer ».
    var attempt by remember { mutableStateOf(0) }
    var engineGone by remember { mutableStateOf(false) }

    fun check() {
        if (done) return
        val cookies = WebSession.cookies()
        val token = cookies["auth-token"]?.takeIf { it.length >= 20 } ?: return
        val login = cookies["login"]?.lowercase()
        val app = AppState.user?.login?.lowercase()
        if (app != null && login != null && login != app) {
            // Autre compte : refusé, on repart d'une page de connexion vide.
            Logger.warn("WEB", "Connexion refusée : autre compte", "@$login ≠ @$app")
            wrong = login
            WebSession.clearCookies()
            web?.loadUrl("https://www.twitch.tv/login")
            return
        }
        done = true
        WebSession.save(token, login)
        nav.pop()
    }

    // Cookie posé sans changement de page (connexion en un écran) : relu
    // régulièrement.
    LaunchedEffect(Unit) {
        while (!done) {
            delay(1_200)
            check()
            // Page toujours en chargement : noté une fois par page.
            if (loading && !trace.slowWarned && trace.pageStartedAt > 0 &&
                SystemClock.elapsedRealtime() - trace.pageStartedAt > 20_000) {
                trace.slowWarned = true
                Logger.warn("WEB", "Page de connexion toujours en chargement après 20 s", bareUrl(web?.url))
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            trace.disposed = true
            Logger.info("WEB", "Page de connexion fermée",
                (if (done) "session prise" else "sans session") + " · ${trace.pages} page(s) · " +
                    "${trace.consoleErrors} erreur(s) de la page · ${trace.resourceErrors} ressource(s) en erreur")
            web?.stopLoading()
            web?.destroy()
        }
    }

    Column(Modifier.fillMaxSize().background(TU.bg).imePadding()) {
        PageHeader(AppState.t("account_web"), nav)
        Text(AppState.t("web_login_sub"), color = TU.muted, fontSize = 13.sp,
             modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        wrong?.let { w ->
            val a = AppState.user?.login ?: ""
            Text(AppState.t("web_wrong_account").replace("{w}", w).replace("{a}", a), color = TU.danger, fontSize = 13.sp,
                 modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            key(attempt) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            // Toute la place, pas « hauteur du contenu » (défaut d'une vue
                            // dans Compose) : le moteur web donnait alors à la page une hauteur
                            // nulle, et celle de Twitch s'affichait vide (formulaire hors de vue).
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = WebSession.UA
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            Logger.info("WEB", "Page de connexion ouverte",
                                webEngineInfo(ctx) + (if (attempt > 0) " · essai ${attempt + 1}" else ""))
                            webChromeClient = object : WebChromeClient() {
                                // Erreurs du JavaScript de la page (15 au plus par écran).
                                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR && trace.consoleErrors < 15) {
                                        trace.consoleErrors++
                                        Logger.warn("WEB", "Erreur de la page de connexion",
                                            "${m.message().take(300)} · ${bareUrl(m.sourceId())}:${m.lineNumber()}")
                                    }
                                    return false
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                // Hors de twitch.tv (liens de la page, pubs) : ouvert à
                                // l'extérieur, pas dans la page qui porte la session.
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    if (!request.isForMainFrame || WebSession.isTwitchHost(request.url.host)) return false
                                    try {
                                        view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                    } catch (e: Exception) {
                                        // Aucune app pour ce lien : il n'est pas ouvert.
                                    }
                                    return true
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    loading = true
                                    trace.pages++
                                    trace.pageStartedAt = SystemClock.elapsedRealtime()
                                    trace.slowWarned = false
                                    Logger.info("WEB", "Connexion : page demandée", bareUrl(url))
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    loading = false
                                    val ms = if (trace.pageStartedAt > 0) SystemClock.elapsedRealtime() - trace.pageStartedAt else -1
                                    Logger.info("WEB", "Connexion : page chargée", "${bareUrl(url)} · $ms ms")
                                    check()
                                    // La page de Twitch se construit après son
                                    // chargement : regardée 6 s plus tard.
                                    val page = trace.pages
                                view.postDelayed({ probePage(view, trace, page, true) { done } }, 6_000)
                                }

                                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                    if (request.isForMainFrame) {
                                        Logger.warn("WEB", "Connexion : page non chargée",
                                            "${error.errorCode} ${error.description} · ${bareUrl(request.url.toString())}")
                                        failed = true
                                        loading = false
                                    } else {
                                        Logger.trace("WEB", "Connexion : ressource non chargée",
                                            "${error.errorCode} ${error.description} · ${bareUrl(request.url.toString())}")
                                    }
                                }

                                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                                    val what = "${errorResponse.statusCode} · ${bareUrl(request.url.toString())}"
                                    if (request.isForMainFrame) {
                                        Logger.warn("WEB", "Connexion : page refusée par le serveur", what)
                                    } else if (trace.resourceErrors < 10) {
                                        trace.resourceErrors++
                                        Logger.warn("WEB", "Connexion : ressource refusée par le serveur", what)
                                    }
                                }

                                // Moteur web planté ou arrêté par Android : sans
                                // ce retour, toute l'app se fermerait.
                                @RequiresApi(26)
                                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                    Logger.error("WEB", "Moteur de la page de connexion arrêté",
                                        if (detail.didCrash()) "planté" else "arrêté par Android (mémoire)")
                                    if (web === view) web = null
                                    try { view.destroy() } catch (e: Exception) { }
                                    engineGone = true
                                    failed = true
                                    loading = false
                                    return true
                                }
                            }
                            loadUrl("https://www.twitch.tv/login")
                            web = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (failed) {
                Column(Modifier.fillMaxSize().background(TU.bg).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(AppState.t("web_load_failed"), color = TU.text, fontSize = 15.sp)
                    Button(onClick = {
                               failed = false
                               if (engineGone) {
                                   engineGone = false
                                   attempt++
                               } else {
                                   web?.loadUrl("https://www.twitch.tv/login")
                               }
                           },
                           colors = ButtonDefaults.buttonColors(containerColor = TU.primary),
                           modifier = Modifier.padding(top = 12.dp)) { Text(AppState.t("retry")) }
                }
            } else if (loading) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = TU.primary)
                    Text(AppState.t("web_loading"), color = TU.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
