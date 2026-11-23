
package com.screencast.app

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MusicActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private lateinit var songTitle: TextView

    private val selectSong =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->

            uri?.let { playMusic(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }

        val title = TextView(this).apply {
            text = "ScreenCast Music"
            textSize = 28f
            gravity = Gravity.CENTER
        }

        songTitle = TextView(this).apply {
            text = "Ninguna canción seleccionada"
            textSize = 16f
            gravity = Gravity.CENTER
        }

        val openButton = Button(this).apply {
            text = "SELECCIONAR CANCIÓN"
            setOnClickListener {
                selectSong.launch(arrayOf("audio/*"))
            }
        }

        val playButton = Button(this).apply {
            text = "REPRODUCIR"
            setOnClickListener {
                mediaPlayer?.let {
                    if (!it.isPlaying) it.start()
                }
            }
        }

        val pauseButton = Button(this).apply {
            text = "PAUSAR"
            setOnClickListener {
                mediaPlayer?.let {
                    if (it.isPlaying) it.pause()
                }
            }
        }

        val stopButton = Button(this).apply {
            text = "DETENER"
            setOnClickListener {
                stopMusic()
            }
        }

        layout.addView(title)
        layout.addView(songTitle)
        layout.addView(openButton)
        layout.addView(playButton)
        layout.addView(pauseButton)
        layout.addView(stopButton)

        setContentView(layout)
    }

    private fun playMusic(uri: Uri) {

        stopMusic()

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(this@MusicActivity, uri)

                setOnPreparedListener {
                    it.start()
                    songTitle.text = "Reproduciendo música"
                }

                setOnCompletionListener {
                    songTitle.text = "Reproducción finalizada"
                }

                setOnErrorListener { _, _, _ ->
                    songTitle.text = "Error al reproducir"
                    true
                }

                prepareAsync()
            }
        } catch (e: Exception) {
            songTitle.text = "No se pudo abrir el archivo"
        }
    }

    private fun stopMusic() {
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (_: IllegalStateException) {
            }

            it.release()
        }

        mediaPlayer = null
    }

    override fun onDestroy() {
        stopMusic()
        super.onDestroy()
    }
}
