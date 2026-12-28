package com.smartvision.autoclicker

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility entry point. Intentionally does not perform clicks yet.
 * The visual teaching/matching engine must be implemented and validated before
 * any gesture can be dispatched. This fail-closed starter cannot misclick.
 */
class VisionClickService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Future implementation: check selected app scope and verified visual target.
    }

    override fun onInterrupt() {
        // Android interrupted the service; automation must remain stopped.
    }
}
