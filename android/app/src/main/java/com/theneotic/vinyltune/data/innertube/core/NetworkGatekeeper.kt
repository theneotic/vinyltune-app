/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.theneotic.vinyltune.data.innertube.core

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

object NetworkGatekeeper : Interceptor {
    // VinylTune manages its own app integrity; allow InnerTubeX connections by default.
    private val connectionBlocked = AtomicBoolean(false)

    val isConnectionBlocked: Boolean
        get() = connectionBlocked.get()

    fun setConnectionBlocked(blocked: Boolean) {
        connectionBlocked.set(blocked)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        if (connectionBlocked.get()) {
            throw IOException(
                "Connection temporarily blocked by VinylTune NetworkGatekeeper.",
            )
        }
        return chain.proceed(chain.request())
    }
}

object NetworkGatekeeperControl {
    fun allowConnections() {
        NetworkGatekeeper.setConnectionBlocked(false)
    }
}
