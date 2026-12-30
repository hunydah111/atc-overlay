package com.neulbom.atcoverlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var sp: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sp = getSharedPreferences("cfg", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 72, 48, 48)
        }

        val title = TextView(this).apply {
            text = "복약확인 오버레이"
            textSize = 24f
        }
        val guide = TextView(this).apply {
            text = "아래 1→2 순서로 권한을 켠 뒤 3)으로 띄우세요.\n주차앱 입력칸을 누르면 자동으로 숨고, 입력이 멈추면 2초 뒤 다시 뜹니다."
            textSize = 14f
            setPadding(0, 16, 0, 16)
        }

        val url = EditText(this).apply {
            hint = "PC 주소 (예: http://172.30.1.46:8790)"
            setText(sp.getString("url", "http://172.30.1.46:8790"))
            textSize = 14f
        }
        val save = Button(this).apply { text = "주소 저장" }
        save.setOnClickListener {
            sp.edit().putString("url", url.text.toString().trim()).apply()
            toast("주소 저장됨")
        }

        val b1 = Button(this).apply { text = "1) 다른 앱 위에 표시 권한" }
        b1.setOnClickListener {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }

        val b2 = Button(this).apply { text = "2) 접근성 켜기 (복약확인)" }
        b2.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            toast("목록에서 '복약확인'을 켜주세요")
        }

        val b3 = Button(this).apply { text = "3) 복약창 띄우기" }
        b3.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                toast("먼저 1) 권한을 허용하세요")
                return@setOnClickListener
            }
            val i = Intent(this, OverlayService::class.java)
            i.putExtra("url", sp.getString("url", "")?.trim())
            startService(i)
            toast("복약창 띄움")
        }

        val b4 = Button(this).apply { text = "복약창 끄기" }
        b4.setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            toast("복약창 끔")
        }

        listOf(title, guide, url, save, b1, b2, b3, b4).forEach { root.addView(it, lp()) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun lp() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = 28 }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}
