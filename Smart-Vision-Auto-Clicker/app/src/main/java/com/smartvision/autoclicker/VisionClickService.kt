package com.smartvision.autoclicker

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Conservative first-stage matcher for accessibility-exposed UI labels.
 * It does not perform pixel/image recognition. A click is attempted only for
 * an exact text/content-description match in the selected app scope.
 */
class VisionClickService : AccessibilityService() {
    private var lastClickAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val prefs = getSharedPreferences("smart_vision", MODE_PRIVATE)
        if (!prefs.getBoolean("running", false) || prefs.getBoolean("paused", false)) return
        val target = prefs.getString("target_text", "")?.trim().orEmpty()
        if (target.isEmpty()) return
        val root = rootInActiveWindow ?: return
        val singleApp = prefs.getBoolean("single_app", false)
        val selectedPackage = prefs.getString("target_package", "")?.trim().orEmpty()
        val currentPackage = root.packageName?.toString().orEmpty()
        if (currentPackage == packageName) return
        if (singleApp && (selectedPackage.isEmpty() || currentPackage != selectedPackage)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastClickAt < 1200L) return
        val match = findExactMatch(root, target) ?: return
        val clickable = findClickableAncestor(match) ?: return
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickAt = now
        }
    }

    private fun findExactMatch(root: AccessibilityNodeInfo, target: String): AccessibilityNodeInfo? {
        val wanted = target.lowercase(Locale.ROOT)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 500) {
            val node = queue.removeFirst()
            visited++
            val label = node.text?.toString()?.trim()?.lowercase(Locale.ROOT)
            val description = node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT)
            if (label == wanted || description == wanted) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() {
        getSharedPreferences("smart_vision", MODE_PRIVATE).edit()
            .putBoolean("running", false).putBoolean("paused", false).apply()
    }
}
