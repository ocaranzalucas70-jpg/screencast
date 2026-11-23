
const VERSION = "3.0.0";

export default {
    async fetch(request, env) {
        const url = new URL(request.url);

        if (url.pathname === "/status") {
            return Response.json({
                success: true,
                server: "online",
                project: "screen-cast",
                durableObjects: true,
                version: VERSION
            });
        }

        if (url.pathname.startsWith("/room/")) {
            if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
                return new Response("WebSocket requerido", { status: 426 });
            }

            const roomCode = url.pathname.split("/")[2];

            if (!/^\d{6}$/.test(roomCode || "")) {
                return new Response("Código de sala inválido", {
                    status: 400
                });
            }

            const id = env.ROOMS.idFromName(roomCode);
            const room = env.ROOMS.get(id);

            return room.fetch(request);
        }

        return Response.json({
            success: false,
            error: "Ruta no encontrada"
        }, { status: 404 });
    }
};

export class Room {
    constructor(state, env) {
        this.state = state;
        this.env = env;
    }

    async fetch(request) {
        if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
            return new Response("WebSocket requerido", { status: 426 });
        }

        const sockets = this.state.getWebSockets();

        if (sockets.length >= 2) {
            return new Response("Sala llena", { status: 409 });
        }

        const pair = new WebSocketPair();
        const client = pair[0];
        const server = pair[1];

        server.accept();

        const peerId = crypto.randomUUID();

        server.serializeAttachment({
            peerId,
            connectedAt: Date.now()
        });

        server.addEventListener("message", event => {
            this.handleMessage(server, event.data);
        });

        server.addEventListener("close", () => {
            this.handleDisconnect(server);
        });

        server.addEventListener("error", () => {
            this.handleDisconnect(server);
        });

        server.send(JSON.stringify({
            type: "connected",
            peerId,
            room: new URL(request.url).pathname.split("/")[2]
        }));

        for (const peer of sockets) {
            if (peer.readyState === WebSocket.OPEN) {
                peer.send(JSON.stringify({
                    type: "peer-joined",
                    peerId
                }));
            }
        }

        return new Response(null, {
            status: 101,
            webSocket: client
        });
    }

    handleMessage(sender, rawMessage) {
        if (typeof rawMessage !== "string") return;

        if (rawMessage.length > 65536) {
            sender.close(1009, "Mensaje demasiado grande");
            return;
        }

        let payload;

        try {
            payload = JSON.parse(rawMessage);
        } catch {
            sender.send(JSON.stringify({
                type: "error",
                message: "Mensaje JSON inválido"
            }));
            return;
        }

        const attachment = sender.deserializeAttachment();

        const message = JSON.stringify({
            type: "message",
            from: attachment?.peerId || null,
            data: payload
        });

        for (const peer of this.state.getWebSockets()) {
            if (
                peer !== sender &&
                peer.readyState === WebSocket.OPEN
            ) {
                peer.send(message);
            }
        }
    }

    handleDisconnect(sender) {
        const attachment = sender.deserializeAttachment();

        try {
            sender.close();
        } catch {}

        const message = JSON.stringify({
            type: "peer-disconnected",
            peerId: attachment?.peerId || null
        });

        for (const peer of this.state.getWebSockets()) {
            if (
                peer !== sender &&
                peer.readyState === WebSocket.OPEN
            ) {
                peer.send(message);
            }
        }
    }
}
