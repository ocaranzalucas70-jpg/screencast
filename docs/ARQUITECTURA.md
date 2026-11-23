ScreenCast — Arquitectura del proyecto

1. Descripción general

ScreenCast es una aplicación Android diseñada para conectar teléfonos móviles con televisores y dispositivos compatibles.

Permite transmitir la pantalla, reproducir contenido multimedia, controlar la televisión, acceder a listas IPTV y transferir archivos.

2. Arquitectura general

El proyecto está dividido en tres componentes principales:

Aplicación Android: interfaz, reproducción multimedia, control remoto y captura de pantalla.

Cloudflare Worker: servidor de conexión, señalización y administración de salas.

Smart TV: interfaz web receptora para IPTV y comandos remotos.

3. Estructura del proyecto

screencast/ │ ├── worker.js ├── wrangler.jsonc ├── README.md ├── Arquitectura.md │ ├── .github/ │ └── workflows/ │ └── android.yml │ └── android/ ├── settings.gradle.kts ├── build.gradle.kts ├── gradle.properties │ └── app/ ├── build.gradle.kts │ └── src/main/ ├── AndroidManifest.xml │ ├── java/com/screencast/app/ │ ├── MainActivity.kt │ ├── ScreenCaptureService.kt │ ├── IPTVActivity.kt │ ├── MediaActivity.kt │ ├── MusicActivity.kt │ ├── PhotosActivity.kt │ ├── RemoteActivity.kt │ ├── SettingsActivity.kt │ ├── ConnectionManager.kt │ └── FileTransferManager.kt │ └── res/ └── values/ └── strings.xml 

4. Módulos Android

MainActivity.kt

Pantalla principal y navegación entre funciones.

ScreenCaptureService.kt

Servicio encargado de mantener activa la sesión de captura de pantalla.

IPTVActivity.kt

Abre el reproductor web Smart TV para gestionar la reproducción IPTV.

MediaActivity.kt

Selección y reproducción de archivos de video.

MusicActivity.kt

Reproducción de archivos de audio.

PhotosActivity.kt

Visualización de imágenes.

RemoteActivity.kt

Control remoto mediante comandos enviados al dispositivo receptor.

SettingsActivity.kt

Configuración del servidor y comprobación de conexión.

ConnectionManager.kt

Administración de conexiones WebSocket y mensajes entre dispositivos.

FileTransferManager.kt

Módulo previsto para transferir archivos entre dispositivos.

5. Servidor Cloudflare

El Worker administra las salas y la comunicación entre los dispositivos.

Dirección:

https://screen-cast.administrador233.workers.dev

Endpoints principales:

/ — Información del servidor.

/status — Estado del servicio.

/room/{codigo} — Conexión WebSocket a una sala.

El Durable Object Room administra los participantes y retransmite mensajes.

6. Comunicación entre dispositivos

La comunicación se organiza mediante salas identificadas por códigos.

El teléfono se conecta al servidor.

Se crea o utiliza una sala.

El televisor se conecta con el mismo código.

El servidor retransmite mensajes entre ambos dispositivos.

La señalización WebRTC permite preparar la conexión para transmitir pantalla directamente entre dispositivos.

7. Reproducción IPTV

Las listas IPTV se reproducen desde smartv.html en el dispositivo receptor.

El teléfono funciona como control remoto y puede enviar comandos como:

CH+ y CH-

VOL+ y VOL-

Reproducir y pausar

Silenciar

Abrir guía de canales

La reproducción se realiza en el televisor, sin necesidad de duplicar la pantalla del teléfono.

8. Compilación

El proyecto utiliza:

Kotlin

Android Gradle Plugin

Gradle

Java 17

GitHub Actions

El flujo de trabajo .github/workflows/android.yml compila la versión de depuración y guarda el APK como artefacto.

9. Estado de implementación

Los módulos están creados como base del proyecto. Algunas funciones todavía requieren integración y desarrollo adicional:

Captura y transmisión real mediante WebRTC.

Recepción de comandos en Smart TV.

Transferencia de archivos con un endpoint de servidor.

Sincronización completa entre teléfono y televisor.

10. Objetivo

Construir una aplicación multimedia que permita conectar el teléfono con una televisión, compartir contenido y controlar la reproducción desde una sola interfaz.

