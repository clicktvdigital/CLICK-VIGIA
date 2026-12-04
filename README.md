<div align="center">

<img src="docs/branding/CLICK_VIGIA.png" width="220" alt="CLICK VIGÍA — by CLICK TV DIGITAL" />

# CLICK VIGÍA

### Alerta Click Vigía — Control Local de Cámaras IP

**Tus cámaras. Tu control. Tu seguridad.**

*by CLICK TV DIGITAL*

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white)
![Android TV](https://img.shields.io/badge/Android%20TV-compatible-22d3ee?logo=androidtv&logoColor=white)
![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

CLICK VIGÍA es una aplicación Android para **ver y controlar cámaras IP directamente en tu red local**,
sin cuentas en la nube, sin SDK de terceros y sin analítica. Habla los protocolos nativos de las
cámaras (NETIP/Sofia en el puerto `34567`, RTSP y ONVIF), así que sirve para **rescatar cámaras
chinas antiguas y modernas** —de interior y exterior— que hoy dependen de una app y un servidor
externo que pueden desaparecer.

Funciona en **celulares, tablets, Android TV y TV Box**.

> **Resumen ejecutivo.** App Android sin nube para recuperar el control de cámaras IP chinas
> (iCSee/XMEye/Xiongmai, ONVIF, RTSP; V380 detectadas) desde el celular, Android TV y TV Box:
> escaneo automático IPv4 multi-protocolo, vídeo de baja latencia en TV, mando D-pad con
> PTZ/Zoom/Encuadre, 4 APK con la misma firma y actualizaciones con Obtainium.

## Índice

- [Descarga, instalación y Obtainium](#descarga-instalación-y-obtainium)
- [Qué hace](#qué-hace)
- [Escaneo automático de cámaras locales](#escaneo-automático-de-cámaras-locales)
- [Barrido IPv4 limpio tras routers y repetidores](#barrido-ipv4-limpio-tras-routers-y-repetidores)
- [Los 4 perfiles de APK](#los-4-perfiles-de-apk)
- [Uso en el celular](#uso-en-el-celular)
- [Uso en Android TV y TV Box](#uso-en-android-tv-y-tv-box)
- [Enviar a pantalla (celular → TV)](#enviar-a-pantalla-celular--tv)
- [Novedades 1.1.16-es.1](#novedades-1116-es1)
- [Herramientas y skills usados](#herramientas-y-skills-usados)
- [Privacidad y seguridad](#privacidad-y-seguridad)
- [Compilación](#compilación)
- [Arquitectura](#arquitectura)
- [Documentación técnica](#documentación-técnica)
- [Créditos y licencia](#créditos-y-licencia)

## Descarga, instalación y Obtainium

- **Página de descargas:** `docs/index.html` (GitHub Pages, carpeta `/docs` de `main`,
  `https://clicktvdigital.github.io/CLICK-VIGIA/`): banner panorámico, botones a los 4 APK del último
  Release con sus SHA-256 (API de GitHub), botones para compartir (WhatsApp, Facebook, Telegram, X,
  LinkedIn, copiar enlace) y metadatos Open Graph/Twitter con `docs/branding/click-vigia-og.jpg`, para
  que el enlace muestre imagen y descripción al enviarlo por redes.
- **Release:** cada versión `v<versionName>` (por ejemplo `v1.1.16-es.1`) adjunta los 4 APK como assets
  directos más `SHA256SUMS.txt`. Enlaces estables:
  `https://github.com/clicktvdigital/CLICK-VIGIA/releases/latest/download/<nombre>.apk`.
- **Obtainium:** añade `https://github.com/clicktvdigital/CLICK-VIGIA` y en *Filtrar APK por expresión
  regular* pon `clickvigia-tv-fhd`, `clickvigia-tvbox-hd`, `clickvigia-phone-arm64` o
  `clickvigia-phone-armeabi-v7a` según el equipo. Al compartir la firma, Obtainium actualiza encima.
- **Verificar:** `sha256sum -c SHA256SUMS.txt`.
- **ADB:** `adb install -r -d <apk>` (misma firma: conserva datos).

## Qué hace

| Función | Detalle |
|---|---|
| Vídeo en vivo | RTSP (H.264/H.265 + audio) con `androidx.media3`, reconexión con espera creciente y cambio HD/SD. |
| Vista multicámara | Cuadrícula de cámaras guardadas; la cámara seleccionada se reproduce en vivo. |
| Control PTZ | Movimiento en 8 direcciones, presets y recorridos (cámaras motorizadas NETIP). |
| Audio bidireccional | Escucha y habla por el altavoz de la cámara (G.711 A-law). |
| Grabaciones | Navegación por la tarjeta SD de la cámara, reproducción, descarga y exportación a MP4. |
| Ajustes de la cámara | Imagen, iluminación/IR, detección de movimiento, hora, usuarios, reinicio y editor de configuración. |
| Alta por Bluetooth | Configura el Wi-Fi de cámaras nuevas por BLE, sin la app del fabricante. |
| Diagnóstico | Estado de sesión, tráfico, códec y registros sin contraseñas. |

Las funciones avanzadas (PTZ, ajustes, grabaciones) usan NETIP/Sofia y se habilitan solo si la
cámara las admite. Las cámaras que solo ofrecen RTSP/ONVIF se pueden ver en vivo.

## Escaneo automático de cámaras locales

En la pantalla principal, **«Escanear red local»** revisa la red Wi-Fi/Ethernet a la que está
conectado el dispositivo (su `/24`, detectada automáticamente) y lista cada equipo que responde
como cámara:

| Protocolo | Puerto | Cómo se confirma |
|---|---|---|
| Aviso NETIP (difusión UDP) | `34569` | La cámara responde con su IP, MAC, número de serie y versión. |
| NETIP / Sofia / XMEye / iCSee | `34567` | Petición de negociación `1010` sin inicio de sesión; solo cuenta una trama DVRIP válida. |
| RTSP | `554` | `OPTIONS` sin credenciales; solo cuenta una respuesta `RTSP/1.x`. |
| ONVIF (HTTP) | `80`, `8080`, `8899` | Llamada SOAP `GetSystemDateAndTime`; solo cuenta un sobre SOAP. |
| ONVIF WS-Discovery | `3702` (multidifusión) | `Probe` estándar de `NetworkVideoTransmitter`. |
| V380 | `8800` | Puerto abierto **y** un puerto de control cerrado en el mismo equipo (descarta routers/VPN que aceptan todo). Se lista para identificarla; el vídeo V380 aún no es compatible. |

- Routers y repetidores no aparecen: solo cuenta un equipo que responde un protocolo de cámara
  (una página web en el puerto 80 no basta).
- **Nunca** se envía usuario ni contraseña durante el escaneo, así que no consume intentos de acceso
  ni bloquea cámaras con límite de inicios de sesión.
- Una simple conexión TCP abierta no basta: algunos routers y VPN aceptan cualquier puerto, por eso
  cada resultado exige una respuesta real del protocolo.
- Cada cámara encontrada muestra sus protocolos (por ejemplo `NETIP 34567 · RTSP 554 · ONVIF 8899`).
  Con **un toque en «Añadir»** se abre el formulario ya completado; al guardar queda en la lista y
  se abre en vivo tocándola.
- Para cámaras sin NETIP, la app prueba además las rutas RTSP genéricas más comunes
  (`/onvif1`, `/11`, `/Streaming/Channels/101`, `/cam/realmonitor`, `/stream1`, `/live/ch00_0`).
- ¿Cámaras detrás de una VPN o en otra subred? Escribe los tres primeros octetos
  (por ejemplo `192.168.1`) en **«Otra subred»** y pulsa **Buscar**.

El escaneo dura unos 15–25 segundos y muestra el progreso. Todo el tráfico se queda en tu red.

## Barrido IPv4 limpio tras routers y repetidores

Caso típico: el router principal enlaza por Wi-Fi con un **repetidor**, la cámara está **cableada
al repetidor** (a veces con IP fija, sin DHCP) y el repetidor anuncia rutas **IPv6** al celular.
Muchas apps se confunden ahí. CLICK VIGÍA trabaja solo en **IPv4**:

- La subred se toma de la dirección `Inet4Address` privada de la red activa (Wi-Fi del celular o
  Ethernet del TV Box); las direcciones `Inet6Address` y las respuestas IPv6 se ignoran.
- **Escaneo ampliado IPv4**: además de la subred propia revisa las subredes domésticas habituales
  (`192.168.0/1/2/8/10/18/31/88/100`, `10.0.0`) en `34567` y `554`, para encontrar cámaras con IP fija.
- El aviso NETIP por difusión llega a cámaras de **otra subred** en el mismo cable; la app las
  muestra con un aviso para que pongas la cámara en la subred del celular/TV.
- **Entrada directa**: escribe una IPv4 (`192.168.1.10`), tres octetos (`192.168.1`) o pega una URL
  (`rtsp://…@192.168.1.10:554/…`); la app extrae la IPv4.
- **Se respeta la IP fija de la cámara**: el escáner solo lee (sondas sin login) y nunca cambia la
  red ni la configuración de la cámara.
- Al guardar o probar, la dirección se **normaliza a IPv4 limpia** (sin esquema, puerto, espacios ni
  ceros a la izquierda), y con ella se construyen las URL RTSP/NETIP en celular y TV.

## Los 4 perfiles de APK

Los cuatro comparten paquete (`com.clicktvdigital.vigia`) y firma: se pueden instalar uno sobre otro
sin perder cámaras guardadas.

| APK | Para | ABI | Diferencias |
|---|---|---|---|
| `clickvigia-tv-fhd-armeabi-v7a.apk` | Android TV Full HD | armeabi-v7a | Modo TV: vista en vivo a pantalla completa, foco D-pad. |
| `clickvigia-tvbox-hd-armeabi-v7a.apk` | TV Box HD | armeabi-v7a | Modo TV + perfil ligero: cámaras nuevas en sub-stream (SD). |
| `clickvigia-phone-arm64-v8a.apk` | Celular moderno (64 bits) | arm64-v8a | Experiencia táctil completa, stream principal HD. |
| `clickvigia-phone-armeabi-v7a.apk` | Celular antiguo (32 bits) | armeabi-v7a | Perfil ligero: cámaras nuevas en sub-stream. |

Requisito: **Android 8.0 (API 26) o superior** en los cuatro (base mínima del proyecto). Android 5.1
no es compatible por ahora: el cifrado de credenciales con Android Keystore AES-GCM exige API 23+ y el
código usa APIs de Android 8 sin rutas alternativas; bajarlo requiere un porte aparte y pruebas en ese hardware.

Los APK firmados salen del workflow **CI** como artefacto `click-vigia-release-apk`, junto con
`SHA256SUMS.txt`. Compilación local de un perfil: `./gradlew assembleTvFhdRelease`
(`TvboxHd`, `PhoneArm64`, `PhoneArmv7`).

## Uso en el celular

1. Conecta el celular a la misma red Wi-Fi que las cámaras.
2. Abre CLICK VIGÍA y pulsa **Escanear red local**.
3. Toca **Añadir** en la cámara encontrada, escribe su usuario/contraseña (muchas vienen como
   `admin` sin contraseña) y guarda.
4. Toca la cámara para verla en vivo. El icono de cuadrícula abre la vista multicámara.

## Uso en Android TV y TV Box

La app aparece en el lanzador de Android TV (banner propio) y no exige pantalla táctil,
micrófono, cámara ni Bluetooth.

| Tecla del control | Acción |
|---|---|
| ▲ ▼ ◀ ▶ | Mueve el foco; el elemento enfocado se resalta con un borde de color y se agranda ligeramente. |
| OK | Abre la cámara, pulsa el botón o, en la cuadrícula, abre en pantalla completa la cámara que se está reproduciendo. |
| OK en vivo a pantalla completa | Cambia de modo: **PTZ → Zoom → Encuadre → Controles**. Una etiqueta fija «Mando: … · OK: …» indica el modo activo y qué hace OK. |
| Rojo · Verde · Amarillo · Azul | Atajos directos en cualquier modo: **Foto · Vídeo · Audio · Resolución** (Full HD ⇄ Ligero). |
| ▲ ▼ ◀ ▶ en modo PTZ | Mueven la cámara: mantener pulsado = movimiento continuo, soltar = parar. |
| ▲ ▶ / ▼ ◀ en modo Zoom | Acercar / alejar (zoom digital hasta 5×). CH+ / CH− también hacen zoom en cualquier modo. |
| ▲ ▼ ◀ ▶ en modo Encuadre | Desplazan la imagen ampliada. |
| Controles | Barra inferior con ◀ ▶ + OK: Resolución, Audio, Foto, Vídeo, Reconectar y «Salir». En modo Ligero el botón dice «Volver a Full HD». |
| ▶❚❚ (si el mando lo tiene) | Reconectar el vídeo. |
| ATRÁS | Con la barra abierta la cierra; si no, sale de pantalla completa al **panel panorámico** (vídeo a la izquierda, controles a la derecha); otra vez, vuelve a la lista. |

- En la **cuadrícula**, al mover el foco sobre una cámara empieza a reproducirse; OK la abre a
  pantalla completa.
- En el televisor, la vista en vivo se abre directamente **a pantalla completa**.
- Vídeo en TV de baja latencia: buffer corto (0,5 s para empezar), decodificador HEVC por hardware
  y paso automático al sub-stream si el stream principal se atasca 3 veces en un minuto.
- El foco es un **anillo neón cian** (sin rellenos morados de Material). La interfaz está en dp, así
  que escala igual en Full HD 1920×1080 (TV, 320 dpi) y en HD 1280×720 (TV Box): ~960×540 dp.
- Instalación: `adb connect <ip-del-tv>:5555` y `adb install -r clickvigia-tv-fhd-armeabi-v7a.apk`
  (o el de TV Box).

- En Grabaciones/Calendario, ▶ cambia de **Videos** a **Fotos de eventos** y ◀ regresa, sin pulsar OK.
- En TV no hay ventana flotante (PiP): en el lanzador no recibe el foco del mando.
- El banner panorámico queda fijo arriba en la pantalla principal; el campo IPv4 solo se edita con OK
  (el teclado no atrapa las flechas).
- Vigía de imagen congelada: si no llega un fotograma nuevo en 6 s, reconecta; tras 2 congelamientos
  en TV pasa a Ligero, y vuelve **sola a Full HD** tras 3 min estables.

## Enviar a pantalla (celular → TV)

Chromecast no reproduce RTSP, así que el celular no transmite el vídeo: **ordena a la TV** (con
CLICK VIGÍA abierta) que abra la misma cámara, que la TV ya tiene guardada.

1. En la TV, la pantalla principal muestra un **código de 4 dígitos**.
2. En el celular, en vivo, pulsa **«Enviar a pantalla»** (junto a «Hablar»), elige la TV y escribe el código.
3. La cámara se abre de inmediato en la TV y el celular pasa a ser el **control remoto**: cruceta PTZ,
   zoom, Resolución, Foto, Vídeo, Audio y «Cerrar en la TV».

Seguridad: descubrimiento por NSD (`_clickvigia._tcp.`) solo en la red local, código obligatorio
(5 fallos = bloqueo de 1 min), nunca se envían contraseñas. Para Chromecast u otras pantallas queda
«Duplicar pantalla del celular» (Cast de Android).

## Novedades 1.1.16-es.1

| Área | Cambio |
|---|---|
| Marca | Icono de la app con el arte oficial «CLICK VIGÍA by CLICK TV DIGITAL» (`tools/branding/generar_icono_app.py`), banner panorámico de TV y franja compacta en celular (`tools/branding/generar_banners.py`), imágenes web (`tools/branding/generar_web.py`). |
| TV | Foco neón continuo en todas las pantallas, modo del mando visible, atajos de colores, panel panorámico, sin PiP. |
| Celular | Barra inferior equilibrada: «Hablar» + «Enviar a pantalla»; tres puntos de nuevo visibles. |
| Calidad | Cambio Full HD ⇄ Ligero en menos de 3 s, botón directo «Volver a FHD» y vuelta automática a Full HD. |
| Grabaciones / Calendario | Calendario con scroll completo y reproducción en la misma ventana; cámara lenta **0,5x**; las grabaciones abren en Ligero (imagen inmediata) y pasan solas a Full HD en el mismo segundo; reproducción DVR fluida con búfer anti-jitter de 1 s (absorbe ráfagas Wi-Fi con pausas de hasta ~1 s); «↻ Recargar» en Calendario; si Full HD no entrega vídeo vuelve solo a Ligero. |
| Fotos | Siempre en **Full HD**: en vivo, si estás en Ligero, la app pasa un instante a Full HD para la foto (a la resolución real del vídeo, también en el celular) y vuelve a Ligero; las fotos de eventos de Calendario y Grabaciones se abren directamente como fotograma Full HD del vídeo principal. |
| Reproducción DVR en vivo | La barra de controles se oculta sola mientras el vídeo reproduce y vuelve con un toque o con OK del mando; botón de **pantalla completa** (oculta pestañas y lista) y giro a horizontal en celular. |
| Estabilidad | Si la cámara corta la conexión NETIP durante una orden, la app ya no se cierra. |
| V380 (8800) | Detección tolerante a latencia (2 intentos de 1,5 s) y mensaje claro: el vídeo V380 aún no es compatible. |

## Herramientas y skills usados

| Herramienta / skill | Uso en este proyecto |
|---|---|
| **graphify** | Grafo de conocimiento del código (`graphify-out/`) para ubicar módulos y dependencias. |
| **jcodemunch-mcp** (jcode) | Índice de símbolos del repositorio para buscar funciones sin leer archivos completos. |
| **replica-skill** | Método de reconstrucción/diseño de pantallas y checklist de paridad. |
| **frontend-design** (Anthropic) | Dirección visual de la landing y de las pantallas. |
| **design-taste-frontend** (taste-skill) | Criterios anti-plantilla: una sola jerarquía, espaciado uniforme, sin adornos. |
| **emil-design-eng** (Emil Kowalski) | Detalles de interacción: escala 0,97 al pulsar, salidas de 150 ms, sin animar acciones de teclado. |
| Android SDK · Gradle · Kotlin · Jetpack Compose · Media3 | Compilación y app. |
| ADB | Instalación `-r -d` y pruebas en Android TV y celular por red. |
| GitHub Actions | Compilación de los 4 APK firmados, pruebas, Continuity Guard y Release. |
| GitHub Releases · Pages · Obtainium | Distribución de APK, landing en `docs/` y actualizaciones automáticas. |
| Pillow (Python) | Generación de banners, icono e imagen Open Graph desde el arte oficial. |

## Privacidad y seguridad

- Sin nube, sin cuentas, sin Firebase ni analítica. Solo tráfico local hacia tus cámaras.
- Credenciales cifradas con AES-GCM mediante Android Keystore; nunca en texto plano.
- Las URL RTSP se enmascaran en registros y diagnósticos.
- El repositorio no contiene claves, contraseñas, tokens ni almacenes de firma: la firma de las
  versiones de producción la aporta GitHub Actions mediante *Secrets*.
- Más detalles en [`SECURITY.md`](SECURITY.md).

## Compilación

Requisitos: JDK 17 y Android SDK 36.

```bash
./gradlew testPhoneArm64DebugUnitTest assemblePhoneArm64Debug
# → app/build/outputs/apk/phoneArm64/debug/app-phoneArm64-debug.apk
```

- **CI** ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)): APK debug, pruebas unitarias (registro por test, límite de 10 min; si la cuota de artefactos está llena, la subida no bloquea la verificación) y,
  en el repositorio propio, los 4 APK Release firmados con la clave permanente
  (`CLICK_VIGIA_KEYSTORE_B64`, `CLICK_VIGIA_STORE_PASSWORD`, `CLICK_VIGIA_KEY_ALIAS`,
  `CLICK_VIGIA_KEY_PASSWORD`). Sin esos *Secrets* (por ejemplo en un fork) el Release no se firma.
- Identificador Android: `com.clicktvdigital.vigia`. Namespace Kotlin heredado:
  `com.voidnullvalue.icseelocal`.
- **Release** ([`.github/workflows/release.yml`](.github/workflows/release.yml)): solo manual
  (*Run workflow*): compila los 4 perfiles firmados, comprueba que comparten certificado, genera
  `SHA256SUMS.txt` y crea/actualiza el Release `v<versionName>`. Un push a `main` nunca publica nada.
- Compilar en ARM64 (Termux/proot): ver [`BUILDING_IN_PROOT.md`](BUILDING_IN_PROOT.md).
- Pruebas contra hardware real: parámetros en `local-test.properties` (ignorado por git;
  plantilla en `local-test.properties.example`). Ver [`TESTING.md`](TESTING.md).

## Arquitectura

```
app/src/main/kotlin/com/voidnullvalue/icseelocal/
  ui/          Pantallas Compose + ViewModels (lista, cuadrícula, ajustes, vivo, diagnóstico, BLE,
               gestión del equipo, editor de configuración, imagen, grabaciones) + foco para TV
  discovery/   Aviso NETIP UDP, barrido NETIP, escáner LAN (RTSP/ONVIF/WS-Discovery)
  dvrip/       Tramas de 20 bytes, ensamblador, transporte TCP, catálogo de mensajes
  crypto/      Hash Sofia, clave RSA, AES de sesión
  session/     Inicio de sesión, keepalive, reconexión, canal de comandos
  video/       Reproductor RTSP y rutas de URL, capturas, grabación, descarga/remux de clips
  audio/       G.711 A-law, micrófono, habla
  avtalk/      Envío de cámara/micrófono del teléfono a cámaras con pantalla
  ble/         Emparejamiento y aprovisionamiento Wi-Fi por Bluetooth
  ptz/         Control PTZ y presets
  storage/     Credenciales en Keystore, DataStore para datos no sensibles
```

La familia NETIP/DVRIP (`ICSEE_DVRIP`) es el núcleo con control completo. La arquitectura separa
protocolos por capacidades para añadir otras familias (V380 `8800`, ONVIF completo, HTTP/MJPEG)
sin romper las existentes.

## Documentación técnica

| Documento | Contenido |
|---|---|
| [`GUIA_ESPANOL.md`](GUIA_ESPANOL.md) | Guía de ajustes y valores en español. |
| [`PROTOCOL_NOTES.md`](PROTOCOL_NOTES.md) | Notas del protocolo DVRIP/Sofia verificadas byte a byte. |
| [`PROTOCOL_STATUS.md`](PROTOCOL_STATUS.md) | Estado de cada función del protocolo. |
| [`AVTALK.md`](AVTALK.md) | Protocolo AVTalk (teléfono → cámara). |
| [`PASSWORD_CHANGE_RE.md`](PASSWORD_CHANGE_RE.md) | Cambio de contraseña por protocolo. |
| [`docs/UPSTREAM_README.md`](docs/UPSTREAM_README.md) | README técnico del proyecto original. |
| [`docs/CONTINUAR_AQUI.md`](docs/CONTINUAR_AQUI.md) | Estado del desarrollo y próximos pasos. |
| [`AGENTS.md`](AGENTS.md) | Reglas de trabajo del repositorio. |

## Flujo de desarrollo

- Rama de desarrollo: `clicktv-desarrollo`; repositorio propio: `clicktvdigital/CLICK-VIGIA`.
- `origin` apunta al proyecto original y solo se usa como upstream: nunca recibe nuestros cambios.
- Las compilaciones Android se hacen en GitHub Actions. Un workflow de continuidad exige actualizar
  este README y `docs/CONTINUAR_AQUI.md` cuando cambia código o configuración.

## Herramientas empleadas

| Herramienta | Uso en el proyecto |
|---|---|
| Android SDK 36, Gradle 9 / AGP 9, Kotlin 2.4, Jetpack Compose, Media3 | Compilación, interfaz y reproducción RTSP. |
| GitHub Actions | CI (APK debug, 4 perfiles firmados, pruebas unitarias con límite de tiempo) y Release manual con assets y SHA-256. |
| GitHub Pages | Página de descargas en `docs/`. |
| ADB | Instalación encima (`-r -d`) y verificación en celular, Android TV y TV Box; pruebas de red de solo lectura. |
| `graphify` | Grafo de conocimiento del código (módulos, dependencias, comunidades) para el sondeo y el análisis de impacto. Salida local en `graphify-out/`, fuera de git. |
| `jcodemunch-mcp` (jcode) | Índice de símbolos del código para localizar funciones y llamadas antes de cada cambio. |
| Skills `replica-*` | Evaluadas al planificar; están pensadas para reconstruir apps de terceros y no aplicaban: no generaron código de este repositorio. |
| Obtainium | Canal de actualización recomendado para usuarios finales. |

## Créditos y licencia

CLICK VIGÍA se basa en **iCSee Local Control** de
[voidnullvalue/Icsee-android](https://github.com/voidnullvalue/Icsee-android), publicado bajo
licencia MIT (© 2026 |VOID|). Gracias a [@jericjan](https://github.com/jericjan) por la ingeniería
inversa de AVTalk. Se conservan la licencia, la atribución y el historial originales.

iCSee, XMEye, Xiongmai y demás marcas citadas pertenecen a sus respectivos dueños y se mencionan
solo para indicar compatibilidad. CLICK VIGÍA no está afiliada a ellos.

Licencia: [MIT](LICENSE).
