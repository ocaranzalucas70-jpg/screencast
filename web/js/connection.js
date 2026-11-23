
"use strict";

window.ScreenCastConnection = class ScreenCastConnection {

    constructor(options = {}) {
        this.worker = "wss://screen-cast.administrador233.workers.dev";

        this.socket = null;
        this.roomCode = null;
        this.connected = false;
        this.manualClose = false;

        this.onMessage = options.onMessage || (() => {});
        this.onStatus = options.onStatus || (() => {});
        this.onConnected = options.onConnected || (() => {});
        this.onDisconnected = options.onDisconnected || (() => {});
    }

    connect(roomCode) {
        const room = String(roomCode).trim();

        if (!/^\d{6}$/.test(room)) {
            this.onStatus("Código de sala inválido");
            return false;
        }

        this.disconnect();

        this.roomCode = room;
        this.manualClose = false;

        const url = `${this.worker}/room/${room}`;

        try {
            this.socket = new WebSocket(url);

            this.socket.onopen = () => {
                this.connected = true;
                this.onStatus("Conectado a la sala " + room);
                this.onConnected();
            };

            this.socket.onmessage = event => {
                this.handleMessage(event.data);
            };

            this.socket.onerror = () => {
                this.onStatus("Error de conexión");
            };

            this.socket.onclose = () => {
                this.connected = false;
                this.socket = null;

                this.onStatus("Conexión cerrada");

                if (!this.manualClose) {
                    this.onDisconnected();
                }
            };

            return true;

        } catch (error) {
            this.onStatus("No se pudo iniciar la conexión");
            return false;
        }
    }

    handleMessage(raw) {
        try {
            let data = typeof raw === "string"
                ? JSON.parse(raw)
                : raw;

            // Desempaquetar mensajes del Worker.
            for (let i = 0; i < 3; i++) {
                if (typeof data === "string") {
                    try {
                        data = JSON.parse(data);
                    } catch {
                        break;
                    }
                }

                if (data && data.data !== undefined) {
                    data = data.data;
                    continue;
                }

                if (data && data.payload !== undefined) {
                    data = data.payload;
                    continue;
                }

                break;
            }

            if (!data) return;

            this.onMessage(data);

        } catch (error) {
            console.error("Error al recibir mensaje:", error);
        }
    }

    send(payload) {
        if (!this.socket ||
            this.socket.readyState !== WebSocket.OPEN) {

            this.onStatus("No hay conexión activa");
            return false;
        }

        try {
            const message = typeof payload === "string"
                ? payload
                : JSON.stringify(payload);

            this.socket.send(message);
            return true;

        } catch (error) {
            this.onStatus("No se pudo enviar el mensaje");
            return false;
        }
    }

    sendCommand(command) {
        return this.send({
            type: "remote-command",
            command: command
        });
    }

    sendPlayback(channel) {
        if (!channel || !channel.url) {
            this.onStatus("Canal sin enlace");
            return false;
        }

        return this.send({
            type: "playback",
            url: channel.url,
            name: channel.name || "Canal",
            logo: channel.logo || "",
            category: channel.category || ""
        });
    }

    disconnect() {
        this.manualClose = true;
        this.connected = false;

        if (this.socket) {
            const socket = this.socket;
            this.socket = null;

            socket.onclose = null;
            socket.close();
        }
    }

    isConnected() {
        return (
            this.socket !== null &&
            this.socket.readyState === WebSocket.OPEN
        );
    }

    getRoomCode() {
        return this.roomCode;
    }

    destroy() {
        this.disconnect();

        this.roomCode = null;
    }
};
