
package com.screencast.app

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var projectionManager: MediaProjectionManager

    private val projectionLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == Activity.RESULT_OK && result.data != null) {

                val serviceIntent = Intent(
                    this,
                    ScreenCaptureService::class.java
                ).apply {
                    action = ScreenCaptureService.ACTION_START
                    putExtra(
                        ScreenCaptureService.EXTRA_RESULT_CODE,
                        result.resultCode
                    )
                    putExtra(
                        ScreenCaptureService.EXTRA_RESULT_DATA,
                        result.data
                    )
                }

                ContextCompat.startForegroundService(
                    this,
                    serviceIntent
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        projectionManager =
            getSystemService(MEDIA_PROJECTION_SERVICE)
                    as MediaProjectionManager

        createInterface()
    }

    private fun createInterface() {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val title = TextView(this).apply {
            text = "ScreenCast"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Conectá tu teléfono con tu TV"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(subtitle)

        addButton(layout, "INICIAR TRANSMISIÓN") {
            startScreenCapture()
        }

        addButton(layout, "DETENER TRANSMISIÓN") {
            stopScreenCapture()
        }

        addButton(layout, "IPTV · SMART TV") {
            openActivity(IPTVActivity::class.java)
        }

        addButton(layout, "ARCHIVOS Y VIDEOS") {
            openActivity(MediaActivity::class.java)
        }

        addButton(layout, "MÚSICA") {
            openActivity(MusicActivity::class.java)
        }

        addButton(layout, "FOTOS") {
            openActivity(PhotosActivity::class.java)
        }

        addButton(layout, "CONTROL REMOTO") {
            openActivity(RemoteActivity::class.java)
        }

        addButton(layout, "CONFIGURACIÓN") {
            openActivity(SettingsActivity::class.java)
        }

        setContentView(layout)
    }

    private fun addButton(
        layout: LinearLayout,
        text: String,
        action: () -> Unit
    ) {

        val button = Button(this).apply {
            this.text = text
            textSize = 14f
            setOnClickListener {
                action()
            }
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = 10
        }

        layout.addView(button, params)
    }

    private fun startScreenCapture() {
        val permissionIntent =
            projectionManager.createScreenCaptureIntent()

        projectionLauncher.launch(permissionIntent)
    }

    private fun stopScreenCapture() {
        val intent = Intent(
            this,
            ScreenCaptureService::class.java
        ).apply {
            action = ScreenCaptureService.ACTION_STOP
        }

        startService(intent)
    }

    private fun openActivity(activity: Class<*>) {
        startActivity(Intent(this, activity))
    }
}
