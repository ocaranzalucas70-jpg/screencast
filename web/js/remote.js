
"use strict";

window.ScreenCastRemote = class ScreenCastRemote {

    constructor(videoElement, onStatus = () => {}) {
        this.video = videoElement;
        this.onStatus = onStatus;

        this.player = new window.ScreenCastPlayer(
            videoElement,
            onStatus
        );

        this.socket = null;
        this.room = null;
        this.onDisconnected = null;
        this.onCommand = null;
    }

    connect(roomCode) {
        const room = String(roomCode).trim();

        if (!/^\d{6}$/.test(room)) {
            this.onStatus("Código de sala inválido");
            return;
        }

        this.disconnect();

        this.room = room;

        const url =
            `wss://screen-cast.administrador233.workers.dev/room/${room}`;

        this.socket = new WebSocket(url);

        this.socket.onopen = () => {
            this.onStatus("Conectado · Esperando video");
        };

        this.socket.onmessage = event => {
            try {
                let data = JSON.parse(event.data);

                if (data.data && typeof data.data === "object") {
                    data = data.data;
                }

                this.receive(data);

            } catch (error) {
                console.error("Mensaje inválido:", error);
            }
        };

        this.socket.onerror = () => {
            this.onStatus("Error de conexión");
        };

        this.socket.onclose = () => {
            this.socket = null;
            this.onStatus("Desconectado");

            if (this.onDisconnected) {
                this.onDisconnected();
            }
        };
    }

    receive(data) {
        if (!data || !data.type) return;

        switch (data.type) {

            case "playback":
            case "play":
                this.play(data.url);
                break;

            case "remote-command":
                this.command(data.command);
                break;

            default:
                console.log("Mensaje no reconocido:", data);
        }
    }

    play(url) {
        if (!url || !/^https?:\/\//i.test(url)) {
            this.onStatus("Enlace de video inválido");
            return;
        }

        this.player.play(url);
    }

    command(command) {
        if (!command) return;

        switch (command) {

            case "PLAY":
                this.player.resume();
                break;

            case "PAUSE":
                this.player.pause();
                break;

            case "STOP":
                this.player.stop();
                this.onStatus("Reproducción detenida");
                break;

            case "MUTE":
                this.player.toggleMute();
                this.onStatus(
                    this.video.muted ? "Silencio activado" : "Sonido activado"
                );
                break;

            case "VOL_UP":
                this.player.volumeUp();
                break;

            case "VOL_DOWN":
                this.player.volumeDown();
                break;

            case "REWIND":
                this.seek(-10);
                break;

            case "FORWARD":
                this.seek(10);
                break;

            case "OK":
            case "UP":
            case "DOWN":
            case "LEFT":
            case "RIGHT":
            case "EXIT":
                this.onStatus("Comando recibido: " + command);
                break;

            case "CH_UP":
            case "CH_DOWN":
                this.onStatus("Cambio de canal solicitado al teléfono");
                break;

            default:
                if (/^NUMBER_[0-9]$/.test(command)) {
                    this.onStatus(
                        "Canal seleccionado: " + command.replace("NUMBER_", "")
                    );
                }
                break;
        }

        if (this.onCommand) {
            this.onCommand(command);
        }
    }

    seek(seconds) {
        if (!Number.isFinite(this.video.duration)) return;

        this.video.currentTime = Math.max(
            0,
            Math.min(
                this.video.duration,
                this.video.currentTime + seconds
            )
        );
    }

    disconnect() {
        if (this.socket) {
            const socket = this.socket;
            this.socket = null;

            socket.onclose = null;
            socket.close();
        }
    }

    destroy() {
        this.disconnect();
        this.player.destroy();
    }
};

