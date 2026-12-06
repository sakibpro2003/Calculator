package com.bytecalc.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.bytecalc.app.MainActivity
import com.bytecalc.app.R
import com.bytecalc.app.data.HistoryDb
import com.bytecalc.app.data.Store
import com.bytecalc.app.engine.Engine
import com.bytecalc.app.engine.Fmt
import kotlin.math.abs

/**
 * Floating calculator drawn over other apps. Built with plain Views (no Compose) to stay tiny.
 * Collapsed: a draggable yellow bubble. Tap it to open a compact calculator panel.
 */
class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var expr = ""
    private var justDone = false
    private lateinit var exprView: TextView
    private lateinit var resultView: TextView

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        Store.get(this) // loads settings (angle, formatting)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        startAsForeground()
        if (bubble == null && panel == null) showBubble()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Floating calculator", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("ByteCalc floating calculator")
            .setContentText("Tap the bubble to calculate. Tap Close here to remove it.")
            .setContentIntent(open)
            .addAction(0, "Close", stop)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 7, n, type)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun overlayParams(w: Int, h: Int, focusable: Boolean = false) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun round(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val v = TextView(this).apply {
            text = "01"; gravity = Gravity.CENTER; setTextColor(0xFF000000.toInt()); textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(YELLOW) }
            elevation = dp(6).toFloat()
        }
        val p = bubbleParams ?: overlayParams(dp(56), dp(56)).apply { x = dp(12); y = dp(220) }
        bubbleParams = p
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    p.x = startX + dx.toInt(); p.y = startY + dy.toInt()
                    runCatching { wm.updateViewLayout(v, p) }; true
                }
                MotionEvent.ACTION_UP -> { if (!moved) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); expand() }; true }
                else -> false
            }
        }
        wm.addView(v, p)
        bubble = v
    }

    private fun expand() {
        bubble?.let { runCatching { wm.removeView(it) } }; bubble = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(0xF2000000.toInt(), 22)
            setPadding(dp(10), dp(8), dp(10), dp(10))
            elevation = dp(8).toFloat()
        }
        // header: title + minimise + open app + close
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply { text = "ByteCalc"; setTextColor(YELLOW); textSize = 14f; typeface = Typeface.DEFAULT_BOLD },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun headerBtn(label: String, onClick: () -> Unit) = TextView(this).apply {
            text = label; setTextColor(0xFFFFFFFF.toInt()); textSize = 18f; setPadding(dp(10), dp(2), dp(10), dp(2))
            setOnClickListener { onClick() }
        }
        header.addView(headerBtn("⤢") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); collapse()
        })
        header.addView(headerBtn("–") { collapse() })
        header.addView(headerBtn("✕") { stopSelf() })
        root.addView(header)

        exprView = TextView(this).apply { setTextColor(0xFF8E8E93.toInt()); textSize = 16f; gravity = Gravity.END; maxLines = 2 }
        resultView = TextView(this).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 28f; gravity = Gravity.END; maxLines = 1 }
        root.addView(exprView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(resultView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val rows = listOf(
            listOf("C", "( )", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"), listOf("0", ".", "⌫", "=")
        )
        rows.forEach { r ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            r.forEach { k ->
                val isEq = k == "="
                val isOp = k in listOf("÷", "×", "−", "+", "C", "( )", "%", "⌫")
                val key = TextView(this).apply {
                    text = k; gravity = Gravity.CENTER; textSize = 20f
                    setTextColor(if (isEq) 0xFF000000.toInt() else if (isOp) YELLOW else 0xFFFFFFFF.toInt())
                    background = round(if (isEq) YELLOW else 0xFF1C1C1E.toInt(), 12)
                    setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); press(k) }
                    if (k == "⌫") setOnLongClickListener { expr = ""; refresh(); true }
                }
                row.addView(key, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            root.addView(row)
        }
        val wrap = FrameLayout(this).apply { addView(root) }
        val p = overlayParams(dp(280), WindowManager.LayoutParams.WRAP_CONTENT).apply {
            x = (bubbleParams?.x ?: dp(12)).coerceAtMost(resources.displayMetrics.widthPixels - dp(290)).coerceAtLeast(0)
            y = bubbleParams?.y ?: dp(200)
        }
        wm.addView(wrap, p)
        panel = wrap
        refresh()
    }

    private fun collapse() {
        panel?.let { runCatching { wm.removeView(it) } }; panel = null
        showBubble()
    }

    private fun press(k: String) {
        val ops = "+−×÷"
        when (k) {
            "C" -> { expr = ""; justDone = false }
            "⌫" -> { expr = if (justDone) "" else expr.dropLast(1); justDone = false }
            "( )" -> {
                val open = expr.count { it == '(' } - expr.count { it == ')' }
                val last = expr.lastOrNull()
                expr += if (open <= 0 || last == null || last in ops || last == '(') "(" else ")"
                justDone = false
            }
            "=" -> {
                val v = Engine.tryEval(expr)
                if (v != null) {
                    HistoryDb.get(this).add(expr, Fmt.plain(v), "Floating")
                    Engine.vars["ans"] = v
                    expr = Fmt.plain(v); justDone = true
                }
                refresh(isFinal = v == null); return
            }
            else -> {
                if (justDone && k !in ops && k != "%") expr = ""
                justDone = false
                if (k in ops && expr.isNotEmpty() && expr.last() in ops) expr = expr.dropLast(1)
                expr += k
            }
        }
        refresh()
    }

    private fun refresh(isFinal: Boolean = false) {
        if (!::exprView.isInitialized) return
        exprView.text = expr
        val v = Engine.tryEval(expr)
        resultView.text = when {
            expr.isEmpty() -> "0"
            v != null -> Fmt.format(v)
            isFinal -> "Error"
            else -> resultView.text
        }
        resultView.setTextColor(if (justDone) YELLOW else 0xFFFFFFFF.toInt())
    }

    override fun onDestroy() {
        bubble?.let { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        bubble = null; panel = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.bytecalc.app.STOP_BUBBLE"
        private const val CHANNEL = "bubble"
        private const val YELLOW = 0xFFFFD60A.toInt()
    }
}
