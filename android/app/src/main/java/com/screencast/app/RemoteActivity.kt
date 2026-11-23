
package com.screencast.app

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class RemoteActivity : AppCompatActivity() {

    private lateinit var roomInput: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        crearInterfaz()
    }

    private fun crearInterfaz() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(22, 28, 22, 24)
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "ScreenCast"
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "CONTROL REMOTO"
            textSize = 14f
            setTextColor(Color.rgb(60, 174, 255))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 24)
        }

        roomInput = EditText(this).apply {
            hint = "Código de sala (6 números)"
            inputType = 2
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 16f
            setPadding(18, 12, 18, 12)
            background = fondo(Color.rgb(20, 39, 61))
        }

        val connect = boton("CONECTAR CON TV")
        connect.setOnClickListener {
            conectar()
        }

        status = TextView(this).apply {
            text = "Sin conexión"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.YELLOW)
            setPadding(0, 16, 0, 20)
        }

        val channelRow = fila(
            boton("CH −") { comando("CH_DOWN") },
            boton("CH +") { comando("CH_UP") }
        )

        val playbackRow = fila(
            boton("Ⅱ PAUSA") { comando("PAUSE") },
            boton("▶ PLAY") { comando("PLAY") }
        )

        val volumeRow = fila(
            boton("VOL −") { comando("VOL_DOWN") },
            boton("MUTE") { comando("MUTE") },
            boton("VOL +") { comando("VOL_UP") }
        )

        val guide = boton("ABRIR GUÍA") {
            comando("OPEN_GUIDE")
        }

        content.addView(title)
        content.addView(subtitle)
        content.addView(roomInput)
        content.addView(connect)
        content.addView(status)
        content.addView(encabezado("CANALES"))
        content.addView(channelRow)
        content.addView(encabezado("REPRODUCCIÓN"))
        content.addView(playbackRow)
        content.addView(encabezado("VOLUMEN"))
        content.addView(volumeRow)
        content.addView(guide)

        scroll.addView(content)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(root)
    }

    private fun conectar() {
        val room = roomInput.text.toString().trim()

        if (!room.matches(Regex("\\d{6}"))) {
            mensaje("Ingresá un código de sala de 6 números")
            return
        }

        status.text = "Conectando..."

        ConnectionManager.onConnected = {
            runOnUiThread {
                status.text = "Conectado · Sala $room"
                status.setTextColor(Color.GREEN)
            }
        }

        ConnectionManager.onDisconnected = {
            runOnUiThread {
                status.text = "Desconectado"
                status.setTextColor(Color.YELLOW)
            }
        }

        ConnectionManager.onError = { error ->
            runOnUiThread {
                status.text = error
                status.setTextColor(Color.RED)
            }
        }

        ConnectionManager.connect(room)
    }

    private fun comando(command: String) {
        if (!ConnectionManager.sendCommand(command)) {
            mensaje("Primero conectá con la TV")
        }
    }

    private fun fila(vararg botones: Button): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER

            botones.forEach { button ->
                addView(button, peso())
            }
        }
    }

    private fun boton(
        texto: String,
        accion: (() -> Unit)? = null
    ): Button {
        return Button(this).apply {
            text = texto
            textSize = 13f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = fondo(Color.rgb(13, 105, 190))

            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(4, 6, 4, 6)
            }

            setOnClickListener {
                accion?.invoke()
            }
        }
    }

    private fun encabezado(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(60, 174, 255))
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 8)
        }
    }

    private fun fondo(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = 16f
        }
    }

    private fun peso(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        )
    }

    private fun mensaje(text: String) {
        Toast.makeText(
            this,
            text,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        ConnectionManager.onConnected = null
        ConnectionManager.onDisconnected = null
        ConnectionManager.onError = null
        super.onDestroy()
    }
}

