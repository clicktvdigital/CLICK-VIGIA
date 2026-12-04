# CONTINUAR AQUÍ — CLICK VIGÍA

## Estado al 8 de octubre de 2026
- Carpeta Termux: ~/Icsee-android
- Rama de trabajo: clicktv-desarrollo
- Rama original: main
- Repositorio original: voidnullvalue/Icsee-android
- Cambios preparados: 101 archivos
- Commit y push: pendientes

## Respaldo
- Archivo privado: ICSee_respaldo_privado_2026-10-08.tar.gz
- Parche: ICSee_cambios_locales_2026-10-08.patch
- No publicar respaldos ni local.properties.

## Avances
- Mejoras de audio, video y grabaciones
- Reproducción de tarjeta SD
- Configuración de iluminación
- Detección de movimiento
- Sincronización del reloj
- Diagnósticos y traducción al español

## Pendientes prioritarios
1. Revisar eliminaciones de archivos de pruebas.
2. Revisar seguridad de los cambios preparados.
3. Ejecutar compilación y pruebas.
4. Crear commit en rama propia.
5. Configurar repositorio GitHub propio.
6. Publicar únicamente código revisado.

## Regla de continuidad
Leer README.md y este archivo antes de realizar cambios.
Actualizar ambos después de avances importantes.
Conservar respaldos y cambios locales.
No hacer push al repositorio original.

## Actualización de marca - 9 de octubre de 2026

- Nombre comercial: CLICK VIGÍA.
- Marca matriz: CLICK TV DIGITAL.
- Eslogan: Tus cámaras. Tu control. Tu seguridad.
- Repositorio propio: clicktvdigital/CLICK-VIGIA (privado).
- Rama de desarrollo: clicktv-desarrollo.
- Logotipo para README: docs/branding/CLICK_VIGIA.png.
- README original conservado como documentación técnica y atribución al proyecto de origen.
- El logotipo es una vista previa de 358 x 422 píxeles; pendiente validar una versión definitiva de mayor resolución.
- No se modificaron el icono Android, applicationId, firma ni código funcional.
- Pendiente: revisar diff, comprobar seguridad, commit y push exclusivamente a github-propio.
- Mantener el repositorio original voidnullvalue/Icsee-android como upstream; nunca enviarle cambios.

## Identidad Android confirmada

- Nombre Android: CLICK VIGÍA.
- applicationId: com.clicktvdigital.vigia.
- Namespace Kotlin: com.voidnullvalue.icseelocal (sin cambios).
- Versión actual: 1.1.15-es.1; versionCode 47.
- Icono oficial: app/src/main/res/drawable-nodpi/click_vigia_icono_oficial.png.
- Logo completo: docs/branding/CLICK_VIGIA.png.
- Copia del icono: Download/CLICK_TV_DIGITAL_LOGOS/CLICK_TV_DIGITAL/LOGOS/CLICK_VIGIA/.
- Respaldo Git previo y copias de configuración conservados en Download/CLICK_VIGIA_RESPALDOS/.
- Firma Release actual: debug; pendiente definir firma propia y permanente.
- No publicar APK ni crear Release antes de validar compilación, firma y recursos.
- Commit y push pendientes, exclusivamente a github-propio.


## Estado actual — 9 de octubre de 2026

### Repositorio y flujo

- Proyecto local: `~/Icsee-android`.
- Rama activa: `clicktv-desarrollo`.
- Repositorio propio: `clicktvdigital/CLICK-VIGIA` (privado).
- Remoto autorizado para nuestros cambios: `github-propio`.
- `origin` sigue apuntando a `voidnullvalue/Icsee-android` y debe tratarse únicamente como upstream.
- No hacer push a `origin`.
- No hacer push a `main` sin autorización expresa porque el workflow de Release actúa sobre `main`.
- Compilaciones Android normales: **GitHub Actions**.
- No ejecutar Gradle Android en el teléfono salvo prueba excepcional autorizada.
- Termux: edición ligera, Git, ADB, instalación, inspección y pruebas físicas.

### Sistema de continuidad

