package com.zhizhi.app.service

import android.accessibilityservice.AccessibilityService
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.zhizhi.app.ZhiZhiApp

class VideoMonitorService : AccessibilityService() {

    private lateinit var overlayController: OverlayController
    private lateinit var sessionManager: SessionManager

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlayController = OverlayController(this)
        sessionManager = SessionManager(
            context = this,
            overlayController = overlayController,
            onGoHome = { performGlobalAction(GLOBAL_ACTION_HOME) }
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ignore own overlays, SystemUI (notification shade, volume, control center), and keyboards
        if (pkg == packageName || pkg == SYSTEM_UI_PACKAGE || isInputMethod(pkg)) {
            return
        }

        // Check overlay permission before showing windows
        if (!Settings.canDrawOverlays(this)) return

        val prefs = ZhiZhiApp.instance.prefs
        if (prefs.isMonitored(pkg)) {
            sessionManager.onMonitoredAppEntered(pkg)
        } else {
            sessionManager.onLeftMonitoredApp()
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (::sessionManager.isInitialized) {
            sessionManager.finalizeSession()
        }
        super.onDestroy()
    }

    private fun isInputMethod(packageName: String): Boolean {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    companion object {
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
