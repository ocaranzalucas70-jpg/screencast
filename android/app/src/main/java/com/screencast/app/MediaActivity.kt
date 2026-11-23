
package com.screencast.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import android.widget.MediaController
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MediaActivity : ComponentActivity() {

    private lateinit var videoView: VideoView
    private lateinit var statusText: TextView

    private val selectMedia =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->

            if (uri != null) {
                playVideo(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
        }

        val title = TextView(this).apply {
            text = "Archivos y videos"
            textSize = 25f
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Seleccioná una película o video"
            textSize = 15f
            gravity = Gravity.CENTER
        }

        videoView = VideoView(this)

        val openButton = Button(this).apply {
            text = "ABRIR ARCHIVO"
            setOnClickListener {
                selectMedia.launch(
                    arrayOf(
                        "video/*",
                        "audio/*"
                    )
                )
            }
        }

        val stopButton = Button(this).apply {
            text = "DETENER"
            setOnClickListener {
                videoView.stopPlayback()
                statusText.text = "Reproducción detenida"
            }
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(openButton)
        layout.addView(stopButton)

        layout.addView(
            videoView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(layout)
    }

    private fun playVideo(uri: Uri) {

        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // El permiso puede ser temporal.
        }

        videoView.setMediaController(
            MediaController(this).apply {
                setAnchorView(videoView)
            }
        )

        videoView.setVideoURI(uri)

        videoView.setOnPreparedListener {
            statusText.text = "Reproduciendo archivo"
            videoView.start()
        }

        videoView.setOnErrorListener { _, _, _ ->
            statusText.text = "No se pudo reproducir este archivo"
            true
        }
    }

    override fun onDestroy() {
        videoView.stopPlayback()
        super.onDestroy()
    }
}
