
"use strict";

window.ScreenCastGuide = class ScreenCastGuide {

    constructor(iptv, options = {}) {
        this.iptv = iptv;

        this.container = document.querySelector(
            options.container || "#iptvGuide"
        );

        this.searchInput = document.querySelector(
            options.search || "#iptvSearch"
        );

        this.categorySelect = document.querySelector(
            options.category || "#iptvCategory"
        );

        this.channels = [];
        this.filteredChannels = [];
        this.currentIndex = -1;

        this.onChannelSelected = options.onChannelSelected || (() => {});
        this.onStatus = options.onStatus || (() => {});

        this.bindEvents();
    }

    bindEvents() {
        if (this.searchInput) {
            this.searchInput.addEventListener("input", () => {
                this.search(this.searchInput.value);
            });
        }

        if (this.categorySelect) {
            this.categorySelect.addEventListener("change", () => {
                this.filterCategory(this.categorySelect.value);
            });
        }
    }

    setChannels(channels) {
        this.channels = Array.isArray(channels) ? channels : [];
        this.filteredChannels = [...this.channels];

        this.currentIndex = -1;

        this.updateCategories();
        this.render();
    }

    updateCategories() {
        if (!this.categorySelect) return;

        const categories = [
            ...new Set(
                this.channels
                    .map(channel => channel.category || "General")
                    .filter(Boolean)
            )
        ].sort((a, b) => a.localeCompare(b));

        this.categorySelect.innerHTML = "";

        const allOption = document.createElement("option");
        allOption.value = "";
        allOption.textContent = "Todas las categorías";

        this.categorySelect.appendChild(allOption);

        categories.forEach(category => {
            const option = document.createElement("option");

            option.value = category;
            option.textContent = category;

            this.categorySelect.appendChild(option);
        });
    }

    render() {
        if (!this.container) return;

        this.container.innerHTML = "";

        if (!this.filteredChannels.length) {
            this.container.textContent = "No hay canales disponibles";
            return;
        }

        this.filteredChannels.forEach(channel => {
            const originalIndex = this.channels.indexOf(channel);

            const item = document.createElement("button");

            item.type = "button";
            item.className = "iptv-channel";

            if (originalIndex === this.currentIndex) {
                item.classList.add("active");
            }

            const name = document.createElement("span");
            name.className = "iptv-channel-name";
            name.textContent = channel.name || "Canal sin nombre";

            const category = document.createElement("small");
            category.className = "iptv-channel-category";
            category.textContent = channel.category || "General";

            if (channel.logo) {
                const logo = document.createElement("img");

                logo.src = channel.logo;
                logo.alt = "";
                logo.loading = "lazy";

                logo.onerror = () => logo.remove();

                item.appendChild(logo);
            }

            item.appendChild(name);
            item.appendChild(category);

            item.addEventListener("click", () => {
                this.selectChannel(originalIndex);
            });

            this.container.appendChild(item);
        });
    }

    search(query = "") {
        const value = String(query).trim().toLowerCase();

        const category = this.categorySelect
            ? this.categorySelect.value
            : "";

        this.filteredChannels = this.channels.filter(channel => {
            const name = (channel.name || "").toLowerCase();
            const group = (channel.category || "General").toLowerCase();

            const matchesSearch =
                !value ||
                name.includes(value) ||
                group.includes(value);

            const matchesCategory =
                !category ||
                (channel.category || "General") === category;

            return matchesSearch && matchesCategory;
        });

        this.render();
    }

    filterCategory(category = "") {
        const query = this.searchInput
            ? this.searchInput.value
            : "";

        this.search(query);

        if (!category) return;

        this.filteredChannels = this.filteredChannels.filter(channel =>
            (channel.category || "General") === category
        );

        this.render();
    }

    selectChannel(index) {
        if (
            !Number.isInteger(index) ||
            index < 0 ||
            index >= this.channels.length
        ) {
            return;
        }

        const channel = this.channels[index];

        if (!channel || !channel.url) {
            this.onStatus("Este canal no tiene un enlace válido");
            return;
        }

        this.currentIndex = index;

        const result = this.iptv.playChannel(index);

        this.render();

        this.onChannelSelected(channel, index);
        this.onStatus("Seleccionado: " + (channel.name || "Canal"));

        return result;
    }

    next() {
        if (!this.channels.length) {
            this.onStatus("No hay canales cargados");
            return;
        }

        const nextIndex = this.currentIndex < 0
            ? 0
            : (this.currentIndex + 1) % this.channels.length;

        this.selectChannel(nextIndex);
    }

    previous() {
        if (!this.channels.length) {
            this.onStatus("No hay canales cargados");
            return;
        }

        const previousIndex = this.currentIndex < 0
            ? this.channels.length - 1
            : (
                this.currentIndex - 1 + this.channels.length
            ) % this.channels.length;

        this.selectChannel(previousIndex);
    }

    selectNumber(number) {
        const value = Number(number);

        if (
            !Number.isInteger(value) ||
            value < 0 ||
            value > 9
        ) {
            return;
        }

        // Los números se interpretan como posiciones de canal:
        // 1 selecciona el primer canal, 2 el segundo, etc.
        if (value === 0) {
            this.onStatus("El número 0 no selecciona un canal");
            return;
        }

        this.selectChannel(value - 1);
    }

    getCurrentChannel() {
        if (this.currentIndex < 0) return null;

        return this.channels[this.currentIndex] || null;
    }

    refresh() {
        this.search(
            this.searchInput ? this.searchInput.value : ""
        );
    }

    clear() {
        this.channels = [];
        this.filteredChannels = [];
        this.currentIndex = -1;

        if (this.container) {
            this.container.innerHTML = "";
        }

        if (this.searchInput) {
            this.searchInput.value = "";
        }

        if (this.categorySelect) {
            this.categorySelect.innerHTML = "";
        }
    }
};

