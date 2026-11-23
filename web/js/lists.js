
"use strict";

window.ScreenCastLists = class ScreenCastLists {

    constructor() {
        this.channels = [];
        this.filteredChannels = [];
    }

    async loadFromUrl(url) {
        try {
            const response = await fetch(url);

            if (!response.ok) {
                throw new Error("No se pudo descargar la lista");
            }

            const content = await response.text();

            return this.loadFromText(content, url);

        } catch (error) {
            console.error(error);
            throw error;
        }
    }

    loadFromText(content, filename = "") {
        const extension = filename
            .split("?")[0]
            .split(".")
            .pop()
            .toLowerCase();

        let channels = [];

        if (
            extension === "json" ||
            content.trim().startsWith("{") ||
            content.trim().startsWith("[")
        ) {
            channels = this.parseJSON(content);

        } else if (
            extension === "m3u" ||
            extension === "m3u8" ||
            content.includes("#EXTINF")
        ) {
            channels = this.parseM3U(content);

        } else {
            channels = this.parseTXT(content);
        }

        this.channels = channels;
        this.filteredChannels = [...channels];

        return this.channels;
    }

    parseM3U(content) {
        const lines = content.split(/\r?\n/);
        const channels = [];

        let current = {};

        for (const line of lines) {
            const value = line.trim();

            if (!value) continue;

            if (value.startsWith("#EXTINF")) {
                const name = value.match(/,(.*)$/);
                const logo = value.match(/tvg-logo=["']([^"']*)["']/i);
                const group = value.match(/group-title=["']([^"']*)["']/i);
                const id = value.match(/tvg-id=["']([^"']*)["']/i);

                current = {
                    name: name ? name[1].trim() : "Canal",
                    logo: logo ? logo[1] : "",
                    category: group ? group[1] : "General",
                    id: id ? id[1] : ""
                };

            } else if (
                !value.startsWith("#") &&
                /^https?:\/\//i.test(value)
            ) {
                channels.push({
                    ...current,
                    url: value
                });

                current = {};
            }
        }

        return channels;
    }

    parseJSON(content) {
        const data = JSON.parse(content);

        let list = [];

        if (Array.isArray(data)) {
            list = data;
        } else {
            list =
                data.channels ||
                data.canales ||
                data.streams ||
                data.items ||
                [];
        }

        const channels = [];

        const process = (items, category = "General") => {
            if (!Array.isArray(items)) return;

            for (const item of items) {
                if (typeof item === "string") {
                    if (/^https?:\/\//i.test(item)) {
                        channels.push({
                            name: "Canal",
                            url: item,
                            category
                        });
                    }
                    continue;
                }

                if (!item || typeof item !== "object") continue;

                const url =
                    item.url ||
                    item.stream ||
                    item.link ||
                    item.file;

                if (url && /^https?:\/\//i.test(url)) {
                    channels.push({
                        name:
                            item.name ||
                            item.title ||
                            item.nombre ||
                            "Canal",
                        url,
                        logo:
                            item.logo ||
                            item.icon ||
                            item.image ||
                            "",
                        category:
                            item.category ||
                            item.categoria ||
                            category,
                        quality:
                            item.quality ||
                            item.calidad ||
                            ""
                    });
                }

                const nested =
                    item.channels ||
                    item.canales ||
                    item.streams ||
                    item.items;

                if (Array.isArray(nested)) {
                    process(
                        nested,
                        item.name || item.title || category
                    );
                }
            }
        };

        process(list);

        return channels;
    }

    parseTXT(content) {
        return content
            .split(/\r?\n/)
            .map(line => line.trim())
            .filter(line => /^https?:\/\//i.test(line))
            .map((url, index) => ({
                name: `Canal ${index + 1}`,
                url,
                category: "General",
                logo: ""
            }));
    }

    search(query) {
        const text = String(query || "").toLowerCase();

        this.filteredChannels = this.channels.filter(channel =>
            channel.name.toLowerCase().includes(text) ||
            channel.category.toLowerCase().includes(text)
        );

        return this.filteredChannels;
    }

    getCategories() {
        return [...new Set(
            this.channels.map(channel => channel.category)
        )];
    }

    getByCategory(category) {
        return this.channels.filter(
            channel => channel.category === category
        );
    }

    getChannel(index) {
        return this.channels[index] || null;
    }

    getAll() {
        return [...this.channels];
    }

    clear() {
        this.channels = [];
        this.filteredChannels = [];
    }
};
