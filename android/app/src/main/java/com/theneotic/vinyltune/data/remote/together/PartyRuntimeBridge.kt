package com.theneotic.vinyltune.data.remote.together

import android.content.Context
import com.theneotic.vinyltune.VinyltuneApplication
import com.theneotic.vinyltune.ui.player.PartyUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Runtime bridge between [ListenTogetherServerConfig], [ListenTogether], and
 * the player layer's [PartyUi] contract.
 */
object PartyRuntimeBridge {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _protocolMode = MutableStateFlow(ListenTogetherProtocolMode.METRO_PROTOBUF)
    val protocolMode: StateFlow<ListenTogetherProtocolMode> = _protocolMode.asStateFlow()

    /** Active effective Listen Together server URL (custom or built-in default). */
    val serverUrl: String
        get() = ListenTogether.effectiveIdleServerBase().ifBlank { ListenTogether.defaultServer }

    /** Live [PartyUi] projection of [ListenTogether.state] for [com.theneotic.vinyltune.ui.player.PlayerHost]. */
    val partyUi: StateFlow<PartyUi> = ListenTogether.state
        .map(::mapStateToPartyUi)
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = mapStateToPartyUi(ListenTogether.state.value),
        )

    /** Maps a [ListenTogether.State] snapshot directly into [PartyUi]. */
    fun mapStateToPartyUi(state: ListenTogether.State = ListenTogether.state.value): PartyUi =
        PartyUi(
            inParty = state.inParty,
            controlsLocked = state.controlsLocked,
            members = state.members,
            you = state.you,
            code = state.code,
        )

    /**
     * Validates, persists, and applies the Listen Together server endpoint and
     * wire protocol mode to the live [ListenTogether] runtime.
     */
    fun applyServerConfig(
        context: Context,
        url: String,
        mode: ListenTogetherProtocolMode,
    ): ServerUrlValidationResult {
        val appContext = context.applicationContext
        val validation = ListenTogether.parseAndNormalizeServerUrl(url)
        if (validation !is ServerUrlValidationResult.Valid) {
            return validation
        }

        val normalized = validation.normalizedUrl
        val runtimeOverride = if (normalized == ListenTogether.defaultServer) "" else normalized

        ListenTogetherServerConfig.setServerUrl(appContext, normalized)
        ListenTogetherServerConfig.setProtocolMode(appContext, mode)
        _protocolMode.value = mode

        scope.launch {
            runCatching {
                VinyltuneApplication.awaitSingletonsReady()
                ListenTogether.setCustomServerUrl(runtimeOverride)
            }
        }
        return validation
    }

    /** Loads persisted [ListenTogetherServerConfig] values into the live runtime. */
    fun syncFromConfig(context: Context) {
        val appContext = context.applicationContext
        val savedUrl = ListenTogetherServerConfig.getServerUrl(appContext)
        val savedMode = ListenTogetherServerConfig.getProtocolMode(appContext)
        _protocolMode.value = savedMode

        val validation = ListenTogether.parseAndNormalizeServerUrl(savedUrl)
        if (validation is ServerUrlValidationResult.Valid) {
            val runtimeOverride = if (validation.normalizedUrl == ListenTogether.defaultServer) {
                ""
            } else {
                validation.normalizedUrl
            }
            scope.launch {
                runCatching {
                    VinyltuneApplication.awaitSingletonsReady()
                    ListenTogether.setCustomServerUrl(runtimeOverride)
                }
            }
        }
    }
}