- Leer siempre `AGENTS.md`, `README.md` y `docs/CONTINUAR_AQUI.md` antes de modificar.
- `AGENTS.md` contiene las reglas operativas obligatorias.
- `.github/workflows/continuity.yml` verifica que cambios importantes de código también actualicen README y este documento.
- Después de avances importantes: revisar diff, actualizar documentación, commit y push a `github-propio`, esperar CI y recién después probar el APK.
- Mantener respaldos antes de cambios importantes.

### Integración V380 Pro

Objetivo: convertir CLICK VIGÍA en una plataforma multiprotocolo capaz de detectar cámaras antiguas y modernas y habilitar únicamente las capacidades compatibles.

Cámara V380 Pro de prueba:

- Nombre: Casa.
- IP LAN observada: `<IP-LAN-de-la-cámara>`.
- Servicio propietario: TCP `8800`.
- RTSP `554`: cerrado en esta cámara.
- Hardware: `HsAkQQVL`.
- Firmware: `AppEV3L_V2_V1.0.5.2_20250102`.
- La aplicación oficial V380 Pro reproduce vídeo correctamente.

Primer cambio arquitectónico realizado localmente:

- Nuevo `CameraProtocol`.
- Protocolos iniciales:
  - `ICSEE_DVRIP`
  - `V380_8800`
- `CameraDescriptor` mantiene `ICSEE_DVRIP` como valor predeterminado para conservar compatibilidad con cámaras existentes.
- `CameraStore` persiste el protocolo y acepta datos antiguos sin ese campo.
- Todavía no existe transporte de vídeo V380 dentro de CLICK VIGÍA.
- ICSee/DVRIP/RTSP existente no debe modificarse destructivamente.

Respaldo previo al cambio V380:

`backups/v380_protocol_20261009_224231`

### Arquitectura objetivo

Separar protocolos mediante backends y detección de capacidades, por ejemplo:

`CameraBackend -> ICSeeBackend / V380Backend / futuros backends`

CLICK VIGÍA deberá contemplar:

- detección automática de protocolo;
- vídeo local;
- audio y micrófono cuando sean compatibles;
- PTZ y presets;
- iluminación/IR;
- grabaciones y eventos;
- configuración básica y avanzada;
- interfaz para teléfono/tablet;
- futura interfaz Android TV;
- acceso local directo;
- acceso remoto seguro sin exponer innecesariamente puertos de cámara.

### Última compilación local

Se inició accidentalmente `assembleDebug` en Termux y se canceló manualmente con `Ctrl+C` durante `compileDebugKotlin`.

Resultado mostrado: `130`.

Esto significa **interrupción manual**, no fallo confirmado del código.

No repetir compilación local. La próxima validación debe realizarse mediante GitHub Actions.

### Próximos pasos

1. Revisar el diff del sistema de continuidad.
2. Revisar el diff del nuevo `CameraProtocol`.
3. Verificar que no haya secretos ni archivos privados.
4. Commit en `clicktv-desarrollo`.
5. Push exclusivamente a `github-propio`.
6. Esperar GitHub Actions.
7. Si CI pasa, continuar con el backend V380 sin romper ICSee.

## Estado al 25 de noviembre de 2026 — versión 1.1.16-es.1 (versionCode 48)

Cambios de esta etapa (rama `clicktv-desarrollo`):

- Identidad visible: título principal «Alerta Click Vigía — Control Local de Cámaras IP».
  Se conservan internos técnicos (namespace `com.voidnullvalue.icseelocal`, carpeta de medios
  `iCSeeLocalControl` para no ocultar grabaciones ya guardadas).
- Escáner LAN automático `discovery/LanCameraScanner.kt`: aviso NETIP UDP 34569, WS-Discovery ONVIF
  3702, y barrido de 34567 (negociación 1010 sin login), 554 (`OPTIONS`), 80/8080/8899 (SOAP ONVIF).
  Solo IPv4; ninguna sonda autentica.
- Escaneo ampliado IPv4 (subredes habituales, 34567+554), entrada directa de IPv4/URL y normalización
  de la dirección a IPv4 limpia al guardar/probar (`LanCameraScanner.cleanHost`).
