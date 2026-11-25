package com.screencast.app

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.net.Uri
import org.json.JSONObject
import org.webrtc.*
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue

class WebRTCManager(
    private val context: Context,
    private val isSender: Boolean,
    private val onRemoteVideo: (VideoTrack) -> Unit,
    private val onStatus: (String) -> Unit
) {

    private val eglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var screenCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var dataChannel: DataChannel? = null
    private var initialized = false
    private var remoteDescriptionSet = false
    private var localOfferCreated = false

    private var receivingOutput: OutputStream? = null
    private var receivingFileUri: Uri? = null
    private var receivingFileName: String? = null

    private val pendingCandidates =
        ConcurrentLinkedQueue<IceCandidate>()

    private val iceServers: List<PeerConnection.IceServer> = buildIceServers()

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer
                .builder("stun:stun.l.google.com:19302")
                .createIceServer()
        )
        return servers
    }

    fun initialize() {
        if (initialized) return

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions
                .builder(context)
                .createInitializationOptions()
        )

        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(
                DefaultVideoEncoderFactory(
                    eglBase.eglBaseContext,
                    true,
                    true
                )
            )
            .setVideoDecoderFactory(
                DefaultVideoDecoderFactory(
                    eglBase.eglBaseContext
                )
            )
            .createPeerConnectionFactory()

        createPeerConnection()

        if (isSender) {
            createDataChannel()
        }

        initialized = true
        onStatus("Motor WebRTC iniciado")
    }

    /**
     * Prepara el DataChannel y dispara la negociación SDP si todavía no se inició,
     * permitiendo transferir archivos sin tener activa la duplicación de pantalla.
     */
    fun ensureDataChannelReady() {
        if (!initialized) {
            initialize()
        }

        val currentState = dataChannel?.state()
        if (currentState == DataChannel.State.OPEN) {
            onStatus("Canal de archivos listo")
            return
        }

        if (isSender && dataChannel == null) {
            createDataChannel()
        }

        if (isSender && !localOfferCreated && peerConnection != null) {
            onStatus("Negociando canal de archivos...")
            createOffer()
        }
    }

    private fun createPeerConnection() {

        val configuration = PeerConnection.RTCConfiguration(
            iceServers
        ).apply {
            sdpSemantics =
                PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = factory?.createPeerConnection(
            configuration,
            object : PeerConnection.Observer {

                override fun onSignalingChange(
                    state: PeerConnection.SignalingState
                ) {}

                override fun onIceConnectionChange(
                    state: PeerConnection.IceConnectionState
                ) {
                    onStatus("Conexión ICE: $state")
                }

                override fun onIceConnectionReceivingChange(
                    receiving: Boolean
                ) {}

                override fun onIceGatheringChange(
                    state: PeerConnection.IceGatheringState
                ) {}

                override fun onIceCandidate(
                    candidate: IceCandidate
                ) {
                    val message = JSONObject().apply {
                        put("type", "ice-candidate")
                        put("candidate", candidate.sdp)
                        put("sdpMid", candidate.sdpMid)
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                    }

                    ConnectionManager.send(message)
                }

                override fun onIceCandidatesRemoved(
                    candidates: Array<IceCandidate>
                ) {}

                override fun onAddStream(stream: MediaStream) {}

                override fun onRemoveStream(stream: MediaStream) {}

                override fun onDataChannel(channel: DataChannel) {
                    dataChannel = channel
                    configureDataChannel(channel)
                }

                override fun onRenegotiationNeeded() {}

                override fun onAddTrack(
                    receiver: RtpReceiver,
                    streams: Array<MediaStream>
                ) {
                    val track = receiver.track()

                    if (track is VideoTrack) {
                        onRemoteVideo(track)
                        onStatus("Video recibido")
                    }
                }

                override fun onTrack(
                    transceiver: RtpTransceiver
                ) {
                    val track = transceiver.receiver.track()

                    if (track is VideoTrack) {
                        onRemoteVideo(track)
                        onStatus("Video recibido")
                    }
                }

                override fun onConnectionChange(
                    state: PeerConnection.PeerConnectionState
                ) {
                    onStatus("WebRTC: $state")
                }
            }
        )

        if (peerConnection == null) {
            onStatus("No se pudo crear PeerConnection")
        }
    }

    private fun createDataChannel() {
        val pc = peerConnection ?: return

        val init = DataChannel.Init().apply {
            ordered = true
        }

        val channel = pc.createDataChannel("files", init)

        if (channel == null) {
            onStatus("No se pudo crear el canal de archivos")
            return
        }

        dataChannel = channel
        configureDataChannel(channel)
    }

    private fun configureDataChannel(channel: DataChannel) {

        channel.registerObserver(
            object : DataChannel.Observer {

                override fun onBufferedAmountChange(
                    previousAmount: Long
                ) {}

                override fun onStateChange() {
                    onStatus("Canal de archivos: ${channel.state()}")
                }

                override fun onMessage(buffer: DataChannel.Buffer) {
                    try {
                        if (buffer.binary) {
                            receiveFileChunk(buffer.data)
                        } else {
                            val bytes = ByteArray(buffer.data.remaining())
                            buffer.data.get(bytes)

                            val message = JSONObject(
                                String(bytes, Charsets.UTF_8)
                            )

                            handleFileMessage(message)
                        }
                    } catch (e: Exception) {
                        onStatus(
                            "Error recibiendo archivo: ${e.message}"
                        )
                    }
                }
            }
        )
    }

    private fun sendDataMessage(message: JSONObject): Boolean {
        val channel = dataChannel ?: return false

        if (channel.state() != DataChannel.State.OPEN) {
            return false
        }

        val bytes = message.toString().toByteArray(Charsets.UTF_8)

        return channel.send(
            DataChannel.Buffer(
                ByteBuffer.wrap(bytes),
                false
            )
        )
    }

    fun sendFile(uri: Uri) {

        val info = FileTransferManager.getFileInfo(
            context,
            uri
        )

        if (info == null) {
            onStatus("No se pudo leer el archivo")
            return
        }

        ensureDataChannelReady()

        Thread {
            var input: java.io.InputStream? = null

            try {
                var waitedMs = 0
                val waitStepMs = 100
                val maxWaitMs = 8000

                while (dataChannel?.state() != DataChannel.State.OPEN && waitedMs < maxWaitMs) {
                    if (dataChannel?.state() == DataChannel.State.CLOSED) {
                        onStatus("El canal de archivos se cerró")
                        return@Thread
                    }
                    Thread.sleep(waitStepMs.toLong())
                    waitedMs += waitStepMs
                }

                val channel = dataChannel
                if (channel == null || channel.state() != DataChannel.State.OPEN) {
                    onStatus("El canal de archivos no está conectado")
                    return@Thread
                }

                val start = JSONObject().apply {
                    put("type", "file-start")
                    put("name", info.name)
                    put("mime", info.mimeType)
                    put("size", info.size)
                }

                if (!sendDataMessage(start)) {
                    onStatus("No se pudieron enviar los datos iniciales")
                    return@Thread
                }

                input = FileTransferManager.openInput(context, uri)

                if (input == null) {
                    onStatus("No se pudo abrir el archivo")
                    return@Thread
                }

                val chunkSize = 16 * 1024
                val buffer = ByteArray(chunkSize)

                while (true) {

                    if (channel.state() != DataChannel.State.OPEN) {
                        onStatus("Transferencia interrumpida")
                        return@Thread
                    }

                    while (channel.bufferedAmount() > 256 * 1024) {
                        if (channel.state() != DataChannel.State.OPEN) {
                            onStatus("Conexión interrumpida")
                            return@Thread
                        }

                        Thread.sleep(20)
                    }

                    val count = input.read(buffer)

                    if (count == -1) break

                    val chunk = buffer.copyOf(count)

                    val sent = channel.send(
                        DataChannel.Buffer(
                            ByteBuffer.wrap(chunk),
                            true
                        )
                    )

                    if (!sent) {
                        onStatus("Error enviando un bloque del archivo")
                        return@Thread
                    }
                }

                sendDataMessage(
                    JSONObject().apply {
                        put("type", "file-end")
                    }
                )

                onStatus("Archivo enviado: ${info.name}")

            } catch (e: Exception) {
                onStatus("Error enviando archivo: ${e.message}")
            } finally {
                try {
                    input?.close()
                } catch (_: Exception) {}
            }

        }.start()
    }

    private fun handleFileMessage(message: JSONObject) {

        when (message.optString("type")) {

            "file-start" -> {
                closeReceivingFile()

                val name = message.optString("name", "archivo")
                val mime = message.optString(
                    "mime",
                    "application/octet-stream"
                )

                val uri = StorageManager.createReceivedFile(
                    context,
                    name,
                    mime
                )

                if (uri == null) {
                    onStatus("No se pudo crear el archivo en ScreenCast")
                    return
                }

                val output = StorageManager.openOutput(
                    context,
                    uri
                )

                if (output == null) {
                    onStatus("No se pudo abrir el archivo para escribir")
                    return
                }

                receivingFileUri = uri
                receivingOutput = output
                receivingFileName = name

                onStatus("Recibiendo archivo: $name")
            }

            "file-end" -> {
                val name = receivingFileName ?: "archivo"

                closeReceivingFile()

                onStatus("Archivo recibido: $name")
            }
        }
    }

    private fun receiveFileChunk(buffer: ByteBuffer) {

        val output = receivingOutput ?: return

        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        synchronized(this) {
            output.write(bytes)
        }
    }

    private fun closeReceivingFile() {
        try {
            receivingOutput?.flush()
            receivingOutput?.close()
        } catch (_: Exception) {}

        receivingOutput = null
        receivingFileUri = null
        receivingFileName = null
    }

    fun startScreenCapture(
        resultCode: Int,
        permissionData: Intent,
        width: Int,
        height: Int
    ) {

        if (!initialized) initialize()

        try {
            val capturer = ScreenCapturerAndroid(
                permissionData,
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        onStatus("Captura de pantalla detenida")
                    }
                }
            )

            screenCapturer = capturer

            surfaceTextureHelper =
                SurfaceTextureHelper.create(
                    "ScreenCaptureThread",
                    eglBase.eglBaseContext
                )

            videoSource = factory?.createVideoSource(true)

            capturer.initialize(
                surfaceTextureHelper,
                context,
                videoSource?.capturerObserver
            )

            capturer.startCapture(
                width,
                height,
                30
            )

            videoTrack = factory?.createVideoTrack(
                "screen_track",
                videoSource
            )

            videoTrack?.setEnabled(true)

            peerConnection?.addTrack(
                videoTrack,
                listOf("screencast")
            )

            onStatus("Captura de pantalla iniciada")

        } catch (e: Exception) {
            onStatus("Error de captura: ${e.message}")
        }
    }

    fun createOffer() {
        if (!initialized) initialize()
        val pc = peerConnection ?: return

        localOfferCreated = true

        pc.createOffer(
            object : SdpObserver {

                override fun onCreateSuccess(
                    description: SessionDescription
                ) {
                    pc.setLocalDescription(
                        object : SdpObserver {
                            override fun onCreateSuccess(
                                description: SessionDescription
                            ) {}

                            override fun onSetSuccess() {
                                sendDescription("offer", description)
                            }

                            override fun onCreateFailure(error: String) {
                                localOfferCreated = false
                                onStatus(error)
                            }

                            override fun onSetFailure(error: String) {
                                localOfferCreated = false
                                onStatus(error)
                            }
                        },
                        description
                    )
                }

                override fun onSetSuccess() {}

                override fun onCreateFailure(error: String) {
                    localOfferCreated = false
                    onStatus("Error creando oferta: $error")
                }

                override fun onSetFailure(error: String) {}
            },
            MediaConstraints()
        )
    }

    fun handleSignal(message: JSONObject) {

        when (message.optString("type")) {

            "offer" -> {
                val sdp = message.optString("sdp")

                if (sdp.isNotEmpty()) {
                    if (!initialized) initialize()
                    setRemoteDescription(
                        SessionDescription.Type.OFFER,
                        sdp
                    )
                }
            }

            "answer" -> {
                val sdp = message.optString("sdp")

                if (sdp.isNotEmpty()) {
                    setRemoteDescription(
                        SessionDescription.Type.ANSWER,
                        sdp
                    )
                }
            }

            "ice-candidate" -> {
                val candidate = IceCandidate(
                    message.optString("sdpMid"),
                    message.optInt("sdpMLineIndex"),
                    message.optString("candidate")
                )

                if (remoteDescriptionSet) {
                    peerConnection?.addIceCandidate(candidate)
                } else {
                    pendingCandidates.add(candidate)
                }
            }
        }
    }

    private fun setRemoteDescription(
        type: SessionDescription.Type,
        sdp: String
    ) {

        val description = SessionDescription(type, sdp)

        peerConnection?.setRemoteDescription(
            object : SdpObserver {

                override fun onCreateSuccess(
                    description: SessionDescription
                ) {}

                override fun onSetSuccess() {
                    remoteDescriptionSet = true

                    while (true) {
                        val candidate = pendingCandidates.poll() ?: break
                        peerConnection?.addIceCandidate(candidate)
                    }

                    if (type == SessionDescription.Type.OFFER) {
                        createAnswer()
                    }
                }

                override fun onCreateFailure(error: String) {
                    onStatus(error)
                }

                override fun onSetFailure(error: String) {
                    onStatus("Error SDP: $error")
                }
            },
            description
        )
    }

    private fun createAnswer() {

        val pc = peerConnection ?: return

        pc.createAnswer(
            object : SdpObserver {

                override fun onCreateSuccess(
                    description: SessionDescription
                ) {
                    pc.setLocalDescription(
                        object : SdpObserver {
                            override fun onCreateSuccess(
                                description: SessionDescription
                            ) {}

                            override fun onSetSuccess() {
                                sendDescription("answer", description)
                            }

                            override fun onCreateFailure(error: String) {}

                            override fun onSetFailure(error: String) {
                                onStatus(error)
                            }
                        },
                        description
                    )
                }

                override fun onSetSuccess() {}

                override fun onCreateFailure(error: String) {
                    onStatus("Error creando oferta: $error")
                }

                override fun onSetFailure(error: String) {}
            },
            MediaConstraints()
        )
    }

    private fun sendDescription(
        type: String,
        description: SessionDescription
    ) {
        val message = JSONObject().apply {
            put("type", type)
            put("sdp", description.description)
        }

        ConnectionManager.send(message)
    }

    fun close() {

        closeReceivingFile()

        try {
            screenCapturer?.stopCapture()
        } catch (_: Exception) {}

        screenCapturer?.dispose()
        screenCapturer = null

        dataChannel?.unregisterObserver()
        dataChannel?.close()
        dataChannel?.dispose()
        dataChannel = null

        videoTrack?.dispose()
        videoTrack = null

        videoSource?.dispose()
        videoSource = null

        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        factory?.dispose()
        factory = null

        eglBase.release()

        pendingCandidates.clear()
        initialized = false
        remoteDescriptionSet = false
        localOfferCreated = false
    }
}
