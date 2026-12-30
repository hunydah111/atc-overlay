package com.neulbom.atcoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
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

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var web: WebView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private val h = Handler(Looper.getMainLooper())
    private var hidden = false
    private val showRun = Runnable { showOverlay() }
    private var base = "http://172.30.1.46:8790"
    private var startIndex = 0
    private val PAGE = 4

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
        if (root == null) build() else web?.loadUrl(padUrl())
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

        // 1) 웹뷰 (복약 내용, 표시용)
        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.webViewClient = WebViewClient()
        wv.loadUrl(padUrl())
        fl.addView(wv, FrameLayout.LayoutParams(-1, -1))
        web = wv

        // 2) 탭 캐처 — 창 아무 데나 누르면 숨김(뒤의 주차칸을 누르기 편하게)
        val catcher = View(this)
        catcher.setBackgroundColor(Color.TRANSPARENT)
        catcher.setOnClickListener { onInputActivity() }
        fl.addView(catcher, FrameLayout.LayoutParams(-1, -1))

        // 3) 상단 드래그 핸들 (이동)
        val handle = View(this)
        handle.setBackgroundColor(0x3300AAFF)
        fl.addView(handle, FrameLayout.LayoutParams(-1, 56))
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

        // 4) 이전 / 다음 버튼 (왼쪽 아래)
        val prev = Button(this).apply { text = "◀ 이전"; textSize = 12f }
        val next = Button(this).apply { text = "다음 ▶"; textSize = 12f }
        prev.setOnClickListener { page(-PAGE) }
        next.setOnClickListener { page(PAGE) }
        fl.addView(prev, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.START; leftMargin = 8; bottomMargin = 8
        })
        fl.addView(next, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.START; leftMargin = 150; bottomMargin = 8
        })

        // 5) 우하단 리사이즈 핸들
        val rz = View(this)
        rz.setBackgroundColor(0x55FF8800.toInt())
        fl.addView(rz, FrameLayout.LayoutParams(72, 72).apply {
            gravity = Gravity.BOTTOM or Gravity.END
        })
        var iw = 0; var ih = 0; var rx = 0f; var ry = 0f
        rz.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { iw = lp.width; ih = lp.height; rx = e.rawX; ry = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.width = (iw + (e.rawX - rx)).toInt().coerceAtLeast(320)
                    lp.height = (ih + (e.rawY - ry)).toInt().coerceAtLeast(180)
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}; true
                }
                else -> false
            }
        }

        root = fl
        try { wm.addView(fl, lp) } catch (_: Exception) {}
    }

    private fun page(delta: Int) {
        val target = (startIndex + delta).coerceAtLeast(0)
        web?.evaluateJavascript("__setStart($target)") { r ->
            r?.replace("\"", "")?.trim()?.toIntOrNull()?.let { startIndex = it }
        }
    }

    /** 창을 눌렀거나, 다른 앱에서 상호작용 중 → 숨김 + 2초 뒤 복귀 */
    fun onInputActivity() {
        h.post {
            h.removeCallbacks(showRun)
            hideOverlay()
            h.postDelayed(showRun, 2000)
        }
    }

    private fun hideOverlay() { root?.let { if (!hidden) { it.visibility = View.GONE; hidden = true } } }
    private fun showOverlay() { root?.let { if (hidden) { it.visibility = View.VISIBLE; hidden = false } } }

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
        h.removeCallbacks(showRun)
        try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
        root = null; web = null; instance = null
    }
}
