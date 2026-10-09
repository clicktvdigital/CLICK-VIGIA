package com.voidnullvalue.icseelocal.config

data class FieldDoc(val label: String, val description: String, val values: Map<String, String> = emptyMap())

object ConfigFieldDocs {
    private val ONOFF = mapOf("0x00000000" to "Desactivado", "0x00000001" to "Activado", "0" to "Desactivado", "1" to "Activado")
    private val docs = mapOf(
        "PictureFlip" to FieldDoc("Invertir imagen verticalmente", "Gira la imagen de arriba abajo.", ONOFF),
        "PictureMirror" to FieldDoc("Reflejar imagen horizontalmente", "Invierte izquierda y derecha.", ONOFF),
        "RejectFlicker" to FieldDoc("Corrección de parpadeo", "Reduce el parpadeo de iluminación artificial. Los valores dependen del firmware."),
        "BLCMode" to FieldDoc("Compensación de contraluz", "Aclara sujetos oscuros situados delante de un fondo brillante."),
        "DayNightColor" to FieldDoc("Modo de imagen diurna y nocturna", "Depende del modelo. En tu XM530 R80X20-PQ: 0 corresponde a infrarrojo y 3 a detección inteligente en VMS. Cambiar a color por sí solo no confirma el encendido de los LED."),
        "WhiteBalance" to FieldDoc("Balance de blancos", "Ajusta los colores según la iluminación. La codificación depende del firmware."),
        "AeSensitivity" to FieldDoc("Respuesta de exposición automática", "Controla cómo reacciona la exposición ante cambios de luz."),
        "DncThr" to FieldDoc("Umbral de cambio día y noche", "Umbral usado para decidir el cambio según la iluminación."),
        "Day_nfLevel" to FieldDoc("Reducción de ruido diurna", "Suaviza el grano en la imagen de día."),
        "Night_nfLevel" to FieldDoc("Reducción de ruido nocturna", "Suaviza el grano en la imagen nocturna."),
        "ElecLevel" to FieldDoc("Brillo objetivo de exposición", "Nivel de brillo que busca la exposición automática."),
        "IRCUTMode" to FieldDoc("Control del filtro infrarrojo", "En tu cámara, VMS muestra el valor 0 como control por la placa de iluminación. Mantén ese ajuste para el modo inteligente que ya funciona."),
        "AutoGain" to FieldDoc("Ganancia automática", "Amplifica automáticamente la señal con poca luz; puede aumentar el ruido.", ONOFF),
        "Gain" to FieldDoc("Nivel de ganancia", "Amplificación de la señal de imagen."),
        "SwitchMode" to FieldDoc("Modo de cambio día y noche", "Codificación dependiente del modelo. No equivale necesariamente a encender los LED blancos."),
        "KeepDayPeriod" to FieldDoc("Horario diurno", "Período de funcionamiento en modo diurno, si el firmware lo admite."),
        "NightEnhance" to FieldDoc("Mejora nocturna", "Procesamiento para aclarar la imagen nocturna.", ONOFF),
        "LowLuxMode" to FieldDoc("Modo de poca luz", "Puede alargar la exposición para aclarar escenas oscuras.", ONOFF),
        "Enable" to FieldDoc("Activar", "Activa esta función o este período; su significado depende de la sección."),
        "Level" to FieldDoc("Nivel", "Nivel de la función de esta sección; no siempre representa sensibilidad al movimiento."),
        "RecordEnable" to FieldDoc("Grabar al detectar", "Solicita grabación al activarse el evento. Requiere almacenamiento disponible."),
        "SnapEnable" to FieldDoc("Capturar imagen al detectar", "Solicita una fotografía al activarse el evento."),
        "MessageEnable" to FieldDoc("Avisos de detección", "Activa la solicitud de avisos de la cámara. No garantiza notificaciones en esta aplicación."),
        "PtzEnable" to FieldDoc("Acción de movimiento PTZ", "Ejecuta la acción PTZ configurada al detectar; no implica seguimiento automático."),
        "AlarmOutEnable" to FieldDoc("Salida de alarma cableada", "Activa la salida física si la cámara dispone de ella."),
        "BeepEnable" to FieldDoc("Aviso sonoro", "Solicita un aviso mediante el zumbador, si existe."),
        "MailEnable" to FieldDoc("Aviso por correo", "Requiere un servidor de correo configurado y compatible."),
        "FTPEnable" to FieldDoc("Enviar a servidor FTP", "Requiere un servidor FTP configurado y compatible."),
        "RecordLatch" to FieldDoc("Grabación posterior al evento (s)", "Tiempo adicional de grabación después del evento."),
        "AlarmOutLatch" to FieldDoc("Duración de salida de alarma (s)", "Tiempo que permanece activa la salida cableada."),
        "EventLatch" to FieldDoc("Retención del evento (s)", "Tiempo de retención del evento; el comportamiento exacto depende del firmware."),
        "AutoLogout" to FieldDoc("Cierre de sesión automático (min)", "Tiempo de inactividad antes de cerrar el menú local."),
        "FontSize" to FieldDoc("Tamaño del texto superpuesto", "Tamaño del texto que aparece sobre la imagen."),
        "HttpPort" to FieldDoc("Puerto HTTP", "Puerto de la interfaz web, si está disponible."),
        "TCPPort" to FieldDoc("Puerto DVRIP (TCP)", "Puerto de control y datos usado por esta aplicación."),
        "SSLPort" to FieldDoc("Puerto SSL/TLS", "Puerto informado para conexiones seguras; su presencia no confirma que el servicio esté activo."),
        "HostName" to FieldDoc("Nombre del equipo", "Nombre de la cámara en la red."),
        "MAC" to FieldDoc("Dirección MAC", "Identificador de la interfaz de red. Se muestra solo para consulta."),
        "DvrMac" to FieldDoc("Dirección MAC", "Identificador de la interfaz de red. Se muestra solo para consulta."),
        "GateWay" to FieldDoc("Puerta de enlace", "Dirección del router en esta red."),
        "HostIP" to FieldDoc("Dirección IP", "Dirección de la cámara en tu red local."),
        "Submask" to FieldDoc("Máscara de subred", "Define qué direcciones pertenecen a la misma red local."),
        "MaxBps" to FieldDoc("Límite de ancho de banda", "Límite de transferencia informado por el firmware. La interpretación de 0 depende del modelo."),
        "MonMode" to FieldDoc("Transporte de video", "Modo de transporte informado por la cámara, por ejemplo TCP."),
        "TCPMaxConn" to FieldDoc("Máximo de conexiones TCP", "Límite de conexiones simultáneas permitido por el equipo."),
        "UseHSDownLoad" to FieldDoc("Descarga rápida", "Permite descargas a mayor velocidad si el equipo lo admite.", ONOFF),
        "TransferPlan" to FieldDoc("Prioridad de transmisión", "Preferencia usada por el equipo para transmitir video."),
        "PreRecord" to FieldDoc("Grabación previa (s)", "Video que se conserva de antes del evento, si la cámara lo admite."),
        "Redundancy" to FieldDoc("Grabación redundante", "Copia adicional en otro almacenamiento compatible.", ONOFF),
        "RecordMode" to FieldDoc("Modo de grabación", "Elige grabación por horario, manual o desactivada."),
        "PacketLength" to FieldDoc("Duración de cada archivo (min)", "Duración objetivo de cada archivo de grabación."),
        "Channel" to FieldDoc("Canal", "Índice del canal en el protocolo. El primer canal suele ser 0."),
        "Mask" to FieldDoc("Máscara de programación", "Mapa interno del horario. Se conserva al editar los períodos."),
        "TimeSection" to FieldDoc("Horario", "Períodos enviados por la cámara. Su primer valor depende de la sección: en detección indica activación; en grabación selecciona el tipo de grabación."),
        "WorkSheet" to FieldDoc("Programación semanal", "Períodos de cada día; el primer día suele ser domingo."),
        "OverWrite" to FieldDoc("Cuando se llena la tarjeta", "Permite sobrescribir lo más antiguo o detener la grabación."),
        "LocalNo" to FieldDoc("Número del equipo", "Dirección utilizada por mandos o sistemas compatibles."),
        "MachineName" to FieldDoc("Nombre de la cámara", "Nombre descriptivo del dispositivo."),
        "VideoStandard" to FieldDoc("Norma de video", "Norma regional PAL o NTSC."),
        "AutoLogoutTime" to FieldDoc("Cierre de sesión automático (min)", "Tiempo de inactividad del menú local."),
        "TimeTitleAttribute" to FieldDoc("Fecha y hora en imagen", "Ajustes del texto de fecha y hora superpuesto."),
        "ChannelTitleAttribute" to FieldDoc("Nombre en imagen", "Ajustes del nombre de cámara superpuesto."),
        "EncodeBlend" to FieldDoc("Incluir en el video grabado", "Incorpora el texto en la imagen codificada."),
        "SendMail" to FieldDoc("Enviar correo", "Solicita un aviso al servidor de correo configurado.", ONOFF),
        "EventHandler" to FieldDoc("Acciones ante detección", "Acciones que solicita la cámara cuando ocurre el evento."),
        "AlarmType" to FieldDoc("Tipo de alarma", "Código interno del firmware; conserva el valor si no conoces su significado."),
        "AlarmInfo" to FieldDoc("Información de alarma", "Texto o información adicional del evento."),
        "AlarmOutMask" to FieldDoc("Salidas de alarma seleccionadas", "Selección de salidas cableadas. Solo funcionarán si existen en el equipo."),
        "RecordMask" to FieldDoc("Canales para grabar", "Canales seleccionados para grabación por evento."),
        "SnapShotMask" to FieldDoc("Canales para capturas", "Canales seleccionados para capturar imágenes."),
        "ShowInfoMask" to FieldDoc("Canales para información", "Canales seleccionados para mostrar información del evento."),
        "MatrixMask" to FieldDoc("Canales de matriz", "Selección de canales de una matriz de video compatible."),
        "TourMask" to FieldDoc("Canales de recorrido", "Selección para recorrido de visualización en equipos compatibles."),
        "MatrixEnable" to FieldDoc("Activar matriz de video", "Función para equipos con matriz de video. Puede no aplicarse a esta cámara."),
        "MsgtoNetEnable" to FieldDoc("Enviar evento por red", "Aviso de red del firmware; requiere un receptor compatible."),
        "MultimediaMsgEnable" to FieldDoc("Mensaje multimedia", "Función de mensajería del firmware; puede no estar disponible."),
        "ShortMsgEnable" to FieldDoc("Mensaje corto", "Función de mensajería del firmware; requiere un servicio compatible."),
        "MMSEnable" to FieldDoc("Mensajería MMS", "Función del firmware que puede no estar disponible en esta cámara."),
        "LogEnable" to FieldDoc("Registrar evento", "Solicita anotar el evento en el registro de la cámara."),
        "ShowInfo" to FieldDoc("Mostrar información del evento", "Solicita información en pantalla en equipos compatibles."),
        "TipEnable" to FieldDoc("Aviso de evento", "Aviso del firmware; depende del equipo."),
        "TourEnable" to FieldDoc("Recorrido de visualización", "Función de recorrido de canales en equipos compatibles; no equivale al giro físico de la cámara."),
        "VoiceEnable" to FieldDoc("Aviso de voz", "Reproduce un aviso si el firmware y el altavoz lo admiten."),
        "VoiceTipInterval" to FieldDoc("Intervalo de aviso de voz", "Intervalo entre avisos; la unidad depende del firmware."),
        "VoiceType" to FieldDoc("Tipo de voz", "Código del mensaje de voz. No se conoce una lista verificada para este modelo."),
        "PIRCheckTime" to FieldDoc("Tiempo de comprobación PIR", "Ajuste para sensor PIR, si el equipo dispone de él."),
        "Dejitter" to FieldDoc("Filtro de eventos repetidos", "Reduce activaciones repetidas; su interpretación depende del firmware."),
        "PtzLink" to FieldDoc("Acción PTZ vinculada", "Tipo de acción y posición asociada. Ninguna significa que no hay acción configurada."),
        "Region" to FieldDoc("Zona de detección", "Mapa de celdas de detección. No es un valor de sensibilidad."),
        "ApertureMode" to FieldDoc("Modo de apertura", "Control del iris en equipos compatibles."),
        "EsShutter" to FieldDoc("Modo de obturación", "Código del modo de exposición del sensor."),
        "ExposureParam" to FieldDoc("Exposición", "Parámetros del tiempo de exposición."),
        "LeastTime" to FieldDoc("Exposición mínima", "Valor interno de tiempo de exposición."),
        "MostTime" to FieldDoc("Exposición máxima", "Valor interno de tiempo de exposición."),
        "GainParam" to FieldDoc("Ganancia", "Parámetros de amplificación de imagen."),
        "InfraredSwap" to FieldDoc("Invertir señal infrarroja", "Configuración de hardware; conserva el valor actual."),
        "IrcutSwap" to FieldDoc("Invertir señal del filtro IR", "Configuración de hardware; conserva el valor actual."),
        "AeMeansure" to FieldDoc("Medición de exposición", "Método de medición de luz del sensor."),
        "AutomaticAdjustment" to FieldDoc("Ajuste automático", "Código de ajuste automático del firmware."),
        "BroadTrends" to FieldDoc("Rango dinámico", "Ajustes de procesamiento del rango de iluminación."),
        "CorridorMode" to FieldDoc("Modo pasillo", "Modo de imagen para escenas verticales, si se admite."),
        "Dis" to FieldDoc("Estabilización de imagen", "Procesamiento de estabilización, si se admite."),
        "ExposureTime" to FieldDoc("Tiempo de exposición", "Valor interno del tiempo de exposición."),
        "LDCValue" to FieldDoc("Nivel de corrección de lente", "Intensidad de corrección de distorsión."),
        "Ldc" to FieldDoc("Corrección de distorsión", "Corrección de lente, si se admite."),
        "LightRestrainLevel" to FieldDoc("Reducción de luces intensas", "Nivel de compensación de luces muy brillantes."),
        "OneKeyOpenWL" to FieldDoc("Solicitud de luz blanca", "Opción del firmware; en las pruebas anteriores no bastó para encender los LED."),
        "PreventOverExpo" to FieldDoc("Evitar sobreexposición", "Reduce zonas demasiado brillantes, si se admite."),
        "SoftLedThr" to FieldDoc("Umbral de iluminación", "Umbral interno del control de LED."),
        "SoftPhotosensitivecontrol" to FieldDoc("Detección de luz por imagen", "Función de control de iluminación del firmware."),
        "Style" to FieldDoc("Estilo de imagen", "Perfil de procesamiento de color e imagen."),
        "Brightness" to FieldDoc("Brillo de luz blanca", "Nivel solicitado; requiere compatibilidad del dispositivo."),
        "MoveTrigLight" to FieldDoc("Luz por detección", "Ajustes de iluminación activada por movimiento."),
        "Duration" to FieldDoc("Duración (s)", "Tiempo solicitado para esta acción."),
        "WorkMode" to FieldDoc("Modo de funcionamiento", "Modo solicitado al controlador de luz blanca."),
        "WorkPeriod" to FieldDoc("Horario de iluminación", "Período diario usado por el modo de iluminación."),
        "SHour" to FieldDoc("Hora de inicio", "Hora del inicio del período."),
        "SMinute" to FieldDoc("Minuto de inicio", "Minuto del inicio del período."),
        "EHour" to FieldDoc("Hora de fin", "Hora del final del período."),
        "EMinute" to FieldDoc("Minuto de fin", "Minuto del final del período."),
    )
    fun forKey(key: String): FieldDoc? {
        val doc = docs[key] ?: return null
        val choices = when (key) {
            "RecordMode" -> mapOf("ConfigRecord" to "Según horario", "ManualRecord" to "Grabación continua manual", "ClosedRecord" to "Desactivada", "ConfigDesc" to "Según horario (alias antiguo)", "ManualDesc" to "Grabación continua manual (alias antiguo)", "ClosedDesc" to "Desactivada (alias antiguo)")
            "OverWrite" -> mapOf("OverWrite" to "Sobrescribir lo más antiguo", "KeepClose" to "Detener grabación")
            "TransferPlan" -> mapOf("AutoAdapt" to "Adaptación automática")
            "VideoStandard" -> mapOf("PAL" to "PAL", "NTSC" to "NTSC")
            else -> doc.values
        }
        return doc.copy(values = choices)
    }
    fun configIntro(configName: String): String? = when (configName) {
        "Record" -> "Programa las grabaciones por día. Conserva los parámetros del equipo que no cambies."
        "Detect.MotionDetect" -> "Activa la detección y elige sus acciones. Algunas funciones pertenecen a grabadores u otros modelos; que aparezcan aquí no confirma que tu cámara las admita."
        "General.General" -> "Nombre del equipo, almacenamiento, acceso local y norma de video."
        "NetWork.NetCommon" -> "Direcciones y puertos de red. Un cambio incorrecto puede dejar la cámara sin conexión. Las direcciones se muestran en formato IP y se convierten al formato del equipo al guardar."
        "Camera.Param", "Camera.ParamEx" -> "Ajustes avanzados de imagen. Los valores y funciones dependen del firmware. Para la luz blanca usa el selector de iluminación de la vista en vivo."
        else -> null
    }
    fun humanize(key: String): String = docs[key]?.label ?: "Parámetro del equipo: $key"
}
