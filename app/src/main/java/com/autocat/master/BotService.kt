package com.autocat.master
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView

class BotService : AccessibilityService() {
 companion object { var instance: BotService? = null }
 private var floating: TextView? = null
 private var running = false
 private var targetPackage: String? = null
 override fun onServiceConnected() { instance = this }
 override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
 override fun onInterrupt() { stop("Terputus") }
 override fun onDestroy() { stop("Layanan berhenti"); floating?.let { getSystemService(WindowManager::class.java).removeView(it) }; instance=null; super.onDestroy() }
 fun showButton() {
  if (floating != null) return
  val wm=getSystemService(WindowManager::class.java)
  val size=(60*resources.displayMetrics.density).toInt()
  val lp=WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply { gravity=Gravity.TOP or Gravity.START; x=20; y=300 }
  val v=TextView(this).apply { text="▶"; textSize=24f; gravity=Gravity.CENTER; setTextColor(Color.WHITE); setBackgroundColor(0xDD6A1B9A.toInt()) }
  v.setOnTouchListener { _,e -> if(e.action==MotionEvent.ACTION_UP) { if(running) stop("STOP") else startAuto(); true } else true }
  wm.addView(v,lp); floating=v
 }
 private fun startAuto() {
  targetPackage=rootInActiveWindow?.packageName?.toString()
  if(targetPackage==null || targetPackage==packageName) return
  running=true; floating?.text="■"
 }
 fun stop(reason:String) { running=false; floating?.text="▶" }
 private fun tap(x:Float,y:Float) {
  if(!running || rootInActiveWindow?.packageName?.toString()!=targetPackage) return
  val path=Path().apply { moveTo(x,y) }
  val gesture=GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,50)).build()
  dispatchGesture(gesture,null,null)
 }
}
