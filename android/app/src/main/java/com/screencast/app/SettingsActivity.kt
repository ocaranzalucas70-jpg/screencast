
package com.screencast.app

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class SettingsActivity : ComponentActivity() {

    private lateinit var serverInput: EditText
    private lateinit var statusText: TextView

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val preferences by lazy {
        getSharedPreferences("screencast_settings", MODE_PRIVATE)
    }

    private val defaultServer =
        "https://screen-cast.administrador233.workers.dev"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createInterface()
    }

    private fun createInterface() {

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val title = TextView(this).apply {
            text = "Configuración"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val description = TextView(this).apply {
            text = "Servidor de conexión ScreenCast"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        serverInput = EditText(this).apply {
            hint = "Dirección del servidor"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine(true)
            setText(
                preferences.getString(
                    "server_url",
                    defaultServer
                )
            )
        }

        statusText = TextView(this).apply {
            text = "Estado: sin comprobar"
            textSize = 15f
            setTextColor(Color.YELLOW)
            gravity = Gravity.CENTER
        }

        val saveButton = Button(this).apply {
            text = "GUARDAR CONFIGURACIÓN"
            setOnClickListener {
                saveSettings()
            }
        }

        val checkButton = Button(this).apply {
            text = "COMPROBAR SERVIDOR"
            setOnClickListener {
                checkServer()
            }
        }

        val resetButton = Button(this).apply {
            text = "RESTAURAR SERVIDOR"
            setOnClickListener {
                serverInput.setText(defaultServer)
                saveSettings()
            }
        }

        layout.addView(title)
        layout.addView(description)
        layout.addView(serverInput)
        layout.addView(saveButton)
        layout.addView(checkButton)
        layout.addView(resetButton)
        layout.addView(statusText)

        setContentView(layout)
    }

    private fun saveSettings() {

        val server = serverInput.text.toString()
            .trim()
            .trimEnd('/')

        if (!server.startsWith("https://")) {
            statusText.text = "Usá una dirección HTTPS válida"
            return
        }

        preferences.edit()
            .putString("server_url", server)
            .apply()

        statusText.text = "Configuración guardada"
    }

    private fun checkServer() {

        val server = serverInput.text.toString()
            .trim()
            .trimEnd('/')

        statusText.text = "Comprobando conexión..."

        lifecycleScope.launch {

            val result = withContext(Dispatchers.IO) {

                try {
                    val request = Request.Builder()
                        .url("$server/status")
                        .get()
                        .build()

                    client.newCall(request).execute().use {
                        if (it.isSuccessful) {
                            "Servidor online"
                        } else {
                            "Error HTTP: ${it.code}"
                        }
                    }

                } catch (e: Exception) {
                    "No se pudo conectar al servidor"
                }
            }

            statusText.text = result
        }
    }

    override fun onDestroy() {
        client.dispatcher.executorService.shutdown()
        super.onDestroy()
    }
}