- Cámaras sin NETIP: `CameraDescriptor.genericRtspPaths` activa rutas RTSP genéricas
  (`RtspUrlBuilder.genericCandidates`) solo para ellas; las NETIP siguen con su cascada original.
- Android TV / TV Box: `LEANBACK_LAUNCHER`, banner `drawable/tv_banner.xml` (reutiliza el icono
  oficial; mipmap sin tocar), `uses-feature` no obligatorios, anillo de foco D-pad
  (`ui/components/TvFocus.kt`), cuadrícula con foco = reproducir y OK = abrir, vivo a pantalla completa en TV.
- 4 perfiles (`productFlavors`, dimensión `perfil`): `tvFhd`, `tvboxHd` (armeabi-v7a), `phoneArm64`
  (arm64-v8a, predeterminado), `phoneArmv7` (armeabi-v7a). Mismo applicationId y firma.
  CI publica `clickvigia-*.apk` + `SHA256SUMS.txt` en el artefacto `click-vigia-release-apk`.
- CI ejecuta ahora pruebas unitarias (`testPhoneArm64DebugUnitTest`).
- Limpieza para publicación: fuera `.kotlin/errors/*.log`, IPs de la red doméstica en documentación
  sustituidas por ejemplos, `.gitignore` con `graphify-out/`, `.kotlin/`, `*.bak`.
- README nuevo en español; el README técnico original pasa a `docs/UPSTREAM_README.md`.

