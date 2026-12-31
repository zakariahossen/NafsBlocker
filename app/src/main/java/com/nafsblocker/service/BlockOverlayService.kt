package com.nafsblocker.service

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class BlockOverlayService : Service() {
    private var overlay: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_STICKY }
        remove()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_STICKY }
        val view = build(
            intent.getStringExtra(EXTRA_BLOCK_TYPE) ?: "Blocked",
            intent.getStringExtra(EXTRA_MATCHED_VALUE).orEmpty()
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        )
        getSystemService(WindowManager::class.java).addView(view, params)
        overlay = view
        return START_STICKY
    }

    private fun build(type: String, matched: String): View {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        fun label(s: String, size: Float, color: String) = TextView(this).apply {
            text = s; textSize = size; gravity = Gravity.CENTER
            setTextColor(Color.parseColor(color)); setPadding(0, px(8), 0, px(8))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(24), px(32), px(24), px(24))
            background = GradientDrawable().apply { setColor(Color.parseColor("#122120")); cornerRadius = 24 * d }
            addView(label("🌿", 48f, "#4FD1A5"))
            addView(label("Content Blocked by Nafs Blocker", 22f, "#E6F4F0"))
            addView(label(type, 16f, "#4FD1A5"))
            addView(label(matched, 14f, "#E6F4F0"))
            addView(label("Protect your peace. Take a breath and step back.", 15f, "#A9C4BD"))
            addView(Button(this@BlockOverlayService).apply {
                text = "Okay, take me back"
                setOnClickListener { remove(); stopSelf() }
            })
        }
        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#F20B1413"))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(px(24), px(24), px(24), px(24))
                addView(card, LinearLayout.LayoutParams(-1, -2))
            })
        }
    }

    private fun remove() {
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlay = null
    }

    override fun onDestroy() { remove(); super.onDestroy() }

    companion object { const val EXTRA_BLOCK_TYPE = "block_type"
        const val EXTRA_MATCHED_VALUE = "matched_value" }
}
