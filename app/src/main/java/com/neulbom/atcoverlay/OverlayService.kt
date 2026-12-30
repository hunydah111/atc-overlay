package com.neulbom.atcoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var content: FrameLayout? = null
    private var bubble: TextView? = null
    private var web: WebView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private var savedW = 0
    private var savedH = 0
    private var bubbleMode = false
    private var base = "http://172.30.1.46:8790"
    private var startIndex = 0
    private val PAGE = 4
    private val BUB = 150

    companion object {
        @Volatile var instance: OverlayService? = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(1, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("url")?.takeIf { it.isNotBlank() }?.let { base = originOf(it) }
        if (root == null) build() else { showMain(); web?.loadUrl(padUrl()) }
        return START_STICKY
    }

    private fun originOf(u: String): String {
        val m = Regex("^(https?://[^/]+)").find(u.trim())
        return m?.groupValues?.get(1) ?: u.trim().trimEnd('/')
    }

    private fun padUrl() = "$base/?max=$PAGE&start=$startIndex"

    private fun build() {
        val dm = resources.displayMetrics
        val w = (dm.widthPixels * 0.92).toInt()
        val hgt = (dm.heightPixels * 0.40).toInt()
        savedW = w; savedH = hgt

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        lp = WindowManager.LayoutParams(
            w, hgt, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - w) / 2
            y = 40
        }

        val fl = FrameLayout(this)
        val c = FrameLayout(this)

        // 1) 웹뷰 (복약 내용)
        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.webViewClient = WebViewClient()
        wv.loadUrl(padUrl())
        c.addView(wv, FrameLayout.LayoutParams(-1, -1))
        web = wv

        // 2) 탭 캐처 — 본문 아무 데나 누르면 동그라미로 축소
        val catcher = View(this)
        catcher.setBackgroundColor(Color.TRANSPARENT)
        catcher.setOnClickListener { hideToBubble() }
        c.addView(catcher, FrameLayout.LayoutParams(-1, -1))

        // 3) 상단 드래그 핸들
        val handle = View(this)
        handle.setBackgroundColor(0x3300AAFF)
        c.addView(handle, FrameLayout.LayoutParams(-1, 56))
        var ix = 0; var iy = 0; var dx = 0f; var dy = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { ix = lp.x; iy = lp.y; dx = e.rawX; dy = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = ix + (e.rawX - dx).toInt(); lp.y = iy + (e.rawY - dy).toInt()
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}; true
                }
                else -> false
            }
        }

        // 4) 끄기 버튼 (오른쪽 위)
        val off = Button(this).apply { text = "— 접기"; textSize = 11f; setBackgroundColor(0xCC455A64.toInt()); setTextColor(Color.WHITE) }
        off.setOnClickListener { hideToBubble() }
        c.addView(off, FrameLayout.LayoutParams(-2, 64).apply {
            gravity = Gravity.TOP or Gravity.END; topMargin = 2; rightMargin = 2
        })

        // 5) 이전 / 다음 (왼쪽 아래)
        val prev = Button(this).apply { text = "◀ 이전"; textSize = 12f }
        val next = Button(this).apply { text = "다음 ▶"; textSize = 12f }
        prev.setOnClickListener { page(-PAGE) }
        next.setOnClickListener { page(PAGE) }
        c.addView(prev, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.START; leftMargin = 8; bottomMargin = 8
        })
        c.addView(next, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.START; leftMargin = 150; bottomMargin = 8
        })

        // 6) 우하단 리사이즈
        val rz = View(this)
        rz.setBackgroundColor(0x55FF8800.toInt())
        c.addView(rz, FrameLayout.LayoutParams(72, 72).apply {
            gravity = Gravity.BOTTOM or Gravity.END
        })
        var iw = 0; var ih = 0; var rx = 0f; var ry = 0f
        rz.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { iw = lp.width; ih = lp.height; rx = e.rawX; ry = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.width = (iw + (e.rawX - rx)).toInt().coerceAtLeast(320)
                    lp.height = (ih + (e.rawY - ry)).toInt().coerceAtLeast(180)
                    savedW = lp.width; savedH = lp.height
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}; true
                }
                else -> false
            }
        }

        fl.addView(c, FrameLayout.LayoutParams(-1, -1))
        content = c

        // 7) 축소된 동그라미 "약"
        val bub = TextView(this).apply {
            text = "약"; textSize = 20f; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(0xEE1E88E5.toInt())
            }
            visibility = View.GONE
        }
        var bix = 0; var biy = 0; var bdx = 0f; var bdy = 0f; var moved = false
        bub.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { bix = lp.x; biy = lp.y; bdx = e.rawX; bdy = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - bdx) > 12 || abs(e.rawY - bdy) > 12) moved = true
                    lp.x = bix + (e.rawX - bdx).toInt(); lp.y = biy + (e.rawY - bdy).toInt()
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}; true
                }
                MotionEvent.ACTION_UP -> { if (!moved) showMain(); true }
                else -> false
            }
        }
        fl.addView(bub, FrameLayout.LayoutParams(BUB, BUB))
        bubble = bub

        root = fl
        try { wm.addView(fl, lp) } catch (_: Exception) {}
    }

    private fun page(delta: Int) {
        val target = (startIndex + delta).coerceAtLeast(0)
        web?.evaluateJavascript("__setStart($target)") { r ->
            r?.replace("\"", "")?.trim()?.toIntOrNull()?.let { startIndex = it }
        }
    }

    /** 창을 눌렀거나 다른 앱 상호작용 → 동그라미로 축소, 그대로 유지 */
    fun hideToBubble() {
        Handler(Looper.getMainLooper()).post {
            if (bubbleMode || root == null) return@post
            content?.visibility = View.GONE
            bubble?.visibility = View.VISIBLE
            lp.width = BUB; lp.height = BUB
            try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
            bubbleMode = true
        }
    }

    /** (호환) 접근성 서비스가 부르는 이름 */
    fun onInputActivity() = hideToBubble()

    private fun showMain() {
        if (!bubbleMode) return
        bubble?.visibility = View.GONE
        content?.visibility = View.VISIBLE
        lp.width = savedW; lp.height = savedH
        try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
        bubbleMode = false
    }

    private fun buildNotification(): Notification {
        val ch = "overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(ch, "복약확인", NotificationManager.IMPORTANCE_MIN))
        }
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, ch) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setContentTitle("복약확인 떠있음").setSmallIcon(android.R.drawable.ic_dialog_info).build()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
        root = null; content = null; bubble = null; web = null; instance = null
    }
}
