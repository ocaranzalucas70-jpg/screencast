package com.screencast.app

import android.media.MediaPlayer
import android.widget.VideoView

class IPTVPlayer(
    private val videoView: VideoView,
    private val onStatus: (String) -> Unit,
    private val onError: (String) -> Unit
) {

    private var currentUrl: String? = null
    private var isMuted: Boolean = false
    private var mediaPlayer: MediaPlayer? = null

    fun play(url: String) {
        val cleanUrl = url.trim()
        if (!IPTVManager.isValidUrl(cleanUrl)) {
            onError("Enlace IPTV no válido")
            return
        }

        currentUrl = cleanUrl
        isMuted = false
        onStatus("Cargando transmisión...")

        videoView.setOnPreparedListener { mp ->
            mediaPlayer = mp
            applyMuteState()
            onStatus("Reproduciendo")
            videoView.start()
        }

        videoView.setOnErrorListener { _, what, extra ->
            onError("No se pudo reproducir el stream ($what/$extra)")
            true
        }

        videoView.setOnCompletionListener {
            onStatus("Transmisión finalizada")
        }

        try {
            videoView.stopPlayback()
            videoView.setVideoPath(cleanUrl)
        } catch (e: Exception) {
            onError("Error al iniciar el reproductor: ${e.message}")
        }
    }

    fun resume() {
        if (!videoView.isPlaying) {
            videoView.start()
            onStatus("Reproduciendo")
        }
    }

    fun pause() {
        if (videoView.isPlaying) {
            videoView.pause()
            onStatus("Pausado")
        }
    }

    fun stop() {
        try {
            videoView.stopPlayback()
        } catch (_: Exception) {}
        mediaPlayer = null
        onStatus("Detenido")
    }

    fun seekBy(deltaMs: Int) {
        try {
            val target = (videoView.currentPosition + deltaMs).coerceAtLeast(0)
            videoView.seekTo(target)
        } catch (_: Exception) {}
    }

    fun toggleMute() {
        isMuted = !isMuted
        applyMuteState()
        onStatus(if (isMuted) "Silenciado" else "Audio activado")
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        applyMuteState()
    }

    private fun applyMuteState() {
        val mp = mediaPlayer ?: return
        val volume = if (isMuted) 0f else 1f
        try {
            mp.setVolume(volume, volume)
        } catch (_: Exception) {}
    }

    fun getCurrentUrl(): String? = currentUrl

    fun release() {
        stop()
        videoView.setOnPreparedListener(null)
        videoView.setOnErrorListener(null)
        videoView.setOnCompletionListener(null)
    }
}
