package com.screencast.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.security.SecureRandom

class TVActivity : Activity() {

    private companion object {
        const val REQUEST_SELECT_FOLDER = 2001
    }

    private lateinit var roomCode: String
    private lateinit var status: TextView
    private lateinit var folderStatus: TextView
    private lateinit var selectFolderButton: Button
    private lateinit var video: VideoView
    private lateinit var qrImage: ImageView
    private lateinit var codeText: TextView
    private lateinit var codeLabel: TextView
    private lateinit var titleText: TextView
    private lateinit var subtitleText: TextView
    private lateinit var screen: LinearLayout

    private lateinit var eglBase: EglBase
    private lateinit var surfaceViewRenderer: SurfaceViewRenderer
    private var currentVideoTrack: VideoTrack? = null
    private var rendererInitialized = false

    private lateinit var iptvPlayer: IPTVPlayer
    private lateinit var webRTC: WebRTCManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        eglBase = EglBase.create()
        roomCode = (100000 + SecureRandom().nextInt(900000)).toString()

        createInterface()
        initIPTVPlayer()
        updateFolderStatus()
        initSurfaceRenderer()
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

        titleText = TextView(this).apply {
            text = "ScreenCast TV"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        subtitleText = TextView(this).apply {
            text = "Conectá tu teléfono para comenzar"
            textSize = 18f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        qrImage = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        codeLabel = TextView(this).apply {
            text = "CÓDIGO DE CONEXIÓN"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        codeText = TextView(this).apply {
            text = roomCode
            textSize = 42f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        folderStatus = TextView(this).apply {
            text = "Carpeta: verificando..."
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        selectFolderButton = Button(this).apply {
            text = "Elegir carpeta"
            textSize = 16f
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener {
                openFolderPicker()
            }
        }

        status = TextView(this).apply {
            text = "Iniciando WebRTC..."
            textSize = 18f
            setTextColor(Color.YELLOW)
            gravity = Gravity.CENTER
        }

        surfaceViewRenderer = SurfaceViewRenderer(this).apply {
            visibility = View.GONE
        }

        video = VideoView(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
        }

        screen.addView(titleText)
        screen.addView(subtitleText)

        screen.addView(
            qrImage,
            LinearLayout.LayoutParams(240, 240).apply {
                gravity = Gravity.CENTER
                topMargin = 16
            }
        )

        screen.addView(codeLabel)
        screen.addView(codeText)
        screen.addView(folderStatus)

        screen.addView(
            selectFolderButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
                topMargin = 10
                bottomMargin = 10
            }
        )

        screen.addView(status)

        screen.addView(
            surfaceViewRenderer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 12
            }
        )

        screen.addView(
            video,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 12
            }
        )

        setContentView(screen)
    }

    private fun initIPTVPlayer() {
        iptvPlayer = IPTVPlayer(
            videoView = video,
            onStatus = { message ->
                runOnUiThread {
                    status.text = message
                }
            },
            onError = { error ->
                runOnUiThread {
                    status.text = error
                    status.setTextColor(Color.RED)
                }
            }
        )
    }

    private fun openFolderPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
            StorageManager.getFolder(this@TVActivity)?.let { currentUri ->
                putExtra("android.provider.extra.INITIAL_URI", currentUri)
            }
        }

        try {
            startActivityForResult(intent, REQUEST_SELECT_FOLDER)
        } catch (_: Exception) {
            status.text = "Este televisor no tiene selector de carpetas compatible"
            status.setTextColor(Color.RED)
        }
    }

    private fun updateFolderStatus() {
        if (StorageManager.isConfigured(this)) {
            folderStatus.text = "Carpeta ScreenCast configurada"
            folderStatus.setTextColor(Color.GREEN)
        } else {
            folderStatus.text = "Carpeta no configurada (elegí una para recibir archivos)"
            folderStatus.setTextColor(Color.YELLOW)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_SELECT_FOLDER && resultCode == RESULT_OK) {
            val treeUri: Uri? = data?.data
            if (treeUri != null) {
                val flags = data.flags and
                    (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

                try {
                    if (flags != 0) {
                        contentResolver.takePersistableUriPermission(treeUri, flags)
                    }
                } catch (_: SecurityException) {
                    // Algunos proveedores no otorgan permiso persistente pero permiten el acceso de sesión
                }

                StorageManager.saveFolder(this, treeUri)
                val created = StorageManager.createScreenCastFolder(this)
                updateFolderStatus()

                if (created != null) {
                    status.text = "Carpeta ScreenCast lista para recibir archivos"
                    status.setTextColor(Color.GREEN)
                } else {
                    status.text = "Carpeta guardada, pero no se pudo crear ScreenCast"
                    status.setTextColor(Color.YELLOW)
                }
            }
        }
    }

    private fun initSurfaceRenderer() {
        try {
            surfaceViewRenderer.init(eglBase.eglBaseContext, null)
            surfaceViewRenderer.setEnableHardwareScaler(true)
            surfaceViewRenderer.setMirror(false)
            rendererInitialized = true
        } catch (e: Exception) {
            rendererInitialized = false
            status.text = "Error iniciando visor de pantalla: ${e.message}"
        }
    }

    private fun showRemoteVideoTrack(track: VideoTrack) {
        if (!rendererInitialized) return

        currentVideoTrack?.removeSink(surfaceViewRenderer)
        currentVideoTrack = track

        iptvPlayer.stop()
        video.visibility = View.GONE

        titleText.visibility = View.GONE
        subtitleText.visibility = View.GONE
        qrImage.visibility = View.GONE
        codeLabel.visibility = View.GONE
        codeText.visibility = View.GONE
        folderStatus.visibility = View.GONE
        selectFolderButton.visibility = View.GONE

        surfaceViewRenderer.visibility = View.VISIBLE
        track.addSink(surfaceViewRenderer)
    }

    private fun initializeWebRTC() {

        webRTC = WebRTCManager(
            context = this,
            isSender = false,
            onRemoteVideo = { track: VideoTrack ->
                runOnUiThread {
                    status.text = "Duplicando pantalla"
                    showRemoteVideoTrack(track)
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

                if (IPTVManager.isValidUrl(url)) {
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

        currentVideoTrack?.removeSink(surfaceViewRenderer)
        currentVideoTrack = null
        surfaceViewRenderer.visibility = View.GONE

        titleText.visibility = View.GONE
        subtitleText.visibility = View.GONE
        qrImage.visibility = View.GONE
        codeLabel.visibility = View.GONE
        codeText.visibility = View.GONE
        folderStatus.visibility = View.GONE
        selectFolderButton.visibility = View.GONE
        video.visibility = View.VISIBLE

        iptvPlayer.play(url)
    }

    private fun handleCommand(command: String) {

        when (command.uppercase()) {

            "PLAY" -> iptvPlayer.resume()

            "PAUSE" -> iptvPlayer.pause()

            "STOP" -> iptvPlayer.stop()

            "MUTE" -> iptvPlayer.toggleMute()

            "REWIND" -> iptvPlayer.seekBy(-10000)

            "FORWARD" -> iptvPlayer.seekBy(10000)
        }
    }

    override fun onDestroy() {
        currentVideoTrack?.removeSink(surfaceViewRenderer)
        currentVideoTrack = null

        if (rendererInitialized) {
            surfaceViewRenderer.release()
            rendererInitialized = false
        }

        iptvPlayer.release()
        webRTC.close()
        ConnectionManager.disconnect()

        try {
            eglBase.release()
        } catch (_: Exception) {}

        super.onDestroy()
    }
}
