package com.example.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ScreenScanState {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _sessionCapturedCount = MutableStateFlow(0)
    val sessionCapturedCount: StateFlow<Int> = _sessionCapturedCount.asStateFlow()

    internal fun markStarted() {
        _sessionCapturedCount.value = 0
        _isRunning.value = true
    }

    internal fun incrementCaptured() {
        _sessionCapturedCount.value += 1
    }

    internal fun markStopped() {
        _isRunning.value = false
    }
}
