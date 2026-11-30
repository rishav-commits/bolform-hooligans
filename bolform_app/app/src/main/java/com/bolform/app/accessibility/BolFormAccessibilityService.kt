package com.bolform.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * BolForm's AccessibilityService.
 * Scoped strictly to target packages (e.g. org.odk.collect.android, com.bolform.app).
 * Stays completely passive unless QueueManager has an active FillJob, ensuring zero
 * interference with Wispr Flow or other phone operations during dictation.
 */
class BolFormAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: BolFormAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // DUAL-SERVICE ISOLATION:
        // Keep service completely passive if no active FillJob is running.
        val qm = QueueManager.instance
        if (qm == null || !qm.hasActiveJob()) {
            return
        }

        // Active job is running; window events are observed by FormRunner via rootInActiveWindow
    }

    override fun onInterrupt() {
        // Accessibility service interrupted by system
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
        }
    }
}
