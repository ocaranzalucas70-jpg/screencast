# ScreenCast

ScreenCast es un proyecto para conectar teléfonos Android con televisores y otros dispositivos compatibles.

## Funciones del proyecto

- Transmisión de pantalla mediante WebRTC.
- Reproducción de listas IPTV en modo Smart TV.
- Importación de listas M3U, M3U8 y JSON.
- Reproducción de películas y videos.
- Reproducción de música.
- Visualización de fotografías.
- Control remoto desde el teléfono.
- Conexión entre dispositivos mediante códigos de sala.
- Transferencia de archivos entre teléfono y TV.
- Configuración de conexión y dispositivos.

## Tecnologías

- Android nativo.
- Kotlin.
- Cloudflare Workers.
- Cloudflare Durable Objects.
- WebSocket.
- WebRTC.
- HTML, CSS y JavaScript.

## Servidor

Worker:
https://screen-cast.administrador233.workers.dev

Estado:
https://screen-cast.administrador233.workers.dev/status

Conexión WebSocket:

wss://screen-cast.administrador233.workers.dev/room/CODIGO

El código de sala debe tener seis números.

## Estructura Android

Los archivos Kotlin se encuentran en:

android/app/src/main/java/com/screencast/app/

- MainActivity.kt
- ScreenCaptureService.kt
- IPTVActivity.kt
- MediaActivity.kt
- MusicActivity.kt
- PhotosActivity.kt
- RemoteActivity.kt
- SettingsActivity.kt
- ConnectionManager.kt
- FileTransferManager.kt

## Reproductor Smart TV

El reproductor oficial de IPTV será smartv.html.

La TV reproducirá directamente los enlaces de los canales. El teléfono funcionará como selector y control remoto.

## Compilación

El proyecto Android se compila mediante GitHub Actions.

El APK de prueba se genera en:

android/app/build/outputs/apk/debug/app-debug.apk

## Objetivo

Crear una plataforma multimedia que permita transmitir pantalla, reproducir contenido y controlar dispositivos desde un teléfono Android.