package com.focusnet.app.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object VpnStateHolder {

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _currentAllowedPackage = MutableStateFlow<String?>(null)
    val currentAllowedPackage: StateFlow<String?> = _currentAllowedPackage.asStateFlow()

    private val _currentAllowedAppName = MutableStateFlow<String?>(null)
    val currentAllowedAppName: StateFlow<String?> = _currentAllowedAppName.asStateFlow()

    internal fun updateRunning(running: Boolean) {
        _isRunning.value = running
        if (!running) {
            _currentAllowedPackage.value = null
            _currentAllowedAppName.value = null
        }
    }

    internal fun updateAllowedApp(packageName: String?, appName: String?) {
        _currentAllowedPackage.value = packageName
        _currentAllowedAppName.value = appName
    }
}
