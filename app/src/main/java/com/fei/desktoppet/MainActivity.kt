package com.fei.desktoppet

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(0xFF101A36.toInt())
        }
        val title = TextView(this).apply {
            text = "蜚 · FEI 桌宠"
            textSize = 28f
            setTextColor(0xFFFFD98B.toInt())
            gravity = Gravity.CENTER
        }
        val desc = TextView(this).apply {
            text = "让蜚陪伴你的平板日常\n允许悬浮窗权限后，点击启动即可。\n\n单击：互动   双击：开心\n上滑：跳跃   长按：变身\n拖动：移动位置"
            textSize = 16f
            setTextColor(0xFFE8EEFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        }
        val permission = Button(this).apply {
            text = "① 设置悬浮窗权限"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
        }
        val start = Button(this).apply {
            text = "② 启动蜚桌宠"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    desc.text = "请先授予悬浮窗权限，再点击启动。"
                } else {
                    val i = Intent(this@MainActivity, FeiOverlayService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
                    desc.text = "蜚已经出现在屏幕上啦！\n可返回桌面或打开其他应用。"
                }
            }
        }
        val stop = Button(this).apply {
            text = "③ 关闭蜚桌宠"
            setOnClickListener { stopService(Intent(this@MainActivity, FeiOverlayService::class.java)) }
        }
        listOf(title, desc, permission, start, stop).forEach { v ->
            root.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14 })
        }
        setContentView(root)
    }
}