Pendiente:
- Probar en el celular y en el TV el APK firmado de CI (perfil phoneArm64 y tvFhd).
- Android 5.1 (API 22) para TV Box no está soportado: minSdk 26.
- El historial de git contiene IPs privadas de la red doméstica en commits anteriores (bajo riesgo).
- Vivo en TV a pantalla completa: flechas del control = PTZ (mantener/soltar), OK = mostrar controles.
- Regla: nunca modificar la IP estática de la cámara; el escaneo es de solo lectura.
- Mando en vivo a pantalla completa (TV): OK cicla PTZ → Zoom → Encuadre → Controles; CH+/CH− zoom;
  PLAY/PAUSE reconecta. Botones del pad PTZ enfocables (mantener OK = mover). Foco neón `NeonFocus`
  (#00F5FF). Tema con roles terciarios/inversos explícitos para evitar el morado base de Material 3.
- TV de pruebas: 1920×1080, 320 dpi (≈960×540 dp), solo armeabi-v7a.
- `release.yml` queda solo con `workflow_dispatch`: crear o actualizar `main` ya no publica Releases.
- CI: APK firmados antes de las pruebas; pruebas con registro por test y límite de 10 min (un test se colgaba >20 min el 2026-11-25).
- Fix: `import java.time.Duration` en build.gradle.kts (en Kotlin DSL `java.` apunta a la extensión de Gradle).
- Escáner: V380 8800 (puerto abierto + puerto 1 rechazado = no es un "acepta-todo"); solo se lista,
  sin backend de vídeo V380. Repetidores/routers se excluyen porque solo cuentan respuestas de protocolo.
- TV (PROFILE_TV): LoadControl 1,5/5/0,5/1 s, HEVC por hardware (no PREFER_SOFTWARE), 3 rebuffers en
  60 s → sub-stream. Nunca se escriben IPs reales de la red doméstica en el repo.
- CI: subidas de artefactos con continue-on-error (cuota de Actions llena por Alerta-EC el 2026-11-25).
- Release manual (`release.yml`): 4 perfiles firmados, verificación de certificado único, SHA256SUMS,
  Release `v<versionName>` con assets (Obtainium). Los assets de Release no usan la cuota de artefactos.
- Página de descargas `docs/index.html` (GitHub Pages desde `main` /docs): lee el último Release por API.
- Test DvripConfigChannelTest: el SET-ack sin eco es Success (cambio intencional de 94c8d73); el servidor de prueba ya no se cuelga (soTimeout + finally).

## Cierre 1.1.16-es.1 — 26 de noviembre de 2026

- Aprobado por el usuario tras pruebas en Android TV y celular (instalación `-r -d`, firma
  `9d0cc011…1ab5`, versionCode 48). Builds de prueba hechas en la rama temporal
  `prueba/tv-controles-banner` (workflow de prueba solo en esos commits; rama y borradores eliminados al cerrar).
- TV: foco neón continuo (Home, panel, Calendario), sin PiP, banner fijo y completo, etiqueta del modo
  del mando, atajos Rojo/Verde/Amarillo/Azul, Atrás cierra la barra y luego abre el panel panorámico.
- Celular: fila «Hablar» + «Enviar a pantalla»; tres puntos visibles; icono con el arte oficial
  (inset 20 % en `mipmap-anydpi-v26/ic_launcher.xml`, autorizado expresamente por el usuario).
- Enviar a pantalla: `screenlink/` (NSD `_clickvigia._tcp.` + código de 4 dígitos); la TV abre cámaras
  que ya tiene guardadas, sin enviar contraseñas.
- Calidad: Ligero vuelve solo a Full HD (en vivo tras 3 min; grabaciones tras ~4-5 s de vídeo).
  Abrir una grabación directo en Full HD no entrega vídeo en esta cámara: por eso abre en Ligero.
- DVR fluido: `HardwareVideoDecoder` limita a 120 ms el adelanto de cada fotograma.
- Búfer anti-jitter DVR de 1 s (`JITTER_BUFFER_NS`): ráfagas Wi-Fi con pausas de hasta ~1 s no
  congelan la imagen; si la pausa es mayor, el reloj se reinicia con 0,7 s de margen. Calendario y
  Grabaciones tienen «↻ Recargar»; un fallo de Full HD vuelve solo a Ligero (una vez por clip).
- Calendario: una sola lista con scroll; el reproductor DVR va en la misma ventana (dentro de un
  Dialog el SurfaceView quedaba negro); velocidades 0,5x/1x/2x/4x y Full HD/Ligero.
- Fotos siempre en Full HD: en vivo, si está en Ligero, `takeSnapshot` pasa un momento al stream
  principal (sin cambiar el ajuste guardado), copia el fotograma a la resolución del vídeo
  (`SnapshotCapture` agranda la Surface solo durante la copia) y vuelve a Ligero. Fotos de eventos
  (Calendario/Grabaciones): al abrirlas se extrae el fotograma del vídeo principal, sin botón previo.
- TV: en Grabaciones/Calendario ▶ pasa de Videos a Fotos de eventos y ◀ regresa (desde la pestaña o desde el borde de la lista), sin pulsar OK.
- Web: `docs/index.html` con Open Graph, banner y botones para compartir; imágenes en `docs/branding/`.
  Incluye la sección "Novedades de la versión 1.1.16-es.1" (pendiente de validar en dispositivo).
- Despliegue de la landing: `.github/workflows/pages.yml`, solo manual (`workflow_dispatch`). Publica
  únicamente `index.html`, `logo.svg` y `branding/`, nunca `docs/` completo, y aborta si hay IPs privadas.
  Requiere Pages habilitado en `clicktvdigital/CLICK-VIGIA`.

- DVR en Live (Grabaciones de la vista en vivo): la barra de controles (FHD, Ligero, velocidades,
  recargar, cerrar, pantalla completa y deslizador) se oculta a los 3,5 s mientras el vídeo reproduce;
  un toque, cualquier control o OK del mando la vuelve a mostrar. En pausa, detenido o abriendo, queda visible.
  «Pantalla completa» oculta cabecera, pestañas y lista; en celular girar a horizontal la activa y volver
  a vertical la quita. Pantalla completa con DVR bloquea la orientación horizontal por sensor. El vídeo
  conserva su proporción real. Estado: `DeviceManagementUiState.dvrPlaybackPlaying` + `LiveControlScreen`.
  Pendiente de compilar en GitHub Actions y probar en celular y TV.

### Pendiente
- Vídeo V380 (protocolo cerrado) y fallo esporádico de Media3 RTSP ante una petición mal formada de la cámara.
- Decidir con el usuario cómo publicar: la historia antigua de `clicktv-desarrollo` contiene IPs
  domésticas; `main` es la historia limpia.
