package com.s2aim

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingButton: View
    private lateinit var menuView: View
    private var menuVisible = false

    override fun onCreate() {
    super.onCreate()

    val channelId = "overlay_channel"
    val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            channelId,
            "S2Aim Overlay",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }
    val notification = Notification.Builder(this, channelId)
        .setContentTitle("S2Aim")
        .setContentText("Overlay running")
        .setSmallIcon(android.R.drawable.ic_menu_info_details)
        .build()
    startForeground(2, notification)

    windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    createFloatingButton()
    createMenu()
}

    private fun createFloatingButton() {
        val prefs = getSharedPreferences("s2aim", MODE_PRIVATE)
        val alpha = prefs.getInt("overlay_alpha", 60) / 100f

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 100
        params.y = 100

        floatingButton = Button(this).apply {
            text = "S2"
            this.alpha = alpha
        }

        floatingButton.setOnClickListener {
            if (menuVisible) hideMenu() else showMenu()
        }

        floatingButton.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager.updateViewLayout(floatingButton, params)
                        return true
                    }
                }
                return false
            }
        })

        windowManager.addView(floatingButton, params)
    }

    private fun createMenu() {
        menuView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0x88000000.toInt())
            setPadding(32, 32, 32, 32)
        }

        val prefs = getSharedPreferences("s2aim", MODE_PRIVATE)

        val switchAim = Switch(this).apply {
            text = "Автоаим"
            isChecked = prefs.getBoolean("aim", true)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("aim", checked).apply()
            }
        }

        val switchFire = Switch(this).apply {
            text = "Автострельба"
            isChecked = prefs.getBoolean("fire", false)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("fire", checked).apply()
            }
        }

        (menuView as LinearLayout).addView(switchAim)
        (menuView as LinearLayout).addView(switchFire)
    }

    private fun showMenu() {
        if (!menuVisible) {
            windowManager.addView(menuView, getMenuParams())
            menuVisible = true
        }
    }

    private fun hideMenu() {
        if (menuVisible) {
            windowManager.removeView(menuView)
            menuVisible = false
        }
    }
    
    private fun getMenuParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (menuVisible) hideMenu()
        windowManager.removeView(floatingButton)
        super.onDestroy()
    }
}
