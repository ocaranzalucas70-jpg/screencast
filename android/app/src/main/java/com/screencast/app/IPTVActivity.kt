package com.screencast.app

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

data class IPTVChannel(
    val name: String,
    val url: String
)

class IPTVActivity : AppCompatActivity() {

    private val channels = mutableListOf<IPTVChannel>()

    private lateinit var roomInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var channelList: ListView
    private lateinit var statusText: TextView
    private lateinit var channelAdapter: ArrayAdapter<String>

    private var selectedChannel = -1

    private val openFile =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let { readPlaylist(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        crearInterfaz()
    }

    private fun crearInterfaz() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 20)
            setBackgroundColor(Color.rgb(7, 17, 31))
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "ScreenCast · IPTV"
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }

        val subtitle = TextView(this).apply {
            text = "Configurá la reproducción desde tu teléfono"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 8, 0, 20)
        }

        roomInput = crearCampo("Código de sala (6 números)").apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }

        val connectButton = crearBoton("Conectar con TV")
        connectButton.setOnClickListener {
            conectarTV()
        }

        statusText = TextView(this).apply {
            text = "Sin conexión"
            textSize = 14f
            setTextColor(Color.YELLOW)
            setPadding(0, 12, 0, 20)
        }

        urlInput = crearCampo("Pegá el enlace IPTV")

        val loadUrl = crearBoton("Cargar enlace")
        loadUrl.setOnClickListener {
            cargarEnlace(urlInput.text.toString().trim())
        }

        val openPlaylist = crearBoton("Abrir lista del teléfono")
        openPlaylist.setOnClickListener {
            openFile.launch(
                arrayOf(
                    "audio/x-mpegurl",
                    "application/vnd.apple.mpegurl",
                    "application/json",
                    "text/plain",
                    "application/octet-stream"
                )
            )
        }

        val listTitle = crearTitulo("CANALES DISPONIBLES")

        channelList = ListView(this).apply {
            divider = null
            setBackgroundColor(Color.rgb(12, 29, 49))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                320
            )
        }

        channelAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            mutableListOf()
        )

        channelList.adapter = channelAdapter

        channelList.setOnItemClickListener { _, _, position, _ ->
            selectedChannel = position
            enviarCanal()
        }

        val playButton = crearBoton("▶ REPRODUCIR EN LA TV")
        playButton.setOnClickListener {
            enviarCanal()
        }

        val channelControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val previous = crearBoton("CH −")
        previous.setOnClickListener {
            cambiarCanal(-1)
        }

        val next = crearBoton("CH +")
        next.setOnClickListener {
            cambiarCanal(1)
        }

        channelControls.addView(previous, peso())
        channelControls.addView(next, peso())

        val playbackControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val pause = crearBoton("PAUSAR")
        pause.setOnClickListener {
            enviarComando("PAUSE")
        }

        val resume = crearBoton("PLAY")
        resume.setOnClickListener {
            enviarComando("PLAY")
        }

        playbackControls.addView(pause, peso())
        playbackControls.addView(resume, peso())

        val volumeControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val volDown = crearBoton("VOL −")
        volDown.setOnClickListener {
            enviarComando("VOL_DOWN")
        }

        val mute = crearBoton("MUTE")
        mute.setOnClickListener {
            enviarComando("MUTE")
        }

        val volUp = crearBoton("VOL +")
        volUp.setOnClickListener {
            enviarComando("VOL_UP")
        }

        volumeControls.addView(volDown, peso())
        volumeControls.addView(mute, peso())
        volumeControls.addView(volUp, peso())

        content.addView(title)
        content.addView(subtitle)
        content.addView(crearTitulo("CONEXIÓN"))
        content.addView(roomInput)
        content.addView(connectButton)
        content.addView(statusText)
        content.addView(crearTitulo("FUENTE IPTV"))
        content.addView(urlInput)
        content.addView(loadUrl)
        content.addView(openPlaylist)
        content.addView(listTitle)
        content.addView(channelList)
        content.addView(playButton)
        content.addView(crearTitulo("CAMBIAR CANAL"))
        content.addView(channelControls)
        content.addView(crearTitulo("REPRODUCCIÓN"))
        content.addView(playbackControls)
        content.addView(crearTitulo("VOLUMEN"))
        content.addView(volumeControls)

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun conectarTV() {
        val room = roomInput.text.toString().trim()

        if (!room.matches(Regex("\\d{6}"))) {
            mensaje("Ingresá un código de sala de 6 números")
            return
        }

        statusText.text = "Conectando..."

        ConnectionManager.onConnected = {
            runOnUiThread {
                statusText.text = "Conectado · Sala $room"
                statusText.setTextColor(Color.GREEN)
            }
        }

        ConnectionManager.onDisconnected = {
            runOnUiThread {
                statusText.text = "Desconectado"
                statusText.setTextColor(Color.YELLOW)
            }
        }

        ConnectionManager.onError = { error ->
            runOnUiThread {
                statusText.text = error
                statusText.setTextColor(Color.RED)
            }
        }

        ConnectionManager.connect(room)
    }

    private fun cargarEnlace(url: String) {
        if (!url.startsWith("https://") &&
            !url.startsWith("http://")) {
            mensaje("Ingresá un enlace válido")
            return
        }

        channels.clear()
        channels.add(
            IPTVChannel("Reproducción directa", url)
        )

        selectedChannel = 0
        actualizarLista()
        enviarCanal()
    }

    private fun readPlaylist(uri: Uri) {
        try {
            val contenido = contentResolver
                .openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: throw Exception("No se pudo abrir el archivo")

            val lista = parsearLista(contenido)

            if (lista.isEmpty()) {
                mensaje("No se encontraron canales compatibles")
                return
            }

            channels.clear()
            channels.addAll(lista)
            selectedChannel = -1
            actualizarLista()

            mensaje("${channels.size} canales cargados")

        } catch (e: Exception) {
            mensaje("Error: ${e.message}")
        }
    }

    private fun parsearLista(texto: String): List<IPTVChannel> {
        val resultado = mutableListOf<IPTVChannel>()

        if (texto.trim().startsWith("{") ||
            texto.trim().startsWith("[")) {

            try {
                val raiz = texto.trim()

                val array = if (raiz.startsWith("[")) {
                    JSONArray(raiz)
                } else {
                    val obj = JSONObject(raiz)

                    when {
                        obj.has("channels") ->
                            obj.getJSONArray("channels")
                        obj.has("canales") ->
                            obj.getJSONArray("canales")
                        obj.has("streams") ->
                            obj.getJSONArray("streams")
                        else -> JSONArray()
                    }
                }

                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue

                    val name = item.optString(
                        "title",
                        item.optString("name", "Canal ${i + 1}")
                    )

                    val url = item.optString(
                        "url",
                        item.optString("stream", "")
                    )

                    if (esEnlace(url)) {
                        resultado.add(IPTVChannel(name, url))
                    }
                }

                if (resultado.isNotEmpty()) return resultado

            } catch (_: Exception) {
                // Intentar leerlo como lista de texto.
            }
        }

        var nombre = "Canal"

        texto.lineSequence().forEach { original ->
            val linea = original.trim()

            if (linea.isEmpty()) return@forEach

            if (linea.startsWith("#EXTINF", true)) {
                nombre = linea.substringAfter(",", "Canal").trim()
                return@forEach
            }

            if (linea.startsWith("#")) return@forEach

            if (esEnlace(linea)) {
                resultado.add(
                    IPTVChannel(nombre, linea)
                )

                nombre = "Canal ${resultado.size + 1}"
            }
        }

        return resultado
    }

    private fun esEnlace(url: String): Boolean {
        return url.startsWith("https://") ||
            url.startsWith("http://")
    }

    private fun actualizarLista() {
        channelAdapter.clear()

        channels.forEachIndexed { index, channel ->
            channelAdapter.add(
                "${index + 1}. ${channel.name}"
            )
        }

        channelAdapter.notifyDataSetChanged()
    }

    private fun enviarCanal() {
        if (selectedChannel !in channels.indices) {
            mensaje("Seleccioná un canal")
            return
        }

        val canal = channels[selectedChannel]

        val enviado = ConnectionManager.sendChannel(
            canal.name,
            canal.url
        )

        if (!enviado) {
            mensaje("No hay conexión con la TV")
        }
    }

    private fun cambiarCanal(direccion: Int) {
        if (channels.isEmpty()) {
            mensaje("Primero cargá una lista IPTV")
            return
        }

        selectedChannel = when {
            selectedChannel < 0 -> 0
            else -> (selectedChannel + direccion)
                .mod(channels.size)
        }

        channelList.setSelection(selectedChannel)
        enviarCanal()
    }

    private fun enviarComando(comando: String) {
        if (!ConnectionManager.sendCommand(comando)) {
            mensaje("No hay conexión con la TV")
        }
    }

    private fun crearCampo(hintText: String): EditText {
        return EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            setPadding(16, 12, 16, 12)
            background = fondoRedondeado(Color.rgb(20, 39, 61))

            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 10
            }
        }
    }

    private fun crearBoton(texto: String): Button {
        return Button(this).apply {
            text = texto
            textSize = 13f
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = fondoRedondeado(Color.rgb(13, 105, 190))

            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(4, 5, 4, 8)
            }
        }
    }

    private fun crearTitulo(texto: String): TextView {
        return TextView(this).apply {
            text = texto
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(60, 174, 255))
            setPadding(0, 18, 0, 10)
        }
    }

    private fun fondoRedondeado(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = 14f
        }
    }

    private fun peso(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        )
    }

    private fun mensaje(texto: String) {
        Toast.makeText(
            this,
            texto,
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
