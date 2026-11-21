import { DurableObject } from "cloudflare:workers";

// ======================================
// SCREEN-CAST - SERVIDOR PRINCIPAL
// ======================================

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === "/") {
      return new Response("SCREEN-CAST SERVER ONLINE");
    }

    if (url.pathname === "/status") {
      return Response.json({
        success: true,
        server: "online",
        project: "screen-cast",
        durableObjects: true,
        version: "2.0.0"
      });
    }

    if (url.pathname.startsWith("/room/")) {
      const roomCode = url.pathname.split("/")[2];

      if (!/^[0-9]{6}$/.test(roomCode || "")) {
        return Response.json({
          success: false,
          error: "Código de sala inválido"
        }, { status: 400 });
      }

      if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
        return Response.json({
          success: false,
          error: "Se requiere WebSocket"
        }, { status: 426 });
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

// ======================================
// DURABLE OBJECT - GESTIÓN DE SALAS
// ======================================

export class Room extends DurableObject {

  async fetch(request) {
    const existingPeers = this.ctx.getWebSockets();

    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];

    if (existingPeers.length >= 2) {
      server.accept();

      server.send(JSON.stringify({
        type: "room-full"
      }));
      
      server.close(1008, "Sala completa");

      return new Response(null, {
        status: 101,
        webSocket: client
      });
    }

    this.ctx.acceptWebSocket(server);

    server.send(JSON.stringify({
      type: "connected",
      peers: existingPeers.length
    }));

    for (const peer of existingPeers) {
      peer.send(JSON.stringify({
        type: "peer-joined"
      }));
    }

    return new Response(null, {
      status: 101,
      webSocket: client
    });
  }

  webSocketMessage(sender, message) {
    for (const peer of this.ctx.getWebSockets()) {
      if (peer !== sender && peer.readyState === 1) {
        peer.send(message);
      }
    }
  }

  webSocketClose(sender, code, reason, wasClean) {
    for (const peer of this.ctx.getWebSockets()) {
      if (peer !== sender && peer.readyState === 1) {
        peer.send(JSON.stringify({
          type: "peer-disconnected"
        }));
      }
    }
  }

  webSocketError(sender, error) {
    for (const peer of this.ctx.getWebSockets()) {
      if (peer !== sender && peer.readyState === 1) {
        peer.send(JSON.stringify({
          type: "peer-disconnected"
        }));
      }
    }
  }
}
