
"use strict";

window.ScreenCastIPTV = class ScreenCastIPTV {

    constructor(options = {}) {
        this.lists = new window.ScreenCastLists();

        this.player = options.player || null;
        this.connection = options.connection || null;

        this.onChannelsLoaded =
            options.onChannelsLoaded || (() => {});

        this.onChannelChanged =
            options.onChannelChanged || (() => {});

        this.onStatus =
            options.onStatus || (() => {});

        this.currentIndex = -1;
    }

    setPlayer(player) {
        this.player = player;
    }

    setConnection(connection) {
        this.connection = connection;
    }

    async loadUrl(url) {
        try {
            this.onStatus("Cargando lista IPTV...");

            const channels = await this.lists.loadFromUrl(url);

            this.currentIndex = -1;
            this.onChannelsLoaded(channels);

            this.onStatus(
                channels.length
                    ? `${channels.length} canales cargados`
                    : "La lista no contiene canales"
            );

            return channels;

        } catch (error) {
            console.error("Error IPTV:", error);
            this.onStatus("Error al cargar la lista");
            return [];
        }
    }

    loadText(content, filename = "") {
        try {
            const channels = this.lists.loadFromText(
                content,
                filename
            );

            this.currentIndex = -1;
            this.onChannelsLoaded(channels);

            this.onStatus(
                `${channels.length} canales cargados`
            );

            return channels;

        } catch (error) {
            console.error("Error procesando lista:", error);
            this.onStatus("No se pudo procesar la lista");
            return [];
        }
    }

    search(query) {
        return this.lists.search(query);
    }

    getCategories() {
        return this.lists.getCategories();
    }

    getByCategory(category) {
        return this.lists.getByCategory(category);
    }

    getAllChannels() {
        return this.lists.getAll();
    }

    playChannel(index) {
        const channels = this.lists.getAll();

        if (
            !Number.isInteger(index) ||
            index < 0 ||
            index >= channels.length
        ) {
            this.onStatus("Canal no encontrado");
            return false;
        }

        const channel = channels[index];

        if (!channel.url) {
            this.onStatus("El canal no tiene un enlace válido");
            return false;
        }

        if (
            this.connection &&
            typeof this.connection.send === "function" &&
            this.connection.isConnected()
        ) {
            const sent = this.connection.sendPlayback
                ? this.connection.sendPlayback(channel)
                : this.connection.send({
                    type: "playback",
                    url: channel.url,
                    name: channel.name || "Canal",
                    logo: channel.logo || "",
                    category: channel.category || "General"
                });

            if (!sent) {
                this.onStatus("No se pudo enviar el canal a la TV");
                return false;
            }

        } else if (this.player) {
            this.player.play(channel.url);

        } else {
            this.onStatus("Conectá primero la televisión");
            return false;
        }

        this.currentIndex = index;

        this.onChannelChanged(channel);

        this.onStatus(
            "Reproduciendo: " + (channel.name || "Canal")
        );

        return true;
    }

    nextChannel() {
        const channels = this.lists.getAll();

        if (!channels.length) {
            this.onStatus("No hay canales cargados");
            return false;
        }

        const next = this.currentIndex < 0
            ? 0
            : (this.currentIndex + 1) % channels.length;

        return this.playChannel(next);
    }

    previousChannel() {
        const channels = this.lists.getAll();

        if (!channels.length) {
            this.onStatus("No hay canales cargados");
            return false;
        }

        const previous = this.currentIndex < 0
            ? channels.length - 1
            : (this.currentIndex - 1 + channels.length)
                % channels.length;

        return this.playChannel(previous);
    }

    selectNumber(number) {
        const value = Number(number);

        if (
            !Number.isInteger(value) ||
            value < 0 ||
            value > 9
        ) {
            return false;
        }

        if (value === 0) {
            this.onStatus("El número 0 no selecciona un canal");
            return false;
        }

        return this.playChannel(value - 1);
    }

    play() {
        return this.sendCommand("PLAY");
    }

    pause() {
        return this.sendCommand("PAUSE");
    }

    stop() {
        return this.sendCommand("STOP");
    }

    volumeUp() {
        return this.sendCommand("VOL_UP");
    }

    volumeDown() {
        return this.sendCommand("VOL_DOWN");
    }

    mute() {
        return this.sendCommand("MUTE");
    }

    rewind() {
        return this.sendCommand("REWIND");
    }

    forward() {
        return this.sendCommand("FORWARD");
    }

    sendCommand(command) {
        if (
            !this.connection ||
            typeof this.connection.send !== "function" ||
            !this.connection.isConnected()
        ) {
            this.onStatus("No hay conexión con la TV");
            return false;
        }

        return this.connection.sendCommand
            ? this.connection.sendCommand(command)
            : this.connection.send({
                type: "remote-command",
                command
            });
    }

    clear() {
        this.lists.clear();
        this.currentIndex = -1;

        this.onChannelsLoaded([]);
        this.onChannelChanged(null);
        this.onStatus("Lista IPTV eliminada");
    }

    getCurrentChannel() {
        if (this.currentIndex < 0) return null;

        return this.lists.getChannel(this.currentIndex);
    }

    getCurrentIndex() {
        return this.currentIndex;
    }
};

