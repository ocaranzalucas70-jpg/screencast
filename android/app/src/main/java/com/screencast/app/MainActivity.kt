package com.screencast.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import kotlin.random.Random

class MainActivity : ComponentActivity() {

    private lateinit var projectionManager: MediaProjectionManager
    private lateinit var roomInput: EditText
    private lateinit var connectionStatus: TextView

    private lateinit var mainPanel: ScrollView
    private lateinit var transmitSection: LinearLayout
    private lateinit var receiveMenuSection: LinearLayout
    private lateinit var receiveCodeText: TextView
    private lateinit var receiveQrImage: ImageView

    private lateinit var videoViewerOverlay: LinearLayout
    private lateinit var remoteVideoView: SurfaceViewRenderer
    private var remoteEglBase: EglBase? = null
    private var currentRemoteTrack: VideoTrack? = null

    private var webRTC: WebRTCManager? = null
    private var isReceiveMode = false
    private var receiveRoomCode: String = ""

    private val folderPicker =
        registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree()
        ) { uri ->

            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )

                    StorageManager.saveFolder(this, uri)

                    val folder =
                        StorageManager.createScreenCastFolder(this)

                    if (folder != null) {
                        Toast.makeText(
                            this,
                            "Carpeta ScreenCast creada",
                            Toast.LENGTH_LONG
                        ).show()
                        connectionStatus.text = "Carpeta ScreenCast preparada"
                    } else {
                        Toast.makeText(
                            this,
                            "No se pudo crear la carpeta",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                } catch (e: Exception) {
                    Toast.makeText(
                        this,
                        "Error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

    private val filePicker =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                sendSelectedFile(uri)
            }
        }

    private val qrScanner = registerForActivityResult(
        ScanContract()
    ) { result ->
        val contents = result.contents

        if (contents != null) {
            handleScannedQR(contents)
        } else {
            connectionStatus.text = "Escaneo cancelado"
        }
    }

    private val projectionLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == Activity.RESULT_OK &&
                result.data != null
            ) {
                startWebRTCScreenCapture(
                    result.resultCode,
                    result.data!!
                )
            } else {
                connectionStatus.text =
                    "Permiso de captura cancelado"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        projectionManager =
            getSystemService(MEDIA_PROJECTION_SERVICE)
                    as MediaProjectionManager

        createInterface()
        configureConnection()
        checkStorageFolder()
        handleDeepLink(intent)
    }

    private fun createInterface() {

        val rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 25, 24, 25)
        }

        val title = TextView(this).apply {
            text = "ScreenCast"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Tu teléfono conectado a tu TV"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        connectionStatus = TextView(this).apply {
            text = "Sin conexión"
            textSize = 16f
            setTextColor(Color.YELLOW)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(subtitle)

        layout.addView(
            connectionStatus,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
        )

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val btnModoTransmitir = Button(this).apply {
            text = "TRANSMITIR"
            textSize = 13f
            setOnClickListener { showTransmitMode() }
        }

        val btnModoRecibir = Button(this).apply {
            text = "RECIBIR"
            textSize = 13f
            setOnClickListener { showReceiveMode() }
        }

        modeRow.addView(
            btnModoTransmitir,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 6
            }
        )
        modeRow.addView(
            btnModoRecibir,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = 6
            }
        )

        layout.addView(
            modeRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 14
                bottomMargin = 10
            }
        )

        // SECCIÓN TRANSMITIR
        transmitSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        roomInput = EditText(this).apply {
            hint = "Código de 6 dígitos"
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 20f
            gravity = Gravity.CENTER
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(6))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }

        transmitSection.addView(
            roomInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 8
            }
        )

        addButton(transmitSection, "ESCANEAR QR") {
            scanQRCode()
        }

        addButton(transmitSection, "CONECTAR CON MI TV") {
            connectToTV()
        }

        addButton(transmitSection, "1 · DUPLICAR PANTALLA") {
            startScreenCapture()
        }

        addButton(transmitSection, "2 · IPTV Y VIDEOS") {
            openActivity(IPTVActivity::class.java)
        }

        addButton(transmitSection, "ELEGIR CARPETA SCREENCAST") {
            folderPicker.launch(null)
        }

        addButton(transmitSection, "3 · ENVIAR ARCHIVOS") {
            chooseFile()
        }

        addButton(transmitSection, "4 · ARCHIVOS RECIBIDOS") {
            openReceivedFolder()
        }

        addButton(transmitSection, "5 · CONTROL REMOTO") {
            openActivity(RemoteActivity::class.java)
        }

        addButton(transmitSection, "6 · CONFIGURACIÓN") {
            openActivity(SettingsActivity::class.java)
        }

        addButton(transmitSection, "DETENER TRANSMISIÓN") {
            stopScreenCapture()
        }

        addButton(transmitSection, "DESCONECTAR TV") {
            disconnectFromTV()
        }

        // SECCIÓN RECIBIR (según tu diseño)
        receiveMenuSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
        }

        val receiveCodeLabel = TextView(this).apply {
            text = "Código de 6 dígitos"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        receiveCodeText = TextView(this).apply {
            text = "------"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val qrCard = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.rgb(220, 224, 230))
                cornerRadius = 24f
            }
            setPadding(24, 24, 24, 24)
        }

        receiveQrImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        qrCard.addView(
            receiveQrImage,
            FrameLayout.LayoutParams(240, 240, Gravity.CENTER)
        )

        receiveMenuSection.addView(
            receiveCodeLabel,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 4
            }
        )

        receiveMenuSection.addView(
            receiveCodeText,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 2
                bottomMargin = 14
            }
        )

        receiveMenuSection.addView(
            qrCard,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        )

        addStyledReceiveButton(receiveMenuSection, "1 · RECIBIR PANTALLA") {
            openRemoteScreenViewer()
        }

        addStyledReceiveButton(receiveMenuSection, "2 · RECIBIR IPTV Y VIDEOS") {
            openActivity(IPTVActivity::class.java)
        }

        addStyledReceiveButton(receiveMenuSection, "3 · ELEGIR CARPETA SCREENCAST") {
            folderPicker.launch(null)
        }

        addStyledReceiveButton(receiveMenuSection, "4 · ENVIAR ARCHIVOS") {
            chooseFile()
        }

        addStyledReceiveButton(receiveMenuSection, "5 · RECIBIR ARCHIVOS") {
            openReceivedFolder()
        }

        addStyledReceiveButton(receiveMenuSection, "6 · RECIBIR CONTROL REMOTO") {
            openActivity(RemoteActivity::class.java)
        }

        addStyledReceiveButton(receiveMenuSection, "7 · CONFIGURACIÓN") {
            openActivity(SettingsActivity::class.java)
        }

        addStyledReceiveButton(receiveMenuSection, "GENERAR NUEVO CÓDIGO / QR") {
            startReceiveRoom()
        }

        layout.addView(transmitSection)
        layout.addView(receiveMenuSection)

        mainPanel = ScrollView(this).apply {
            addView(layout)
        }

        // VISOR DE PANTALLA ENTRANTE (al tocar 1 · RECIBIR PANTALLA o recibir video)
        videoViewerOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16)
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }

        val viewerHeader = TextView(this).apply {
            text = "PANTALLA RECIBIDA"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        remoteEglBase = EglBase.create()
        remoteVideoView = SurfaceViewRenderer(this).apply {
            init(remoteEglBase!!.eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
            setZOrderMediaOverlay(true)
        }

        val btnCerrarVisor = Button(this).apply {
            text = "VOLVER AL MENÚ RECIBIR"
            textSize = 14f
            setOnClickListener {
                videoViewerOverlay.visibility = View.GONE
                mainPanel.visibility = View.VISIBLE
            }
        }

        videoViewerOverlay.addView(viewerHeader)
        videoViewerOverlay.addView(
            remoteVideoView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 10
                bottomMargin = 10
            }
        )
        videoViewerOverlay.addView(
            btnCerrarVisor,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        rootContainer.addView(
            mainPanel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        rootContainer.addView(
            videoViewerOverlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(rootContainer)
    }

    private fun showTransmitMode() {
        isReceiveMode = false
        videoViewerOverlay.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        receiveMenuSection.visibility = View.GONE
        transmitSection.visibility = View.VISIBLE
    }

    private fun showReceiveMode() {
        isReceiveMode = true
        videoViewerOverlay.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        transmitSection.visibility = View.GONE
        receiveMenuSection.visibility = View.VISIBLE

        if (receiveRoomCode.isEmpty()) {
            startReceiveRoom()
        }
    }

    private fun startReceiveRoom() {
        stopCaptureService()
        detachRemoteVideo()
        webRTC?.close()
        webRTC = null
        ConnectionManager.disconnect()

        receiveRoomCode = Random.nextInt(100000, 1000000).toString()
        receiveCodeText.text = receiveRoomCode
        renderQRCode("screencast://connect?room=$receiveRoomCode")

        connectionStatus.text = "Esperando conexión en sala $receiveRoomCode..."
        connectionStatus.setTextColor(Color.YELLOW)

        ConnectionManager.connect(receiveRoomCode)
    }

    private fun renderQRCode(content: String) {
        try {
            val encoder = BarcodeEncoder()
            val bitmap: Bitmap = encoder.encodeBitmap(
                content,
                BarcodeFormat.QR_CODE,
                400,
                400
            )
            receiveQrImage.setImageBitmap(bitmap)
        } catch (e: Exception) {
            connectionStatus.text = "Error generando QR: ${e.message}"
        }
    }

    private fun openRemoteScreenViewer() {
        if (!ConnectionManager.connected) {
            Toast.makeText(
                this,
                "Esperando que un dispositivo escanee el QR o ingrese el código",
                Toast.LENGTH_SHORT
            ).show()
        }
        mainPanel.visibility = View.GONE
        videoViewerOverlay.visibility = View.VISIBLE
    }

    private fun attachRemoteVideo(track: VideoTrack) {
        detachRemoteVideo()
        currentRemoteTrack = track
        track.addSink(remoteVideoView)
    }

    private fun detachRemoteVideo() {
        try {
            currentRemoteTrack?.removeSink(remoteVideoView)
        } catch (_: Exception) {}
        currentRemoteTrack = null
    }

    private fun checkStorageFolder() {

        if (StorageManager.isConfigured(this)) {

            val folder =
                StorageManager.createScreenCastFolder(this)

            connectionStatus.text =
                if (folder != null) {
                    "Carpeta ScreenCast preparada"
                } else {
                    "No se pudo acceder a la carpeta"
                }
        }
    }

    private fun configureConnection() {

        ConnectionManager.onConnected = {
            runOnUiThread {
                connectionStatus.text = if (isReceiveMode) {
                    "Listo para recibir · Sala $receiveRoomCode"
                } else {
                    "Conectado"
                }
                connectionStatus.setTextColor(Color.GREEN)

                initializeWebRTC()
            }
        }

        ConnectionManager.onDisconnected = {
            runOnUiThread {
                connectionStatus.text = "Conexión perdida"
                connectionStatus.setTextColor(Color.RED)

                stopCaptureService()
                detachRemoteVideo()
                webRTC?.close()
                webRTC = null
            }
        }

        ConnectionManager.onError = { error ->
            runOnUiThread {
                connectionStatus.text = error
                connectionStatus.setTextColor(Color.RED)
            }
        }

        ConnectionManager.onMessage = { message ->
            runOnUiThread {
                handleSignalMessage(message)
            }
        }
    }

    private fun initializeWebRTC() {

        if (webRTC != null) return

        try {
            val manager = WebRTCManager(
                context = this,
                isSender = !isReceiveMode,
                onRemoteVideo = { track ->
                    runOnUiThread {
                        attachRemoteVideo(track)
                        mainPanel.visibility = View.GONE
                        videoViewerOverlay.visibility = View.VISIBLE
                        connectionStatus.text =
                            "Recibiendo pantalla"
                    }
                },
                onStatus = { message ->
                    runOnUiThread {
                        connectionStatus.text = message
                    }
                }
            )

            webRTC = manager
            manager.initialize()

        } catch (e: Exception) {
            connectionStatus.text =
                "Error iniciando WebRTC: ${e.message}"
        }
    }

    private fun handleSignalMessage(message: JSONObject) {

        var data = message

        repeat(5) {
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
                webRTC?.handleSignal(data)
            }

            "peer-joined" -> {
                connectionStatus.text =
                    "Dispositivo conectado"
            }

            "peer-disconnected" -> {
                detachRemoteVideo()
                videoViewerOverlay.visibility = View.GONE
                mainPanel.visibility = View.VISIBLE
                connectionStatus.text =
                    "Dispositivo desconectado"
            }
        }
    }

    private fun scanQRCode() {

        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Escaneá el código QR")
            setBeepEnabled(false)
            setOrientationLocked(false)
        }

        qrScanner.launch(options)
    }

    private fun handleScannedQR(contents: String) {

        val uri = Uri.parse(contents)

        val code = if (
            uri.scheme == "screencast" &&
            uri.host == "connect"
        ) {
            uri.getQueryParameter("room")
        } else {
            contents.trim()
        }

        if (code != null &&
            code.length == 6 &&
            code.all { it.isDigit() }
        ) {
            roomInput.setText(code)
            connectToTV()
        } else {
            connectionStatus.text = "Código QR no válido"
        }
    }

    private fun handleDeepLink(intent: Intent?) {

        val uri = intent?.data ?: return

        if (uri.scheme == "screencast" &&
            uri.host == "connect"
        ) {
            val code = uri.getQueryParameter("room") ?: return

            if (code.length == 6 && code.all { it.isDigit() }) {
                showTransmitMode()
                roomInput.setText(code)
                connectToTV()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun connectToTV() {

        val code = roomInput.text.toString().trim()

        if (code.length != 6 || !code.all { it.isDigit() }) {
            roomInput.error = "Ingresá los 6 dígitos"
            return
        }

        connectionStatus.text = "Conectando..."
        connectionStatus.setTextColor(Color.YELLOW)

        ConnectionManager.connect(code)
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

        layout.addView(
            button,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 7
            }
        )
    }

    private fun addStyledReceiveButton(
        layout: LinearLayout,
        text: String,
        action: () -> Unit
    ) {

        val button = Button(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                setColor(Color.rgb(220, 224, 230))
                cornerRadius = 14f
            }
            setPadding(16, 20, 16, 20)
            setOnClickListener {
                action()
            }
        }

        layout.addView(
            button,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 10
            }
        )
    }

    private fun startScreenCapture() {

        if (!ConnectionManager.connected) {
            connectionStatus.text =
                "Primero conectá el dispositivo"
            return
        }

        if (webRTC == null) {
            initializeWebRTC()
        }

        val permissionIntent =
            projectionManager.createScreenCaptureIntent()

        projectionLauncher.launch(permissionIntent)
    }

    private fun startCaptureService(
        resultCode: Int,
        permissionData: Intent
    ) {
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, permissionData)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun stopCaptureService() {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_STOP
        }
        startService(stopIntent)
    }

    private fun startWebRTCScreenCapture(
        resultCode: Int,
        permissionData: Intent
    ) {

        val manager = webRTC

        if (manager == null) {
            connectionStatus.text =
                "WebRTC no está inicializado"
            return
        }

        try {
            startCaptureService(resultCode, permissionData)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)

            val width = (metrics.widthPixels and 1.inv()).coerceAtLeast(2)
            val height = (metrics.heightPixels and 1.inv()).coerceAtLeast(2)

            connectionStatus.postDelayed({
                try {
                    manager.startScreenCapture(
                        resultCode,
                        permissionData,
                        width,
                        height
                    )

                    manager.createOffer()
                } catch (e: Exception) {
                    connectionStatus.text =
                        "Error iniciando transmisión: ${e.message}"
                }
            }, 300)

        } catch (e: Exception) {
            connectionStatus.text =
                "Error iniciando transmisión: ${e.message}"
        }
    }

    private fun chooseFile() {

        if (webRTC == null || !ConnectionManager.connected) {
            connectionStatus.text =
                "Primero conectá el dispositivo"
            return
        }

        filePicker.launch(arrayOf("*/*"))
    }

    private fun sendSelectedFile(uri: Uri) {
        webRTC?.sendFile(uri)
            ?: run {
                connectionStatus.text =
                    "WebRTC no está disponible"
            }
    }

    private fun openReceivedFolder() {

        if (!StorageManager.isConfigured(this)) {
            Toast.makeText(
                this,
                "Configurá primero la carpeta ScreenCast",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val items = StorageManager.listReceivedFiles(this)
        if (items.isEmpty()) {
            Toast.makeText(
                this,
                "No hay archivos recibidos en ScreenCast",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val labels = items.map { "[${it.category}] ${it.name}" }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Archivos recibidos")
            .setItems(labels) { _, which ->
                openReceivedFile(items[which])
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun openReceivedFile(item: StorageManager.ReceivedFileItem) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "No hay aplicación disponible para abrir ${item.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Error abriendo archivo: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun stopScreenCapture() {

        stopCaptureService()

        webRTC?.close()
        webRTC = null

        connectionStatus.text =
            "Transmisión detenida"

        if (ConnectionManager.connected) {
            initializeWebRTC()
        }
    }

    private fun disconnectFromTV() {

        stopCaptureService()
        detachRemoteVideo()

        webRTC?.close()
        webRTC = null

        ConnectionManager.disconnect()

        connectionStatus.text = "Desconectado"
        connectionStatus.setTextColor(Color.RED)
    }

    private fun openActivity(activity: Class<*>) {
        startActivity(Intent(this, activity))
    }

    override fun onDestroy() {
        stopCaptureService()
        detachRemoteVideo()

        try {
            remoteVideoView.release()
        } catch (_: Exception) {}

        try {
            remoteEglBase?.release()
        } catch (_: Exception) {}

        webRTC?.close()
        webRTC = null

        ConnectionManager.disconnect()

        super.onDestroy()
    }
}
