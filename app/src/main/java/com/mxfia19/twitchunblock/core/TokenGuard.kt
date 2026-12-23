package com.mxfia19.twitchunblock.core

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Redirections d'une adresse qui porte le jeton du proxy (« tu ») : suivies
 * seulement vers le même serveur, ou entre nos serveurs. Sinon la réponse 3xx
 * revient telle quelle : le serveur pourrait recopier l'adresse, jeton
 * compris, dans la nouvelle. Posé en intercepteur réseau (il voit chaque
 * étape) sur Http.client et donc sur tous ceux qui en dérivent, dont celui du
 * lecteur (TokenDataSource). Les autres adresses ne changent pas. Comme
 * ProxyToken.staysHome de l'iPhone.
 */
class TokenGuard(private val isOurs: (HttpUrl) -> Boolean) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code !in 300..399) return response
        // L'adresse demandée au départ, ou celle de cette étape si le jeton
        // n'est arrivé qu'en chemin.
        val from = listOf(chain.call().request().url, chain.request().url).firstOrNull { carriesToken(it) } ?: return response
        val location = response.header("Location") ?: return response
        val target = chain.request().url.resolve(location)
        if (target != null && staysHome(from, target)) return response
        // Sans « Location », OkHttp ne suit pas.
        return response.newBuilder().removeHeader("Location").build()
    }

    /** `to`, atteinte par redirection depuis `from`, partage-t-elle son jeton ?
     *  Nos serveurs entre eux ; un autre (Worker personnel) avec lui-même
     *  seulement, ou s'il passe en https sur le même hôte. */
    fun staysHome(from: HttpUrl, to: HttpUrl): Boolean {
        if (isOurs(from) || isOurs(to)) return isOurs(from) && isOurs(to)
        if (from.host != to.host) return false
        return (from.scheme == to.scheme && from.port == to.port) || (to.isHttps && !from.isHttps)
    }

    companion object {
        fun carriesToken(url: HttpUrl): Boolean = "tu" in url.queryParameterNames

        /** `url` est-elle sur le serveur de `base` (protocole, hôte et port) ? */
        fun sameServer(url: HttpUrl, base: HttpUrl): Boolean =
            url.scheme == base.scheme && url.host == base.host && url.port == base.port
    }
}
