
"use strict";

window.ScreenCastApp = class ScreenCastApp {

    constructor() {
        this.connection = null;
        this.iptv = null;
        this.guide = null;

        this.connected = false;
        this.currentChannel = null;

        this.elements = {};
    }

    initialize() {
        this.bindElements();
        this.initializeModules();
        this.bindEvents();

        this.setStatus("ScreenCast preparado");

        return this;
    }

    bindElements() {
        const ids = [
            "roomCode",
            "connectButton",
            "disconnectButton",
            "connectionStatus",
            "listUrl",
            "loadUrlButton",
            "listFile",
            "guideStatus",
            "currentChannel",
            "playButton",
            "pauseButton",
            "stopButton",
            "nextChannel",
            "previousChannel",
            "volumeUp",
            "volumeDown",
            "muteButton"
        ];

        ids.forEach(id => {
            this.elements[id] = document.getElementById(id);
        });
    }

    initializeModules() {
        this.connection = new ScreenCastConnection({
            onStatus: message => this.setConnectionStatus(message),

            onConnected: () => {
                this.connected = true;
                this.setStatus("Conectado a la TV");
            },

            onDisconnected: () => {
                this.connected = false;
                this.setStatus("TV desconectada");
            },

            onMessage: data => this.handleRemoteMessage(data)
        });

        this.iptv = new ScreenCastIPTV({
            connection: this.connection,

            onChannelsLoaded: channels => {
                if (this.guide) {
                    this.guide.setChannels(channels);
                }

                this.setStatus(
                    channels.length + " canales cargados"
                );
            },

            onStatus: message => this.setStatus(message),

            onChannelChanged: channel => {
                this.currentChannel = channel;
                this.updateCurrentChannel(channel);
            }
        });

        this.guide = new ScreenCastGuide(this.iptv, {
            container: "#iptvGuide",
            search: "#iptvSearch",
            category: "#iptvCategory",

            onChannelSelected: channel => {
                this.currentChannel = channel;
                this.updateCurrentChannel(channel);
            },

            onStatus: message => this.setStatus(message)
        });
    }

    bindEvents() {
        const el = this.elements;

        if (el.connectButton) {
            el.connectButton.addEventListener("click", () => {
                this.connect();
            });
        }

        if (el.disconnectButton) {
            el.disconnectButton.addEventListener("click", () => {
                this.disconnect();
            });
        }

        if (el.loadUrlButton) {
            el.loadUrlButton.addEventListener("click", () => {
                const url = el.listUrl.value.trim();

                if (url) {
                    this.loadListFromUrl(url);
                }
            });
        }

        if (el.listFile) {
            el.listFile.addEventListener("change", event => {
                this.loadListFromFile(event.target.files[0]);
            });
        }

        if (el.playButton) {
            el.playButton.addEventListener("click", () => {
                this.iptv.play();
            });
        }

        if (el.pauseButton) {
            el.pauseButton.addEventListener("click", () => {
                this.iptv.pause();
            });
        }

        if (el.stopButton) {
            el.stopButton.addEventListener("click", () => {
                this.connection.sendCommand("STOP");
            });
        }

        if (el.nextChannel) {
            el.nextChannel.addEventListener("click", () => {
                this.guide.next();
            });
        }

        if (el.previousChannel) {
            el.previousChannel.addEventListener("click", () => {
                this.guide.previous();
            });
        }

        if (el.volumeUp) {
            el.volumeUp.addEventListener("click", () => {
                this.iptv.volumeUp();
            });
        }

        if (el.volumeDown) {
            el.volumeDown.addEventListener("click", () => {
                this.iptv.volumeDown();
            });
        }

        if (el.muteButton) {
            el.muteButton.addEventListener("click", () => {
                this.iptv.mute();
            });
        }

        // También permite conectar con Enter.
        if (el.roomCode) {
            el.roomCode.addEventListener("keydown", event => {
                if (event.key === "Enter") {
                    this.connect();
                }
            });
        }
    }

    connect() {
        const room = this.elements.roomCode
            ? this.elements.roomCode.value.trim()
            : "";

        if (!/^\d{6}$/.test(room)) {
            this.setStatus("Ingresá un código de 6 números");
            return;
        }

        this.connection.connect(room);
    }

    disconnect() {
        if (this.connection) {
            this.connection.disconnect();
        }

        this.connected = false;
        this.setStatus("Desconectado");
    }

    loadListFromUrl(url) {
        if (!this.iptv) return;

        this.setStatus("Cargando lista IPTV...");

        this.iptv.loadUrl(url);
    }

    loadListFromFile(file) {
        if (!file || !this.iptv) return;

        const reader = new FileReader();

        reader.onload = () => {
            this.iptv.loadText(
                reader.result,
                file.name
            );
        };

        reader.onerror = () => {
            this.setStatus("No se pudo leer el archivo");
        };

        reader.readAsText(file);
    }

    handleRemoteMessage(data) {
        if (!data || !data.type) return;

        if (data.type === "remote-command") {
            const command = data.command;

            switch (command) {
                case "CH_UP":
                    this.guide.next();
                    break;

                case "CH_DOWN":
                    this.guide.previous();
                    break;

                default:
                    if (/^NUMBER_[0-9]$/.test(command)) {
                        this.guide.selectNumber(
                            command.replace("NUMBER_", "")
                        );
                    }
            }
        }
    }

    updateCurrentChannel(channel) {
        const element = this.elements.currentChannel;

        if (!element || !channel) return;

        element.textContent =
            channel.name || "Canal seleccionado";
    }

    setConnectionStatus(message) {
        const element = this.elements.connectionStatus;

        if (element) {
            element.textContent = message;
        }
    }

    setStatus(message) {
        const element = this.elements.guideStatus;

        if (element) {
            element.textContent = message;
        }

        console.log("[ScreenCast]", message);
    }

    destroy() {
        this.disconnect();

        if (this.iptv && this.iptv.player) {
            this.iptv.player.destroy();
        }
    }
};

document.addEventListener("DOMContentLoaded", () => {
    window.screenCastApp = new window.ScreenCastApp();
    window.screenCastApp.initialize();
});

window.addEventListener("beforeunload", () => {
    if (window.screenCastApp) {
        window.screenCastApp.destroy();
    }
});

