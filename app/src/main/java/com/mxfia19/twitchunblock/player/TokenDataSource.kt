package com.mxfia19.twitchunblock.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.mxfia19.twitchunblock.core.TokenGuard
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * Réseau du lecteur pour les adresses qui portent le jeton du proxy
 * (« tu ») : lues par OkHttp, dont TokenGuard contrôle les redirections.
 * DefaultHttpDataSource les suit toutes, vers n'importe quel hôte, sans
 * moyen de l'en empêcher ; il garde toutes les autres adresses (CDN de
 * Twitch, clips…), comme avant.
 */
@OptIn(UnstableApi::class)
class TokenDataSource private constructor(private val plain: DataSource, private val guarded: DataSource) : DataSource {
    private var current: DataSource? = null

    /** `client` : porte TokenGuard. */
    class Factory(private val plain: DataSource.Factory, client: OkHttpClient, userAgent: String) : DataSource.Factory {
        private val guarded = OkHttpDataSource.Factory(client).setUserAgent(userAgent)
        override fun createDataSource(): DataSource = TokenDataSource(plain.createDataSource(), guarded.createDataSource())
    }

    override fun addTransferListener(transferListener: TransferListener) {
        plain.addTransferListener(transferListener)
        guarded.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val url = dataSpec.uri.toString().toHttpUrlOrNull()
        val source = if (url != null && TokenGuard.carriesToken(url)) guarded else plain
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(current) { "Source non ouverte" }.read(buffer, offset, length)

    override fun getUri(): Uri? = current?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            current?.close()
        } finally {
            current = null
        }
    }
}
