
package com.screencast.app

import android.content.Context
import android.content.Intent
import org.json.JSONObject
import org.webrtc.*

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

    private var initialized = false
    private var remoteDescriptionSet = false

    private val iceServers = listOf(
        PeerConnection.IceServer
            .builder("stun:stun.l.google.com:19302")
            .createIceServer()
    )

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

        initialized = true
        onStatus("Motor WebRTC iniciado")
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

                override fun onDataChannel(channel: DataChannel) {}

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

                override fun onTrack(transceiver: RtpTransceiver) {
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
        val pc = peerConnection ?: return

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
                                onStatus(error)
                            }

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

    fun handleSignal(message: JSONObject) {

        when (message.optString("type")) {

            "offer" -> {
                val sdp = message.optString("sdp")

                if (sdp.isNotEmpty()) {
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

                peerConnection?.addIceCandidate(candidate)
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
                    onStatus(error)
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

        try {
            screenCapturer?.stopCapture()
        } catch (_: Exception) {}

        screenCapturer?.dispose()
        screenCapturer = null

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

        initialized = false
        remoteDescriptionSet = false
    }
}
