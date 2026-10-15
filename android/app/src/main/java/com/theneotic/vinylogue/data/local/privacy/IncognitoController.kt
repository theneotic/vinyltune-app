package com.theneotic.vinylogue.data.local.privacy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object IncognitoController {
    private val _isIncognito = MutableStateFlow(false)
    val isIncognito = _isIncognito.asStateFlow()

    fun toggleIncognito() {
        _isIncognito.value = !_isIncognito.value
    }

    fun setIncognito(enabled: Boolean) {
        _isIncognito.value = enabled
    }

    fun shouldRecordHistory(): Boolean = !_isIncognito.value
    fun shouldScrobble(): Boolean = !_isIncognito.value
}
