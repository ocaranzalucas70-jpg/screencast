
package com.screencast.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Bitmap
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import org.webrtc.VideoTrack
import java.security.SecureRandom

class TVActivity : Activity() {

    private lateinit var roomCode: String
    private lateinit var status: TextView
    private lateinit var video: VideoView
    private lateinit var qrImage: ImageView
    private lateinit var codeText: TextView
    private lateinit var screen: LinearLayout

    private lateinit var webRTC: WebRTCManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        roomCode = (100000 + SecureRandom().nextInt(900000)).toString()

        createInterface()
        generateQR()
        initializeWebRTC()
        connectRoom()
    }

    private fun createInterface() {

        screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(35, 25, 35, 25)
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val title = TextView(this).apply {
            text = "ScreenCast TV"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Conectá tu teléfono para comenzar"
            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        qrImage = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        codeText = TextView(this).apply {
            text = roomCode
            textSize = 42f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            text = "Iniciando WebRTC..."
            textSize = 18f
            setTextColor(Color.YELLOW)
            gravity = Gravity.CENTER
        }

        video = VideoView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
        }

        screen.addView(title)
        screen.addView(subtitle)

        screen.addView(
            qrImage,
            LinearLayout.LayoutParams(260, 260).apply {
                gravity = Gravity.CENTER
                topMargin = 20
            }
        )

        screen.addView(
            TextView(this).apply {
                text = "CÓDIGO DE CONEXIÓN"
                textSize = 16f
                setTextColor(Color.LTGRAY)
                gravity = Gravity.CENTER
            }
        )

        screen.addView(codeText)
        screen.addView(status)

        screen.addView(
            video,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1,
                1f
            )
        )

        setContentView(screen)
    }

    private fun initializeWebRTC() {

        webRTC = WebRTCManager(
            context = this,
            isSender = false,
            onRemoteVideo = { track: VideoTrack ->
                runOnUiThread {
                    status.text = "Señal de video recibida"
                }
            },
            onStatus = { message ->
                runOnUiThread {
                    status.text = message
                }
            }
        )

        webRTC.initialize()
    }

    private fun generateQR() {
        try {
            val content = "screencast://connect?room=$roomCode"

            val matrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                400,
                400
            )

            val bitmap = Bitmap.createBitmap(
                400,
                400,
                Bitmap.Config.RGB_565
            )

            for (x in 0 until 400) {
                for (y in 0 until 400) {
                    bitmap.setPixel(
                        x,
                        y,
                        if (matrix[x, y]) Color.BLACK else Color.WHITE
                    )
                }
            }

            qrImage.setImageBitmap(bitmap)

        } catch (e: Exception) {
            status.text = "No se pudo generar el QR"
        }
    }

    private fun connectRoom() {

        ConnectionManager.onConnected = {
            runOnUiThread {
                status.text = "Esperando conexión del teléfono..."
                status.setTextColor(Color.GREEN)
            }
        }

        ConnectionManager.onDisconnected = {
            runOnUiThread {
                status.text = "Conexión perdida"
                status.setTextColor(Color.RED)
            }
        }

        ConnectionManager.onError = { error ->
            runOnUiThread {
                status.text = error
            }
        }

        ConnectionManager.onMessage = { message ->
            runOnUiThread {
                handleMessage(message)
            }
        }

        ConnectionManager.connect(roomCode)
    }

    private fun handleMessage(message: JSONObject) {

        var data = message

        repeat(3) {
            val nested = data.optJSONObject("data")
                ?: data.optJSONObject("payload")

            if (nested != null) {
                data = nested
            }
        }

        when (data.optString("type")) {

            "offer",
            "answer",
            "ice-candidate" -> {
                webRTC.handleSignal(data)
            }

            "playback" -> {
                val url = data.optString("url")

                if (url.startsWith("https://") ||
                    url.startsWith("http://")) {
                    playVideo(url)
                }
            }

            "remote-command" -> {
                handleCommand(data.optString("command"))
            }

            "peer-joined" -> {
                status.text = "Teléfono conectado"
            }
        }
    }

    private fun playVideo(url: String) {

        qrImage.visibility = View.GONE
        codeText.visibility = View.GONE
        video.visibility = View.VISIBLE

        video.setVideoPath(url)

        video.setOnPreparedListener {
            status.text = "Reproduciendo"
            video.start()
        }

        video.setOnErrorListener { _, _, _ ->
            status.text = "No se pudo reproducir el video"
            true
        }
    }

    private fun handleCommand(command: String) {

        when (command.uppercase()) {

            "PLAY" -> video.start()

            "PAUSE" -> video.pause()

            "STOP" -> video.stopPlayback()

            "MUTE" -> {
                // Control de audio pendiente.
            }

            "REWIND" -> video.seekTo(
                (video.currentPosition - 10000).coerceAtLeast(0)
            )

            "FORWARD" -> video.seekTo(
                video.currentPosition + 10000
            )
        }
    }

    override fun onDestroy() {
        webRTC.close()
        ConnectionManager.disconnect()
        video.stopPlayback()
        super.onDestroy()
    }
}
