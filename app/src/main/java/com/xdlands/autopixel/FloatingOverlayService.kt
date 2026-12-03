package com.xdlands.autopixel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button

    private var calibrationView: CalibrationOverlayView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var drawJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createFloatingPanel()
    }

    private fun startForegroundNotification() {
        val channelId = "autopixel_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "AutoPixel Floating", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("AutoPixel Studio Aktif")
            .setContentText("Panel melayang siap di atas game Durango")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .build()
        startForeground(101, notif)
    }

    private fun overlayLayoutParams(width: Int, height: Int, focusable: Boolean = false): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val flags = if (focusable)
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        else
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT)
    }

    private fun createFloatingPanel() {
        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#EE2B1A11"))
            setPadding(24, 20, 24, 20)
        }

        val title = TextView(this).apply {
            text = "🎨 AutoPixel Studio (Geser)"
            setTextColor(Color.parseColor("#F5EFEB"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        }
        panelView.addView(title)

        statusText = TextView(this).apply {
            text = "Siap. Atur area kanvas & palet dulu."
            setTextColor(Color.parseColor("#DFCEBD"))
            textSize = 11f
            setPadding(0, 6, 0, 12)
        }
        panelView.addView(statusText)

        val rowCalib = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnSetCanvas = makeBtn("1. SET KANVAS", "#8C4A20") {
            openCalibration(isCanvas = true)
        }
        val btnSetPalette = makeBtn("2. SET PALET", "#8C4A20") {
            openCalibration(isCanvas = false)
        }
        rowCalib.addView(btnSetCanvas)
        rowCalib.addView(btnSetPalette)
        panelView.addView(rowCalib)

        val rowAction = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 0)
        }
        btnStart = makeBtn("▶ START", "#1E5825") {
            startAutoDrawing()
        }
        btnStop = makeBtn("■ STOP", "#B34A36") {
            stopAutoDrawing("Dihentikan paksa oleh pengguna!")
        }
        val btnClose = makeBtn("✕", "#555555") {
            stopSelf()
        }
        rowAction.addView(btnStart)
        rowAction.addView(btnStop)
        rowAction.addView(btnClose)
        panelView.addView(rowAction)

        val params = overlayLayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 120
        }

        // Allow dragging floating panel
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        title.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (event.rawX - touchX).toInt()
                    params.y = initY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(panelView, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(panelView, params)
    }

    private fun makeBtn(label: String, hexColor: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(hexColor))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(4, 0, 4, 0) }
            layoutParams = lp
            setPadding(18, 8, 18, 8)
            setOnClickListener { onClick() }
        }
    }

    private fun openCalibration(isCanvas: Boolean) {
        if (calibrationView != null) return
        val initialRect = if (isCanvas) RectF(AppState.canvasRect) else RectF(AppState.paletteRect)

        val overlay = CalibrationOverlayView(this, isCanvas, initialRect) { confirmedRect ->
            if (confirmedRect != null) {
                if (isCanvas) {
                    AppState.canvasRect = confirmedRect
                    AppState.hasCalibratedCanvas = true
                    statusText.text = "Kanvas tersimpan! (${confirmedRect.width().toInt()}x${confirmedRect.height().toInt()})"
                } else {
                    AppState.paletteRect = confirmedRect
                    AppState.hasCalibratedPalette = true
                    statusText.text = "Palet tersimpan! Siap melukis."
                }
            }
            calibrationView?.let { windowManager.removeView(it) }
            calibrationView = null
        }

        calibrationView = overlay
        val params = overlayLayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
        windowManager.addView(overlay, params)
    }

    private fun startAutoDrawing() {
        val result = AppState.quantizedResult
        if (result == null) {
            Toast.makeText(this, "Pilih gambar dulu di aplikasi utama!", Toast.LENGTH_SHORT).show()
            return
        }
        val acc = AutoTapAccessibilityService.instance
        if (acc == null) {
            Toast.makeText(this, "Aktifkan Accessibility Service AutoPixel dulu!", Toast.LENGTH_LONG).show()
            return
        }
        if (!AppState.hasCalibratedCanvas || !AppState.hasCalibratedPalette) {
            Toast.makeText(this, "Set Area Kanvas & Palet dulu!", Toast.LENGTH_SHORT).show()
            return
        }

        drawJob?.cancel()
        drawJob = scope.launch {
            val grid = result.size
            val indices = result.indices
            val delayMs = AppState.speedDelayMs

            // Group pixels by color index for optimal speed (like Desktop WorkQueuePlanner)
            val colorGroups = HashMap<Int, ArrayList<Int>>()
            for (i in indices.indices) {
                val c = indices[i]
                colorGroups.getOrPut(c) { ArrayList() }.add(i)
            }

            val sortedColors = colorGroups.keys.sorted()
            var currentPage = -1
            var painted = 0
            val totalPixels = indices.size

            // Ensure palette scrolled to top initially
            val palMidX = AppState.paletteRect.centerX()
            val palTopY = AppState.paletteRect.top + AppState.paletteRect.height() * 0.2f
            val palBotY = AppState.paletteRect.top + AppState.paletteRect.height() * 0.8f
            acc.swipe(palMidX, palTopY, palMidX, palBotY, 300L)
            delay(250L)
            currentPage = 0

            for (colorIdx in sortedColors) {
                if (!isActive) break
                val targetPage = colorIdx / 20
                val slotInPage = colorIdx % 20

                // Scroll palette if needed (3-pass DuPixel pagination)
                while (currentPage < targetPage && isActive) {
                    statusText.text = "Scroll palet ke halaman ${currentPage + 2}..."
                    acc.swipe(palMidX, palBotY, palMidX, palTopY, 350L)
                    delay(300L)
                    currentPage++
                }

                // Tap color in palette
                val palPos = DurangoEngine.getPaletteSlotPos(
                    AppState.paletteRect.left, AppState.paletteRect.top,
                    AppState.paletteRect.right, AppState.paletteRect.bottom,
                    slotInPage
                )
                acc.tapAt(palPos.x, palPos.y, 35L)
                delay(delayMs + 40L)

                // Tap all pixels for this color
                val pixelsForColor = colorGroups[colorIdx] ?: continue
                for (pIdx in pixelsForColor) {
                    if (!isActive) break
                    val px = pIdx % grid
                    val py = pIdx / grid
                    val canvasPos = DurangoEngine.getCanvasPixelPos(
                        AppState.canvasRect.left, AppState.canvasRect.top,
                        AppState.canvasRect.right, AppState.canvasRect.bottom,
                        grid, px, py
                    )
                    acc.tapAt(canvasPos.x, canvasPos.y, 20L)
                    painted++
                    if (painted % 10 == 0 || painted == totalPixels) {
                        statusText.text = "Melukis: $painted / $totalPixels px (${(painted * 100 / totalPixels)}%)"
                    }
                    delay(delayMs)
                }
            }

            if (isActive) {
                statusText.text = "✅ Selesai melukis $totalPixels piksel!"
            }
        }
    }

    private fun stopAutoDrawing(reason: String) {
        drawJob?.cancel()
        drawJob = null
        statusText.text = "⛔ $reason"
    }

    override fun onDestroy() {
        drawJob?.cancel()
        calibrationView?.let { windowManager.removeView(it) }
        if (::panelView.isInitialized) windowManager.removeView(panelView)
        super.onDestroy()
    }
}

