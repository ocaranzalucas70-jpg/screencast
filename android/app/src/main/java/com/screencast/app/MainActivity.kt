
package com.screencast.app

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.text.InputType
import android.text.InputFilter
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : ComponentActivity() {

    private lateinit var projectionManager: MediaProjectionManager
    private lateinit var roomInput: EditText
    private lateinit var connectionStatus: TextView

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
        configureConnection()
        checkStorageFolder()
        handleDeepLink(intent)
    }

    private fun createInterface() {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 25, 24, 25)
            setBackgroundColor(Color.rgb(7, 17, 31))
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

        layout.addView(title)
        layout.addView(subtitle)

        layout.addView(
            connectionStatus,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 20
            }
        )

        layout.addView(
            roomInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 10
            }
        )

        addButton(layout, "ESCANEAR QR") {
            scanQRCode()
        }

        addButton(layout, "CONECTAR CON MI TV") {
            connectToTV()
        }

        addButton(layout, "1 · DUPLICAR PANTALLA") {
            startScreenCapture()
        }

        addButton(layout, "2 · IPTV Y VIDEOS") {
            openActivity(IPTVActivity::class.java)
        }

        addButton(layout, "ELEGIR CARPETA SCREENCAST") {
            folderPicker.launch(null)
        }

        addButton(layout, "3 · ENVIAR ARCHIVOS") {
            Toast.makeText(
                this,
                "Transferencia próximamente",
                Toast.LENGTH_SHORT
            ).show()
        }

        addButton(layout, "4 · ARCHIVOS RECIBIDOS") {
            Toast.makeText(
                this,
                "Carpeta ScreenCast",
                Toast.LENGTH_SHORT
            ).show()
        }

        addButton(layout, "5 · CONTROL REMOTO") {
            openActivity(RemoteActivity::class.java)
        }

        addButton(layout, "6 · CONFIGURACIÓN") {
            openActivity(SettingsActivity::class.java)
        }

        addButton(layout, "DETENER TRANSMISIÓN") {
            stopScreenCapture()
        }

        addButton(layout, "DESCONECTAR TV") {
            ConnectionManager.disconnect()
            connectionStatus.text = "Desconectado"
            connectionStatus.setTextColor(Color.RED)
        }

        setContentView(
            android.widget.ScrollView(this).apply {
                addView(layout)
            }
        )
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
                connectionStatus.text = "Conectado a la TV"
                connectionStatus.setTextColor(Color.GREEN)
            }
        }

        ConnectionManager.onDisconnected = {
            runOnUiThread {
                connectionStatus.text = "Conexión perdida"
                connectionStatus.setTextColor(Color.RED)
            }
        }

        ConnectionManager.onError = { error ->
            runOnUiThread {
                connectionStatus.text = error
                connectionStatus.setTextColor(Color.RED)
            }
        }
    }

    private fun scanQRCode() {

        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Escaneá el código QR de tu TV")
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
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 7
            }
        )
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
