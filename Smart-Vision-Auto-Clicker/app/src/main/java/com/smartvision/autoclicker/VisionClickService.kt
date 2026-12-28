package com.smartvision.autoclicker
import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/** Records a user-taught coordinate. Coordinates are not auto-clicked until visual validation exists. */
class VisionClickService : AccessibilityService() {
    private var lastClickAt=0L
    private var teachingOverlay:View?=null
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        val prefs=getSharedPreferences("smart_vision",MODE_PRIVATE)
        val root=rootInActiveWindow ?: return
        val currentPackage=root.packageName?.toString().orEmpty()
        if(currentPackage==packageName) return
        if(prefs.getBoolean("teach_pending",false)) { showTeachingOverlay(currentPackage); return }
        if(!prefs.getBoolean("running",false) || prefs.getBoolean("paused",false)) return
        val target=prefs.getString("target_text","")?.trim().orEmpty()
        if(target.isEmpty()) return
        val singleApp=prefs.getBoolean("single_app",false)
        val selectedPackage=prefs.getString("target_package","")?.trim().orEmpty()
        if(singleApp && (selectedPackage.isEmpty() || currentPackage!=selectedPackage)) return
        val now=SystemClock.elapsedRealtime()
        if(now-lastClickAt<1200L) return
        val matches=findExactMatches(root,target,2)
        if(matches.size!=1) return
        val clickable=findClickableAncestor(matches.single()) ?: return
        if(clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) lastClickAt=now
    }
    private fun showTeachingOverlay(targetPackage:String) {
        if(teachingOverlay!=null) return
        val wm=getSystemService(WINDOW_SERVICE) as WindowManager
        val overlay=object:View(this) {
            private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas:Canvas) {
                super.onDraw(canvas)
                paint.color=Color.WHITE; paint.textSize=42f; paint.setShadowLayer(4f,2f,2f,Color.BLACK)
                canvas.drawText("যে জায়গাটি শেখাতে চান সেখানে ট্যাপ করুন",24f,90f,paint)
                paint.clearShadowLayer()
            }
            override fun onTouchEvent(event:MotionEvent):Boolean {
                if(event.action==MotionEvent.ACTION_UP && width>0 && height>0) {
                    val x=(event.x/width.toFloat()).coerceIn(0f,1f)
                    val y=(event.y/height.toFloat()).coerceIn(0f,1f)
                    getSharedPreferences("smart_vision",MODE_PRIVATE).edit()
                        .putFloat("teach_x",x).putFloat("teach_y",y)
                        .putString("teach_package",targetPackage).putBoolean("teach_pending",false).apply()
                    removeTeachingOverlay()
                    return true
                }
                return true
            }
        }.apply { setBackgroundColor(0x55000000); isClickable=true }
        val params=WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT
        ).apply { gravity=Gravity.TOP or Gravity.START }
        try { wm.addView(overlay,params); teachingOverlay=overlay }
        catch(_:Exception) { getSharedPreferences("smart_vision",MODE_PRIVATE).edit().putBoolean("teach_pending",false).apply() }
    }
    private fun removeTeachingOverlay() {
        val overlay=teachingOverlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(overlay) } catch(_:Exception) {}
        teachingOverlay=null
    }
    private fun findExactMatches(root:AccessibilityNodeInfo,target:String,limit:Int):List<AccessibilityNodeInfo> {
        val wanted=target.lowercase(Locale.ROOT)
        val found=mutableListOf<AccessibilityNodeInfo>()
        val queue=ArrayDeque<AccessibilityNodeInfo>(); queue.add(root)
        var visited=0
        while(queue.isNotEmpty() && visited<500 && found.size<limit) {
            val node=queue.removeFirst(); visited++
            val label=node.text?.toString()?.trim()?.lowercase(Locale.ROOT)
            val description=node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT)
            if(label==wanted || description==wanted) found.add(node)
            for(i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return found
    }
    private fun findClickableAncestor(node:AccessibilityNodeInfo):AccessibilityNodeInfo? {
        var current:AccessibilityNodeInfo?=node; var depth=0
        while(current!=null && depth<8) {
            if(current.isClickable && current.isEnabled) return current
            current=current.parent; depth++
        }
        return null
    }
    override fun onInterrupt() {
        removeTeachingOverlay()
        getSharedPreferences("smart_vision",MODE_PRIVATE).edit().putBoolean("running",false).putBoolean("paused",false).apply()
    }
    override fun onDestroy() { removeTeachingOverlay(); super.onDestroy() }
}