package com.theneotic.vinylogue.core.network.doh

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.net.InetAddress

object DohNetworkModule {

    fun createDohClient(cacheDir: File? = null): OkHttpClient {
        val appCacheDir = cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".", "doh_cache")
        val bootstrapClient = OkHttpClient.Builder().build()

        val dnsOverHttps = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .build()

        return OkHttpClient.Builder()
            .dns(dnsOverHttps)
            .retryOnConnectionFailure(true)
            .build()
    }
}
