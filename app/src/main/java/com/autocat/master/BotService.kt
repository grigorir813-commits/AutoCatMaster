package com.autocat.master

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.*
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

class BotService : AccessibilityService() {
    companion object { @Volatile var instance: BotService? = null }
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val prefs by lazy { getSharedPreferences("cfg", MODE_PRIVATE) }
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }
    private var button: TextView? = null
    private var picker: View? = null
    private var targetPackage: String? = null
    private var generation = 0
    private var running = false
    private var safeUntil = 0L
    private var busyUntil = 0L
    private var screenshotInFlight = false
    private var nextBuyAt = 0L
    private var nextMergeAt = 0L
    private var nextOkayAt = 0L

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (running && event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.packageName?.toString() != targetPackage) {
            safeUntil = 0L
        }
    }
    override fun onInterrupt() { stop("Layanan aksesibilitas terputus") }

    override fun onDestroy() {
        stop("Layanan berhenti")
        button?.let { runCatching { windowManager.removeView(it) } }
        picker?.let { runCatching { windowManager.removeView(it) } }
        button = null; picker = null; instance = null
        runCatching { recognizer.close() }
        super.onDestroy()
    }

    private fun enabled(key: String) = prefs.getBoolean(key, false)
    private fun number(key: String, fallback: Int) = prefs.getInt(key, fallback)
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun inTargetGame(): Boolean =
        targetPackage != null && rootInActiveWindow?.packageName?.toString() == targetPackage

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    fun showButton() {
        if (button != null) return
        val size = dp(number("size", 60))
        val layout = overlayParams(size, size).apply { x = dp(12); y = resources.displayMetrics.heightPixels / 2 }
        val view = TextView(this).apply {
            text = "▶"; textSize = 22f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setBackgroundColor(0xDD6A1B9A.toInt())
            contentDescription = "Tombol mulai atau berhenti AutoCatMaster"
        }
        view.setOnClickListener {
            if (running) stop("Dihentikan")
            else start()
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        var dragged = false
        view.setOnTouchListener { touchedView, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = layout.x; startY = layout.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (dragged || abs(dx) + abs(dy) > dp(10)) {
                        dragged = true
                        layout.x = startX + dx.toInt()
                        layout.y = startY + dy.toInt()
                        runCatching { windowManager.updateViewLayout(view, layout) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) touchedView.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> true
            }
        }
        runCatching { windowManager.addView(view, layout); button = view }
            .onFailure { toast("Tombol mengambang gagal ditampilkan: ${it.message}") }
    }

    fun resizeButton() {
        button?.let { view ->
            val layout = view.layoutParams as WindowManager.LayoutParams
            val size = dp(number("size", 60))
            layout.width = size; layout.height = size
            runCatching { windowManager.updateViewLayout(view, layout) }
        }
    }

    fun chooseMoneyPoint() = pickMoneyPoint()

    private fun pickMoneyPoint() {
        if (picker != null) return
        val overlay = View(this).apply { setBackgroundColor(0x2200FF00) }
        overlay.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                prefs.edit().putInt("px", event.rawX.toInt()).putInt("py", event.rawY.toInt()).apply()
                runCatching { windowManager.removeView(overlay) }
                picker = null
                toast("Posisi tombol uang disimpan")
            }
            true
        }
        picker = overlay
        runCatching { windowManager.addView(overlay, overlayParams(-1, -1)); toast("Ketuk lokasi uang/koin pada game") }
            .onFailure { picker = null; toast("Tidak bisa memilih titik: ${it.message}") }
    }

    private fun start() {
        val activePackage = rootInActiveWindow?.packageName?.toString()
        if (activePackage.isNullOrBlank() || activePackage == packageName) {
            toast("Buka game terlebih dahulu, lalu tekan ▶"); return
        }
        if (!enabled("buy") && !enabled("merge") && !enabled("okay")) {
            toast("Aktifkan minimal satu fitur otomatis"); return
        }
        targetPackage = activePackage
        running = true; generation++; safeUntil = 0L; busyUntil = 0L
        nextBuyAt = 0L; nextMergeAt = 0L; nextOkayAt = 0L
        button?.text = "■"
        val id = generation
        toast("AUTO AKTIF")
        scanLoop(id)
    }

    fun stop(reason: String = "STOP") {
        if (!running) { button?.text = "▶"; return }
        running = false; generation++; safeUntil = 0L; screenshotInFlight = false
        handler.removeCallbacksAndMessages(null)
        button?.text = "▶"; toast(reason)
    }

    private fun scanLoop(id: Int) {
        if (!running || id != generation) return
        val delay = number("scan", 200).coerceIn(150, 5000).toLong()
        if (!inTargetGame()) { safeUntil = 0L; handler.postDelayed({ scanLoop(id) }, delay); return }
        if (screenshotInFlight) { handler.postDelayed({ scanLoop(id) }, delay); return }
        screenshotInFlight = true
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val hardware = result.hardwareBuffer
                val bitmap = try {
                    Bitmap.wrapHardwareBuffer(hardware, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                } catch (_: Exception) { null } finally { hardware.close() }
                if (bitmap == null) {
                    screenshotInFlight = false; safeUntil = 0L
                    scheduleNextScan(id, delay); return
                }
                try {
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { text ->
                            if (running && id == generation && inTargetGame()) analyze(text, bitmap.width, bitmap.height, bitmap)
                        }
                        .addOnFailureListener { safeUntil = 0L }
                        .addOnCompleteListener {
                            bitmap.recycle(); screenshotInFlight = false
                            scheduleNextScan(id, delay)
                        }
                } catch (_: Exception) {
                    bitmap.recycle(); screenshotInFlight = false; safeUntil = 0L
                    scheduleNextScan(id, delay)
                }
            }
            override fun onFailure(errorCode: Int) {
                screenshotInFlight = false; safeUntil = 0L
                scheduleNextScan(id, delay)
            }
        })
    }

    private fun scheduleNextScan(id: Int, delay: Long) {
        if (running && id == generation) handler.postDelayed({ scanLoop(id) }, delay)
    }

    private fun parseNumber(raw: String): Double? {
        val match = Regex("""(\d+(?:[.,]\d+)?)\s*([a-z]{0,2})""", RegexOption.IGNORE_CASE).find(raw) ?: return null
        val suffix = listOf("", "k", "m", "b", "t", "aa", "ab", "ac", "ad").indexOf(match.groupValues[2].lowercase())
        if (suffix < 0) return null
        return match.groupValues[1].replace(',', '.').toDoubleOrNull()?.times(Math.pow(1000.0, suffix.toDouble()))
    }

    private fun analyze(result: Text, width: Int, height: Int, bitmap: Bitmap) {
        if (!running || !inTargetGame() || SystemClock.uptimeMillis() < busyUntil) return
        val lines = result.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }

        val popupWords = listOf("selamat", "mendapatkan", "hadiah", "berhasil", "level up", "notifikasi", "reward", "kucing baru")
        val hasBubble = lines.any { line -> popupWords.any { line.text.contains(it, true) } }
        if (enabled("okay") && hasBubble && SystemClock.uptimeMillis() >= nextOkayAt) {
            val close = lines.firstOrNull { line ->
                val t = line.text.trim().uppercase().replace("0", "O")
                t == "OKE" || t == "OK" || t == "CLOSE" || t == "TUTUP" || t == "X"
            }
            val box = close?.boundingBox
            if (box != null && box.centerX().toFloat() in (width * 0.18f)..(width * 0.82f) &&
                box.centerY().toFloat() in (height * 0.18f)..(height * 0.90f)) {
                nextOkayAt = SystemClock.uptimeMillis() + number("okaySpeed", 250).coerceIn(150, 10000)
                tap(box.centerX().toFloat(), box.centerY().toFloat())
                return
            }
        }

        // Safety gate: selain home atau popup hadiah yang dikenal, jangan sentuh layar.
        val isHome = lines.any {
            it.text.contains("koleksi", true) && it.boundingBox!!.centerY() > height * 0.82
        }
        if (!isHome) { safeUntil = 0L; return }
        safeUntil = SystemClock.uptimeMillis() + number("scan", 200).coerceIn(150, 5000) + 1000L
        val now = SystemClock.uptimeMillis()
        if (enabled("merge") && now >= nextMergeAt && mergeCats(lines, width, height, bitmap)) {
            nextMergeAt = now + number("mergeSpeed", 180).coerceIn(100, 10000)
            return
        }
        if (enabled("buy") && now >= nextBuyAt && buyCat(lines, width, height)) {
            nextBuyAt = now + number("buySpeed", 500).coerceIn(250, 10000)
        }
    }

    private fun buyCat(lines: List<Text.Line>, width: Int, height: Int): Boolean {
        fun inRegion(line: Text.Line, x0: Float, x1: Float, y0: Float, y1: Float): Boolean {
            val box = line.boundingBox ?: return false
            return box.centerX().toFloat() in (width * x0)..(width * x1) &&
                box.centerY().toFloat() in (height * y0)..(height * y1)
        }

        val numericOnly = Regex("""^\s*\d+(?:[.,]\d+)?\s*(?:k|m|b|t|aa|ab|ac|ad)?\s*$""", RegexOption.IGNORE_CASE)
        val balanceLine = lines.filter { line ->
            inRegion(line, 0.02f, 0.32f, 0.055f, 0.17f) &&
                !line.text.contains("rp", true) && numericOnly.matches(line.text)
        }.maxByOrNull { it.boundingBox?.centerY() ?: 0 } ?: return false
        val balance = parseNumber(balanceLine.text) ?: return false
        val purchaseLine = lines.filter { line ->
            inRegion(line, 0.28f, 0.78f, 0.84f, 0.995f) && numericOnly.matches(line.text)
        }.minByOrNull { it.boundingBox?.centerY() ?: Int.MAX_VALUE } ?: return false
        val price = parseNumber(purchaseLine.text) ?: return false
        if (!balance.isFinite() || !price.isFinite() || price <= 0.0 || balance < price) return false
        val box = purchaseLine.boundingBox ?: return false
        tap(box.centerX().toFloat(), box.centerY().toFloat())
        return true
    }

    private fun isDeadCat(bitmap: Bitmap, centerX: Float, levelY: Float): Boolean {
        // Area asap berada di bagian atas kepala kucing, di atas label level.
        // Periksa area lebih lebar dan gunakan ambang konservatif agar slot berasap
        // tidak pernah dipilih untuk upgrade/merge.
        val left = (centerX - bitmap.width * 0.070f).toInt().coerceIn(0, bitmap.width - 1)
        val right = (centerX + bitmap.width * 0.025f).toInt().coerceIn(left + 1, bitmap.width)
        val top = (levelY - bitmap.height * 0.125f).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (levelY - bitmap.height * 0.045f).toInt().coerceIn(top + 1, bitmap.height)
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        var smokePixels = 0
        var grayBluePixels = 0
        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            val brightness = (r + g + b) / 3
            val spread = max - min
            if (brightness in 72..205 && spread <= 48) smokePixels++
            if (brightness in 65..195 && b >= r - 4 && g >= r - 12 && spread <= 68) grayBluePixels++
        }
        val total = pixels.size.coerceAtLeast(1).toFloat()
        return smokePixels / total >= 0.13f || grayBluePixels / total >= 0.20f
    }

    private fun mergeCats(lines: List<Text.Line>, width: Int, height: Int, bitmap: Bitmap): Boolean {
        val columns = listOf(0.288f, 0.455f, 0.622f, 0.789f)
        val rows = listOf(0.321f, 0.462f, 0.602f, 0.738f)
        val elements = lines.flatMap { it.elements }
        val cats = rows.flatMap { y -> columns.mapNotNull { x ->
            val level = elements.firstOrNull { element ->
                val box = element.boundingBox
                box != null && abs(box.centerX() - width * x) < width * 0.06f &&
                    abs(box.centerY() - height * y) < height * 0.025f &&
                    element.text.toIntOrNull() != null
            }?.text?.toIntOrNull()
            level?.let { if (isDeadCat(bitmap, width * x, height * y)) null else Triple(it, width * x, height * (y - 0.058f)) }
        } }
        val pair = cats.groupBy { it.first }.filterValues { it.size >= 2 }
            .maxByOrNull { it.key }?.value ?: return false
        val path = Path().apply {
            moveTo(pair[0].second, pair[0].third)
            lineTo(pair[1].second, pair[1].third)
        }
        performGesture(path, 240L)
        return true
    }

    private fun tap(x: Float, y: Float) = performGesture(Path().apply { moveTo(x, y) }, 45L)

    private fun performGesture(path: Path, duration: Long) {
        if (!running || !inTargetGame()) return
        busyUntil = SystemClock.uptimeMillis() + duration + 100L
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration)).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { super.onCompleted(gestureDescription) }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                safeUntil = 0L
                super.onCancelled(gestureDescription)
            }
        }, null)
    }
}
