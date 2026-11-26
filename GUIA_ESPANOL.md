# Actualización de iCSee Local Control en español

## Instalación sobre el proyecto existente

Guarda el ZIP en Descargas y ejecútalo con Python desde Termux:

```sh
python ~/storage/downloads/actualizar_icsee_es.zip
```

El instalador busca `~/Icsee-android`, valida que los archivos que va a modificar coincidan con la revisión enviada, respalda los originales en `backups/espanol_FECHA`, aplica los cambios, ejecuta las pruebas unitarias y compila la APK con el Gradle del proyecto. Después instala con `adb install -r`. Conserva el identificador de aplicación, la firma local y los datos. No desinstala la aplicación. Si la firma existente no coincide, Android rechazará la actualización: el instalador no intenta borrar la aplicación para evitarlo.

Si hay cambios locales posteriores en uno de los archivos afectados, se detiene antes de modificar nada. Si falla la compilación, deja el registro en el respaldo y conserva los cambios del proyecto para corregirlos; la aplicación instalada no cambia.

Opciones: `--project RUTA` elige el proyecto; `--apply-only` aplica sin compilar ni instalar; `--serial SERIAL` selecciona explícitamente el dispositivo ADB. Sin selección, usa el único dispositivo disponible o el `emulator-5554` previamente utilizado. No instala en otros dispositivos si hay ambigüedad.

## Iluminación

En la vista en vivo, abre **Controles → Iluminación**:

- **Doble luz por movimiento:** configura `DayNightColor=3`, `IRCUTMode=0` y `WhiteLight.WorkMode=Intelligent`. Es el perfil comprobado con VMS y tu prueba caminando. Conserva duración, sensibilidad y horario; el horario recibido es 18:00–06:00, según el reloj de la cámara.
- **Infrarrojo / blanco y negro:** solicita modo de imagen 0 y luz blanca `Close`. La aplicación vuelve a consultar los valores guardados.
- **LED blancos / color (prueba):** solicita modo de imagen 1 y luz blanca `Open`. No está verificado que esta combinación encienda físicamente los LED de tu cámara; pruebas previas de encendido no lo consiguieron. Se incluye como solicitud explícita, no como solución física confirmada. Si solo cambia el color, vuelve a Doble luz. Hará falta comparar la configuración leída antes y después de un encendido manual que sí funcione en VMS para confirmar el comando correcto.

El selector está restringido al hardware XM530_R80X20-PQ_8M y firmware V5.00.R02.00030695.10010.344506.0000000 observados. Una respuesta correcta del protocolo confirma valores guardados, no el estado físico de los LED. El filtro IR-cut controla la entrada de infrarrojo al sensor; no es por sí mismo el interruptor de luz blanca.

## Red y valores numéricos

| Ajuste | Valor del protocolo observado | Presentación |
|---|---|---|
| IP de cámara | 0x6401A8C0 | 192.168.1.100 (ejemplo) |
| Puerta de enlace | 0x0101A8C0 | 192.168.1.1 (ejemplo) |
| Máscara de subred | 0x00FFFFFF | 255.255.255.0 |

La aplicación convierte las direcciones respetando el orden de bytes del equipo. Los enteros hexadecimales se muestran en decimal y vuelven a codificarse al guardar. Las máscaras de grabación, capturas, información, matriz, recorrido y salida de alarma permiten seleccionar posiciones por canal/salida. No se presupone que existan 32 canales: el mapa del protocolo tiene 32 posiciones y únicamente se aplican las disponibles en el hardware.

La dirección MAC y los números de serie siguen siendo identificadores; no se convierten a números decimales. Los mapas de zona de detección conservan su estructura. Para valores cuyo significado depende del firmware se muestra una explicación y se evita inventar opciones.

## Para qué sirve cada sección

| Sección | Uso |
|---|---|
| Buscar cámaras | Localiza cámaras en la red o inicia vinculación Bluetooth compatible. |
| Vista múltiple | Muestra varias cámaras en una cuadrícula. |
| Ajustes de cámara | Guarda en el teléfono la dirección, puertos, canal y credenciales. |
| Video secundario | Usa el flujo de menor resolución para reducir consumo. |
| Dirección RTSP | Dirección del video para un reproductor compatible. Copiarla incluye las credenciales. |
| Recuperar cuenta asignada | Intenta consultar la cuenta creada por algunos modelos al vincular; no es universal. |
| Controles de movimiento | Giro, inclinación, zoom y posiciones favoritas según capacidades del equipo. |
| Invertir controles | Invierte las direcciones de movimiento, no la imagen. |
| Ajustes de imagen | Orientación, ganancia y funciones de imagen que expone el firmware. |
| Detección de movimiento | Activa detección, horarios y acciones asociadas. |
| Avisos de detección | Solicita avisos al firmware; no garantiza recepción de notificaciones en esta aplicación. |
| Acción PTZ | Ejecuta una acción o posición configurada; no implica seguimiento de personas. |
| Salida de alarma | Salida cableada, solo si existe físicamente. |
| Matriz y recorrido de canales | Funciones de grabadores o equipos compatibles; no confirman movimiento físico. |
| FTP y correo | Necesitan servidores configurados y soporte del firmware. |
| Grabaciones | Consulta y reproduce archivos de la tarjeta; permite descargarlos al teléfono. |
| Horario de grabación | Define períodos diarios y tipos de grabación. |
| Hora de cámara | Consulta o ajusta el reloj usado en grabaciones y horarios. |
| Formatear tarjeta | Borra permanentemente sus grabaciones tras la confirmación existente. |
| Cuentas | Consulta usuarios informados por la cámara y permite los cambios admitidos. |
| Diagnóstico | Estado de conexión, video, errores y datos técnicos. |

## Enviar video a la pantalla de la cámara

Según `AVTALK.md` y la implementación, esta función envía la imagen de la cámara del teléfono y el audio de su micrófono a una cámara con **pantalla y soporte AVTalk**. No comparte la pantalla del teléfono ni implementa Chromecast, Miracast o DLNA para cualquier televisor Android.

El error de tu captura significa que el inicio no recibió respuesta en 3 segundos. Por sí solo no demuestra incompatibilidad: puede ser falta de soporte o un problema de conexión. La explicación visible y el error de tiempo de espera ahora están en español. No se elimina la función ni se afirma compatibilidad con tu modelo sin comprobarla.

## Alcance de verificación

Se revisó sintaxis Kotlin y se probó el instalador en un proyecto temporal, incluida su protección frente a modificaciones posteriores. Se añadieron pruebas de conversiones y conservación de parámetros. En esta sesión no hay SDK Android completo ni conexión ADB con tu teléfono: las pruebas JVM, la compilación y la instalación reales se ejecutan por el instalador en Termux. No se han probado físicamente los modos nuevos en la cámara.

La interfaz y sus explicaciones principales están traducidas. Los identificadores del protocolo, nombres asignados por la cámara y detalles técnicos provenientes de excepciones externas pueden permanecer en su forma original. Los datos del protocolo no se traducen al enviarse.
