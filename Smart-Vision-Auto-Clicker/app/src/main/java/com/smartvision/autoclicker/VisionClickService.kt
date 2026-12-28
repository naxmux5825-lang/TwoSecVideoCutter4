package com.smartvision.autoclicker

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.accessibilityservice.GestureDescription
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Accessibility text matching plus opt-in visual template matching.
 * Visual automation is fail-closed: package-bound, confidence-gated and throttled.
 */
class VisionClickService : AccessibilityService() {
    private var lastClickAt = 0L
    private var teachingOverlay: View? = null
    private var screenshotBusy = false
    private val handler = Handler(Looper.getMainLooper())
    private var loopRunning = false
    private val templateFile by lazy { File(filesDir, "visual_target.png") }

    private val scanLoop = object : Runnable {
        override fun run() {
            val p = getSharedPreferences("smart_vision", MODE_PRIVATE)
            if (!p.getBoolean("running", false) || p.getBoolean("paused", false)) {
                loopRunning = false
                return
            }
            if (Build.VERSION.SDK_INT >= 30 && templateFile.exists()) captureAndMatch()
            handler.postDelayed(this, 800L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        startScanLoopIfNeeded()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val prefs = getSharedPreferences("smart_vision", MODE_PRIVATE)
        val root = rootInActiveWindow ?: return
        val currentPackage = root.packageName?.toString().orEmpty()
        if (currentPackage == packageName) return

        if (prefs.getBoolean("teach_pending", false)) {
            showTeachingOverlay(currentPackage)
            return
        }

        startScanLoopIfNeeded()
        if (!prefs.getBoolean("running", false) || prefs.getBoolean("paused", false)) return
        // When a visual template exists, use it instead of text automation.
        if (templateFile.exists()) return

        val target = prefs.getString("target_text", "")?.trim().orEmpty()
        if (target.isEmpty()) return
        val singleApp = prefs.getBoolean("single_app", false)
        val selectedPackage = prefs.getString("target_package", "")?.trim().orEmpty()
        if (singleApp && (selectedPackage.isEmpty() || currentPackage != selectedPackage)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastClickAt < 1200L) return
        val matches = findExactMatches(root, target, 2)
        if (matches.size != 1) return
        val clickable = findClickableAncestor(matches.single()) ?: return
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) lastClickAt = now
    }

    private fun startScanLoopIfNeeded() {
        val p = getSharedPreferences("smart_vision", MODE_PRIVATE)
        if (p.getBoolean("running", false) && !p.getBoolean("paused", false) && !loopRunning) {
            loopRunning = true
            handler.post(scanLoop)
        }
    }

    private fun showTeachingOverlay(targetPackage: String) {
        if (teachingOverlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val overlay = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                paint.color = Color.WHITE
                paint.textSize = 38f
                paint.setShadowLayer(4f, 2f, 2f, Color.BLACK)
                canvas.drawText("টার্গেটের মাঝখানে একবার ট্যাপ করুন", 24f, 90f, paint)
                paint.textSize = 25f
                canvas.drawText("ছবির নমুনা সংরক্ষণ করে নড়লেও খুঁজবে", 24f, 132f, paint)
                paint.clearShadowLayer()
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.action == MotionEvent.ACTION_UP && width > 0 && height > 0) {
                    val x = (event.x / width.toFloat()).coerceIn(0f, 1f)
                    val y = (event.y / height.toFloat()).coerceIn(0f, 1f)
                    getSharedPreferences("smart_vision", MODE_PRIVATE).edit()
                        .putFloat("teach_x", x).putFloat("teach_y", y)
                        .putString("teach_package", targetPackage)
                        .putBoolean("teach_pending", false)
                        .putBoolean("visual_capture_pending", true)
                        .apply()
                    removeTeachingOverlay()
                    if (Build.VERSION.SDK_INT >= 30) handler.postDelayed({ captureTemplate(x, y, targetPackage) }, 350L)
                    return true
                }
                return true
            }
        }.apply { setBackgroundColor(0x55000000); isClickable = true }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            wm.addView(overlay, params)
            teachingOverlay = overlay
        } catch (_: Exception) {
            getSharedPreferences("smart_vision", MODE_PRIVATE).edit().putBoolean("teach_pending", false).apply()
        }
    }

    private fun captureTemplate(xNorm: Float, yNorm: Float, targetPackage: String) {
        // Never keep an older target if this capture fails.
        templateFile.delete()
        takeScreenshotOnce { bitmap ->
            if (bitmap == null) {
                getSharedPreferences("smart_vision", MODE_PRIVATE).edit().putBoolean("visual_capture_pending", false).apply()
                return@takeScreenshotOnce
            }
            val cx = (xNorm * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
            val cy = (yNorm * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            val side = min(64, min(bitmap.width, bitmap.height))
            val left = (cx - side / 2).coerceIn(0, bitmap.width - side)
            val top = (cy - side / 2).coerceIn(0, bitmap.height - side)
            val patch = Bitmap.createBitmap(bitmap, left, top, side, side)
            try {
                FileOutputStream(templateFile).use { patch.compress(Bitmap.CompressFormat.PNG, 100, it) }
                getSharedPreferences("smart_vision", MODE_PRIVATE).edit()
                    .putString("teach_package", targetPackage)
                    .putBoolean("visual_capture_pending", false).apply()
            } catch (_: Exception) {
                templateFile.delete()
                getSharedPreferences("smart_vision", MODE_PRIVATE).edit().putBoolean("visual_capture_pending", false).apply()
            } finally {
                patch.recycle()
                bitmap.recycle()
            }
        }
    }

    private fun captureAndMatch() {
        val p = getSharedPreferences("smart_vision", MODE_PRIVATE)
        val targetPackage = p.getString("teach_package", "").orEmpty()
        if (targetPackage.isBlank()) return
        val rootPackage = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (rootPackage != targetPackage || rootPackage == packageName) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastClickAt < 1400L) return
        takeScreenshotOnce { bitmap ->
            if (bitmap == null) return@takeScreenshotOnce
            try {
                val template = BitmapFactoryCompat.decode(templateFile) ?: return@takeScreenshotOnce
                try {
                    val match = findVisualMatch(bitmap, template)
                    if (match != null && rootInActiveWindow?.packageName?.toString() == targetPackage) {
                        val path = Path().apply { moveTo(match.first, match.second) }
                        val gesture = GestureDescription.Builder()
                            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
                            .build()
                        if (dispatchGesture(gesture, null, null)) lastClickAt = SystemClock.elapsedRealtime()
                    }
                } finally { template.recycle() }
            } finally { bitmap.recycle() }
        }
    }

    private fun takeScreenshotOnce(done: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30 || screenshotBusy) { done(null); return }
        screenshotBusy = true
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        var bitmap: Bitmap? = null
                        try {
                            bitmap = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                        } catch (_: Exception) { }
                        try { result.hardwareBuffer.close() } catch (_: Exception) { }
                        screenshotBusy = false
                        done(bitmap)
                    }
                    override fun onFailure(errorCode: Int) {
                        screenshotBusy = false
                        done(null)
                    }
                })
        } catch (_: Exception) {
            screenshotBusy = false
            done(null)
        }
    }

    /** Search with sparse RGB samples; compare the best location with the best separate location. */
    private fun findVisualMatch(screen: Bitmap, template: Bitmap): Pair<Float, Float>? {
        val size = 16
        val sample = Bitmap.createScaledBitmap(template, size, size, true)
        try {
            val maxX = screen.width - template.width
            val maxY = screen.height - template.height
            if (maxX <= 0 || maxY <= 0) return null
            val candidates = ArrayList<Triple<Double, Int, Int>>()
            val step = 8
            for (y in 0..maxY step step) {
                for (x in 0..maxX step step) {
                    var error = 0L
                    for (sy in 0 until size step 2) {
                        for (sx in 0 until size step 2) {
                            val a = sample.getPixel(sx, sy)
                            val b = screen.getPixel(x + sx * template.width / size, y + sy * template.height / size)
                            error += abs(Color.red(a) - Color.red(b)) +
                                abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
                        }
                    }
                    val score = error.toDouble() / (8 * 8 * 3 * 255)
                    candidates.add(Triple(score, x, y))
                }
            }
            if (candidates.isEmpty()) return null
            candidates.sortBy { it.first }
            val best = candidates.first()
            val second = candidates.firstOrNull {
                abs(it.second - best.second) > template.width / 2 ||
                    abs(it.third - best.third) > template.height / 2
            } ?: return null
            if (best.first > 0.075 || second.first - best.first < 0.012) return null
            return Pair(best.second + template.width / 2f, best.third + template.height / 2f)
        } finally { sample.recycle() }
    }

    private object BitmapFactoryCompat {
        fun decode(file: File): Bitmap? = try { android.graphics.BitmapFactory.decodeFile(file.absolutePath) } catch (_: Exception) { null }
    }

    private fun removeTeachingOverlay() {
        val overlay = teachingOverlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(overlay) } catch (_: Exception) { }
        teachingOverlay = null
    }

    private fun findExactMatches(root: AccessibilityNodeInfo, target: String, limit: Int): List<AccessibilityNodeInfo> {
        val wanted = target.lowercase(Locale.ROOT)
        val found = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 500 && found.size < limit) {
            val node = queue.removeFirst(); visited++
            val label = node.text?.toString()?.trim()?.lowercase(Locale.ROOT)
            val description = node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT)
            if (label == wanted || description == wanted) found.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return found
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent; depth++
        }
        return null
    }

    override fun onInterrupt() {
        handler.removeCallbacks(scanLoop); loopRunning = false
        removeTeachingOverlay()
        getSharedPreferences("smart_vision", MODE_PRIVATE).edit()
            .putBoolean("running", false).putBoolean("paused", false).apply()
    }

    override fun onDestroy() {
        handler.removeCallbacks(scanLoop)
        removeTeachingOverlay()
        super.onDestroy()
    }
}
