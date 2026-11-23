
"use strict";

window.ScreenCastPlayer = class ScreenCastPlayer {

    constructor(videoElement, onStatus = () => {}) {
        this.video = videoElement;
        this.onStatus = onStatus;
        this.hls = null;
        this.currentUrl = null;
    }

    play(url, options = {}) {
        if (!url || !/^https?:\/\//i.test(url)) {
            this.onStatus("Enlace inválido");
            return;
        }

        this.stop();

        this.currentUrl = url;

        const isHls = /\.m3u8($|\?)/i.test(url);

        this.onStatus("Cargando video...");

        if (isHls && window.Hls && Hls.isSupported()) {
            this.hls = new Hls({
                enableWorker: true,
                lowLatencyMode: true
            });

            this.hls.loadSource(url);
            this.hls.attachMedia(this.video);

            this.hls.on(Hls.Events.MANIFEST_PARSED, () => {
                this.startPlayback();
            });

            this.hls.on(Hls.Events.ERROR, (event, data) => {
                if (data.fatal) {
                    this.onStatus("Error al cargar el canal");
                }
            });

        } else if (
            this.video.canPlayType(
                "application/vnd.apple.mpegurl"
            )
        ) {
            this.video.src = url;
            this.startPlayback();

        } else {
            this.video.src = url;
            this.startPlayback();
        }
    }

    startPlayback() {
        this.video.play()
            .then(() => {
                this.onStatus("Reproduciendo");
            })
            .catch(() => {
                this.onStatus("Esperando reproducción");
            });
    }

    pause() {
        this.video.pause();
        this.onStatus("Pausado");
    }

    resume() {
        this.startPlayback();
    }

    toggleMute() {
        this.video.muted = !this.video.muted;
        return this.video.muted;
    }

    setVolume(value) {
        const volume = Number(value);

        if (!Number.isFinite(volume)) return;

        this.video.volume = Math.max(
            0,
            Math.min(1, volume)
        );
    }

    volumeUp() {
        this.setVolume(this.video.volume + 0.1);
    }

    volumeDown() {
        this.setVolume(this.video.volume - 0.1);
    }

    stop() {
        if (this.hls) {
            this.hls.destroy();
            this.hls = null;
        }

        this.video.pause();
        this.video.removeAttribute("src");
        this.video.load();

        this.currentUrl = null;
    }

    getState() {
        return {
            playing: !this.video.paused,
            muted: this.video.muted,
            volume: this.video.volume,
            currentTime: this.video.currentTime,
            duration: this.video.duration,
            url: this.currentUrl
        };
    }

    destroy() {
        this.stop();
    }
};
