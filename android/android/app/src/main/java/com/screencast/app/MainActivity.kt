package com.screencast.app

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Color

class MainActivity : Activity() {

    private lateinit var projectionManager: MediaProjectionManager

    private val projectionLauncher =
        registerForActivityResult(
            android.app.ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == Activity.RESULT_OK && result.data != null) {

                val serviceIntent = Intent(
                    this,
                    ScreenCaptureService::class.java
                ).apply {
                    putExtra("resultCode", result.resultCode)
                    putExtra("data", result.data)
                }

                startForegroundService(serviceIntent)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        projectionManager =
            getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.WHITE)
        }

        val title = TextView(this).apply {
            text = "ScreenCast"
            textSize = 32f
            setTextColor(Color.rgb(9, 36, 93))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Transmití tu pantalla a una TV"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
        }

        val startButton = Button(this).apply {
            text = "INICIAR TRANSMISIÓN"
            setOnClickListener {
                projectionLauncher.launch(
                    projectionManager.createScreenCaptureIntent()
                )
            }
        }

        val stopButton = Button(this).apply {
            text = "DETENER TRANSMISIÓN"
            setOnClickListener {
                stopService(
                    Intent(this@MainActivity, ScreenCaptureService::class.java)
                )
            }
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(startButton)
        layout.addView(stopButton)

        setContentView(layout)
    }
}
