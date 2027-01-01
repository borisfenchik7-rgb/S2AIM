package com.s2aim

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val REQUEST_CODE = 1001
    private lateinit var projectionManager: MediaProjectionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val prefs = getSharedPreferences("s2aim", MODE_PRIVATE)
        val switchAim = findViewById<Switch>(R.id.switchAim)
        val switchFire = findViewById<Switch>(R.id.switchFire)
        val seekFireHold = findViewById<SeekBar>(R.id.seekFireHold)
        val tvFireHold = findViewById<TextView>(R.id.tvFireHold)
        val seekAlpha = findViewById<SeekBar>(R.id.seekAlpha)
        val tvAlpha = findViewById<TextView>(R.id.tvAlpha)

        switchAim.isChecked = prefs.getBoolean("aim", true)
        switchFire.isChecked = prefs.getBoolean("fire", false)

        val savedHold = prefs.getInt("fire_hold", 500)
        seekFireHold.progress = (savedHold - 100).coerceIn(0, 900)
        tvFireHold.text = "Удержание огня: $savedHold мс"

        val savedAlpha = prefs.getInt("overlay_alpha", 60)
        seekAlpha.progress = savedAlpha
        tvAlpha.text = "Прозрачность кнопки: $savedAlpha%"

        switchAim.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("aim", isChecked).apply()
        }
        switchFire.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("fire", isChecked).apply()
        }

        seekFireHold.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = progress + 100
                tvFireHold.text = "Удержание огня: $value мс"
                prefs.edit().putInt("fire_hold", value).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvAlpha.text = "Прозрачность кнопки: $progress%"
                prefs.edit().putInt("overlay_alpha", progress).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            val intent = projectionManager.createScreenCaptureIntent()
            startActivityForResult(intent, REQUEST_CODE)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, OverlayService::class.java))
            val serviceIntent = Intent(this, AimService::class.java).apply {
                putExtra("resultCode", resultCode)
                putExtra("data", data)
            }
            startForegroundService(serviceIntent)
        }
    }
}
