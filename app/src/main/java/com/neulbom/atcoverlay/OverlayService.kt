package com.neulbom.atcoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.widget.FrameLayout

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var root: FrameLayout? = null
    private var web: WebView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private val h = Handler(Looper.getMainLooper())
    private var hidden = false
    private val showRun = Runnable { showOverlay() }

    companion object {
        @Volatile
        var instance: OverlayService? = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(1, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra("url")?.takeIf { it.isNotBlank() }
            ?: "http://172.30.1.46:8790/float"
        if (root == null) build(url) else web?.loadUrl(url)
        return START_STICKY
    }

    private fun build(url: String) {
        val dm = resources.displayMetrics
        // 가로로 넓고 세로로 낮게 (위쪽 띠 형태)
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

        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.webViewClient = WebViewClient()
        wv.loadUrl(url)
        fl.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // 상단 드래그 핸들 (창 이동)
        val handle = View(this)
        handle.setBackgroundColor(0x3300AAFF)
        fl.addView(handle, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 64))
        var ix = 0; var iy = 0; var dx = 0f; var dy = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { ix = lp.x; iy = lp.y; dx = e.rawX; dy = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = ix + (e.rawX - dx).toInt()
                    lp.y = iy + (e.rawY - dy).toInt()
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                    true
                }
                else -> false
            }
        }

        // 우하단 리사이즈 핸들 (크기 조절)
        val rz = View(this)
        rz.setBackgroundColor(0x55FF8800.toInt())
        val rl = FrameLayout.LayoutParams(72, 72)
        rl.gravity = Gravity.BOTTOM or Gravity.END
        fl.addView(rz, rl)
        var iw = 0; var ih = 0; var rx = 0f; var ry = 0f
        rz.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { iw = lp.width; ih = lp.height; rx = e.rawX; ry = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.width = (iw + (e.rawX - rx)).toInt().coerceAtLeast(260)
                    lp.height = (ih + (e.rawY - ry)).toInt().coerceAtLeast(220)
                    try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                    true
                }
                else -> false
            }
        }

        root = fl
        web = wv
        try { wm.addView(fl, lp) } catch (_: Exception) {}
    }

    /** 접근성 서비스가 '다른 앱 입력 중'을 감지하면 호출 */
    fun onInputActivity() {
        h.post {
            h.removeCallbacks(showRun)
            hideOverlay()
            h.postDelayed(showRun, 2000)
        }
    }

    private fun hideOverlay() {
        val r = root ?: return
        if (!hidden) { r.visibility = View.GONE; hidden = true }
    }

    private fun showOverlay() {
        val r = root ?: return
        if (hidden) { r.visibility = View.VISIBLE; hidden = false }
    }

    private fun buildNotification(): Notification {
        val ch = "overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(ch, "복약확인", NotificationManager.IMPORTANCE_MIN)
            )
        }
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, ch) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setContentTitle("복약확인 떠있음")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        h.removeCallbacks(showRun)
        try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
        root = null
        web = null
        instance = null
    }
}
