package com.example.myapplication.ui.assistant

import android.webkit.JavascriptInterface

/**
 * Interfaz que permite que el código JavaScript del WebView de Retell
 * envíe eventos hacia Android.
 */
class RetellBridge(
    private val onAgentStartTalking: () -> Unit,
    private val onAgentStopTalking: () -> Unit,
    private val onCallEnded: () -> Unit,
    private val onError: (String) -> Unit
) {
    @JavascriptInterface
    fun agentStartedTalking() {
        onAgentStartTalking()
    }

    @JavascriptInterface
    fun agentStoppedTalking() {
        onAgentStopTalking()
    }

    @JavascriptInterface
    fun callEnded() {
        onCallEnded()
    }

    @JavascriptInterface
    fun callError(message: String) {
        onError(message)
    }
}
