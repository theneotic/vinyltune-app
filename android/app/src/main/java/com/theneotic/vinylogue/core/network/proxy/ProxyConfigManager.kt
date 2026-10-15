package com.theneotic.vinylogue.core.network.proxy

import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.net.InetSocketAddress
import java.net.Proxy

enum class ProxyType {
    NONE,
    HTTP,
    SOCKS5
}

data class ProxyConfiguration(
    val type: ProxyType = ProxyType.NONE,
    val host: String = "",
    val port: Int = 8080,
    val username: String? = null,
    val password: String? = null
)

object ProxyConfigManager {
    @Volatile
    var currentConfig = ProxyConfiguration()
        private set

    fun updateConfig(config: ProxyConfiguration) {
        currentConfig = config
    }

    fun applyToClientBuilder(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        val config = currentConfig
        if (config.type == ProxyType.NONE || config.host.isBlank()) {
            return builder
        }

        val proxy = when (config.type) {
            ProxyType.HTTP -> Proxy(Proxy.Type.HTTP, InetSocketAddress(config.host, config.port))
            ProxyType.SOCKS5 -> Proxy(Proxy.Type.SOCKS, InetSocketAddress(config.host, config.port))
            ProxyType.NONE -> Proxy.NO_PROXY
        }

        builder.proxy(proxy)

        if (!config.username.isNullOrBlank() && !config.password.isNullOrBlank()) {
            val authenticator = object : Authenticator {
                override fun authenticate(route: Route?, response: Response): Request? {
                    val credential = Credentials.basic(config.username, config.password)
                    return response.request.newBuilder()
                        .header("Proxy-Authorization", credential)
                        .build()
                }
            }
            builder.proxyAuthenticator(authenticator)
        }

        return builder
    }
}