// Interactive Fullscreen Calibration View with draggable corners & OK/Cancel buttons
class CalibrationOverlayView(
    context: Context,
    private val isCanvas: Boolean,
    private val rect: RectF,
    private val onFinish: (RectF?) -> Unit
) : View(context) {

    private val borderPaint = Paint().apply {
        color = if (isCanvas) Color.parseColor("#00E676") else Color.parseColor("#00E5FF")
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val fillPaint = Paint().apply {
        color = if (isCanvas) Color.parseColor("#2500E676") else Color.parseColor("#2500E5FF")
        style = Paint.Style.FILL
    }
    private val handlePaint = Paint().apply {
        color = Color.parseColor("#FF3D00")
        style = Paint.Style.FILL
    }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 40f
        isFakeBoldText = true
    }
    private val btnOkPaint = Paint().apply { color = Color.parseColor("#1E5825") }
    private val btnCancelPaint = Paint().apply { color = Color.parseColor("#B34A36") }

    private var dragMode = 0 // 0=none, 1=top-left, 2=bottom-right, 3=move-box
    private var lastX = 0f
    private var lastY = 0f

    private val btnOkRect = RectF()
    private val btnCancelRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.parseColor("#55000000"))

        canvas.drawRect(rect, fillPaint)
        canvas.drawRect(rect, borderPaint)

        // Draw corner drag handles
        canvas.drawCircle(rect.left, rect.top, 28f, handlePaint)
        canvas.drawCircle(rect.right, rect.bottom, 28f, handlePaint)

        val title = if (isCanvas) "GESER KOTAK PAS KE KANVAS LUKIS" else "GESER KOTAK PAS KE PALET WARNA"
        canvas.drawText(title, 60f, 110f, textPaint)

        val cy = height - 160f
        btnOkRect.set(width / 2f - 280f, cy, width / 2f - 20f, cy + 95f)
        btnCancelRect.set(width / 2f + 20f, cy, width / 2f + 280f, cy + 95f)

        canvas.drawRoundRect(btnOkRect, 16f, 16f, btnOkPaint)
        canvas.drawRoundRect(btnCancelRect, 16f, 16f, btnCancelPaint)
        canvas.drawText("SIMPAN", btnOkRect.left + 55f, btnOkRect.top + 62f, textPaint)
        canvas.drawText("BATAL", btnCancelRect.left + 65f, btnCancelRect.top + 62f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (btnOkRect.contains(x, y)) {
                    onFinish(rect)
                    return true
                }
                if (btnCancelRect.contains(x, y)) {
                    onFinish(null)
                    return true
                }
                dragMode = when {
                    hypot(x - rect.left, y - rect.top) < 65f -> 1
                    hypot(x - rect.right, y - rect.bottom) < 65f -> 2
                    rect.contains(x, y) -> 3
                    else -> 0
                }
                lastX = x
                lastY = y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = x - lastX
                val dy = y - lastY
                when (dragMode) {
                    1 -> {
                        rect.left = (rect.left + dx).coerceAtMost(rect.right - 60f)
                        rect.top = (rect.top + dy).coerceAtMost(rect.bottom - 60f)
                    }
                    2 -> {
                        rect.right = (rect.right + dx).coerceAtLeast(rect.left + 60f)
                        rect.bottom = (rect.bottom + dy).coerceAtLeast(rect.top + 60f)
                    }
                    3 -> {
                        rect.offset(dx, dy)
                    }
                }
                lastX = x
                lastY = y
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun hypot(dx: Float, dy: Float): Float = kotlin.math.sqrt(dx * dx + dy * dy)
}
