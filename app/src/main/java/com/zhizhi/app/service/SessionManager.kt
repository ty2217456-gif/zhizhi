package com.zhizhi.app.service

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.zhizhi.app.ZhiZhiApp
import com.zhizhi.app.data.WatchSession
import com.zhizhi.app.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Core session state machine:
 * - IDLE: no active session
 * - PROMPTING: intent prompt overlay is visible
 * - ACTIVE: inside monitored video app with floating capsule visible
 * - PAUSED_WAIT_RESUME: left video app, waiting up to 1 minute to resume or finalize
 */
class SessionManager(
    private val context: Context,
    private val overlayController: OverlayController,
    private val onGoHome: () -> Unit
) {
    enum class State { IDLE, PROMPTING, ACTIVE, PAUSED_WAIT_RESUME }

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var state: State = State.IDLE
    private var currentPackage: String? = null
    private var currentAppName: String = ""
    private var currentPurpose: String = ""
    private var sessionStartWallMs: Long = 0L
    private var sessionStartElapsedMs: Long = 0L
    private var accumulatedElapsedMs: Long = 0L
    private var lastLeaveElapsedMs: Long = 0L
    private var lastReminderStep: Int = 0

    private val leaveDebounceRunnable = Runnable {
        if (state == State.ACTIVE) {
            pauseSession()
        } else if (state == State.PROMPTING) {
            overlayController.hidePrompt()
            state = State.IDLE
            currentPackage = null
        }
    }

    private val finalizeRunnable = Runnable {
        if (state == State.PAUSED_WAIT_RESUME) {
            finalizeSession()
        }
    }

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (state != State.ACTIVE) return
            val elapsed = getCurrentElapsedMs()
            val step = (elapsed / TEN_MINUTES_MS).toInt()
            val prefs = ZhiZhiApp.instance.prefs

            val triggeredNewStep = prefs.remindEvery10Min && step > lastReminderStep
            if (triggeredNewStep) {
                lastReminderStep = step
            }

            overlayController.updateCapsule(
                purpose = currentPurpose,
                elapsedMs = elapsed,
                colorStage = if (prefs.remindEvery10Min && prefs.remindColorChange) step else 0,
                shouldVibrate = triggeredNewStep && prefs.remindVibrate
            )
            handler.postDelayed(this, 1000L)
        }
    }

    fun onMonitoredAppEntered(packageName: String) {
        handler.removeCallbacks(leaveDebounceRunnable)

        when (state) {
            State.ACTIVE -> {
                if (currentPackage == packageName) return
                finalizeSession()
                showPromptFor(packageName)
            }
            State.PAUSED_WAIT_RESUME -> {
                val awayMs = SystemClock.elapsedRealtime() - lastLeaveElapsedMs
                if (currentPackage == packageName && awayMs < RESUME_GRACE_MS) {
                    handler.removeCallbacks(finalizeRunnable)
                    resumeSession()
                } else {
                    handler.removeCallbacks(finalizeRunnable)
                    finalizeSession()
                    showPromptFor(packageName)
                }
            }
            State.PROMPTING -> {
                if (currentPackage != packageName) {
                    showPromptFor(packageName)
                }
            }
            State.IDLE -> {
                showPromptFor(packageName)
            }
        }
    }

    fun onLeftMonitoredApp() {
        if (state == State.ACTIVE || state == State.PROMPTING) {
            handler.removeCallbacks(leaveDebounceRunnable)
            handler.postDelayed(leaveDebounceRunnable, LEAVE_DEBOUNCE_MS)
        }
    }

    private fun showPromptFor(packageName: String) {
        currentPackage = packageName
        currentAppName = resolveAppName(packageName)
        state = State.PROMPTING

        overlayController.hideCapsule()
        overlayController.showPrompt(
            appName = currentAppName,
            onConfirm = { purpose ->
                startSession(purpose.ifBlank { "未填写" })
            },
            onCancel = {
                overlayController.hidePrompt()
                state = State.IDLE
                currentPackage = null
                onGoHome()
            }
        )
    }

    private fun startSession(purpose: String) {
        currentPurpose = purpose
        sessionStartWallMs = System.currentTimeMillis()
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
        accumulatedElapsedMs = 0L
        lastReminderStep = 0
        state = State.ACTIVE

        overlayController.hidePrompt()
        overlayController.showCapsule(
            purpose = currentPurpose,
            elapsedMs = 0L,
            onDone = {
                finalizeSession()
                onGoHome()
            },
            onChangePurpose = {
                val pkg = currentPackage ?: return@showCapsule
                overlayController.showPrompt(
                    appName = currentAppName,
                    initialText = currentPurpose,
                    onConfirm = { newPurpose ->
                        currentPurpose = newPurpose.ifBlank { currentPurpose }
                        overlayController.hidePrompt()
                        overlayController.updateCapsule(
                            purpose = currentPurpose,
                            elapsedMs = getCurrentElapsedMs(),
                            colorStage = if (ZhiZhiApp.instance.prefs.remindEvery10Min &&
                                ZhiZhiApp.instance.prefs.remindColorChange
                            ) lastReminderStep else 0,
                            shouldVibrate = false
                        )
                    },
                    onCancel = {
                        overlayController.hidePrompt()
                    }
                )
            }
        )

        handler.removeCallbacks(tickerRunnable)
        handler.post(tickerRunnable)
    }

    private fun pauseSession() {
        val nowElapsed = SystemClock.elapsedRealtime()
        accumulatedElapsedMs += (nowElapsed - sessionStartElapsedMs).coerceAtLeast(0L)
        lastLeaveElapsedMs = nowElapsed
        state = State.PAUSED_WAIT_RESUME

        handler.removeCallbacks(tickerRunnable)
        overlayController.hideCapsule()

        handler.removeCallbacks(finalizeRunnable)
        handler.postDelayed(finalizeRunnable, RESUME_GRACE_MS)
    }

    private fun resumeSession() {
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
        state = State.ACTIVE

        overlayController.showCapsule(
            purpose = currentPurpose,
            elapsedMs = accumulatedElapsedMs,
            onDone = {
                finalizeSession()
                onGoHome()
            },
            onChangePurpose = {
                overlayController.showPrompt(
                    appName = currentAppName,
                    initialText = currentPurpose,
                    onConfirm = { newPurpose ->
                        currentPurpose = newPurpose.ifBlank { currentPurpose }
                        overlayController.hidePrompt()
                        overlayController.updateCapsule(
                            purpose = currentPurpose,
                            elapsedMs = getCurrentElapsedMs(),
                            colorStage = if (ZhiZhiApp.instance.prefs.remindEvery10Min &&
                                ZhiZhiApp.instance.prefs.remindColorChange
                            ) lastReminderStep else 0,
                            shouldVibrate = false
                        )
                    },
                    onCancel = {
                        overlayController.hidePrompt()
                    }
                )
            }
        )

        handler.removeCallbacks(tickerRunnable)
        handler.post(tickerRunnable)
    }

    fun finalizeSession() {
        handler.removeCallbacks(leaveDebounceRunnable)
        handler.removeCallbacks(finalizeRunnable)
        handler.removeCallbacks(tickerRunnable)
        overlayController.hidePrompt()
        overlayController.hideCapsule()

        val pkg = currentPackage
        if (pkg != null && sessionStartWallMs > 0L) {
            val totalDurationMs = when (state) {
                State.ACTIVE -> accumulatedElapsedMs + (SystemClock.elapsedRealtime() - sessionStartElapsedMs).coerceAtLeast(0L)
                State.PAUSED_WAIT_RESUME -> accumulatedElapsedMs
                else -> 0L
            }
            if (totalDurationMs >= 1000L) {
                val endWallMs = System.currentTimeMillis()
                val session = WatchSession(
                    appPackage = pkg,
                    appName = currentAppName,
                    purpose = currentPurpose,
                    startTimeMs = sessionStartWallMs,
                    endTimeMs = endWallMs,
                    durationMs = totalDurationMs,
                    dateKey = TimeFormat.todayKey(sessionStartWallMs)
                )
                scope.launch {
                    ZhiZhiApp.instance.database.watchSessionDao().insert(session)
                }
            }
        }

        state = State.IDLE
        currentPackage = null
        currentAppName = ""
        currentPurpose = ""
        sessionStartWallMs = 0L
        sessionStartElapsedMs = 0L
        accumulatedElapsedMs = 0L
        lastReminderStep = 0
    }

    private fun getCurrentElapsedMs(): Long {
        return accumulatedElapsedMs + (SystemClock.elapsedRealtime() - sessionStartElapsedMs).coerceAtLeast(0L)
    }

    private fun resolveAppName(packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    companion object {
        const val RESUME_GRACE_MS = 60_000L
        const val LEAVE_DEBOUNCE_MS = 400L
        const val TEN_MINUTES_MS = 10 * 60_000L
    }
}
