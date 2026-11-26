package com.voidnullvalue.icseelocal.ui.devicemanagement

import android.app.Application
import android.util.Log
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.voidnullvalue.icseelocal.app.IcseeApplication
import com.voidnullvalue.icseelocal.config.ChangeRandomUserClient
import com.voidnullvalue.icseelocal.config.ConfigResult
import com.voidnullvalue.icseelocal.config.DvripConfigChannel
import com.voidnullvalue.icseelocal.config.SystemInfo
import com.voidnullvalue.icseelocal.crypto.SofiaHash
import com.voidnullvalue.icseelocal.dvrip.DvripFrame
import com.voidnullvalue.icseelocal.dvrip.DvripMessageIds
import com.voidnullvalue.icseelocal.dvrip.DvripTransport
import com.voidnullvalue.icseelocal.model.CameraDescriptor
import com.voidnullvalue.icseelocal.model.ConnectionState
import com.voidnullvalue.icseelocal.session.CameraCredentials
import com.voidnullvalue.icseelocal.session.CameraSessionManager
import com.voidnullvalue.icseelocal.session.DvripCommandChannel
import com.voidnullvalue.icseelocal.storage.CameraStore
import com.voidnullvalue.icseelocal.storage.DownloadedClipRecord
import com.voidnullvalue.icseelocal.storage.RecordingDownloadIndex
import com.voidnullvalue.icseelocal.video.ClipThumbnailExtractor
import com.voidnullvalue.icseelocal.video.DvripBreviaryThumbnailClient
import com.voidnullvalue.icseelocal.video.RecordedClipExporter
import com.voidnullvalue.icseelocal.video.RecordedVideoStore
import com.voidnullvalue.icseelocal.video.SavedVideo
import com.voidnullvalue.icseelocal.video.SdPlaybackController
import com.voidnullvalue.icseelocal.video.SdPlaybackState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

/** Named configs this screen offers as generic advanced editors -- each answers on [DvripConfigChannel.getConfig]/[DvripConfigChannel.setConfig]. */
enum class AdvancedConfig(val configName: String, val label: String) {
    CAMERA_PARAM("Camera.Param", "Ajustes de imagen"),
    CAMERA_PARAM_EX("Camera.ParamEx", "Ajustes de imagen adicionales"),
    MOTION_DETECT("Detect.MotionDetect", "Detección de movimiento"),
    GENERAL("General.General", "General"),
    NET_COMMON("NetWork.NetCommon", "Network"),
    RECORD("Record", "Horario de grabación"),
}

/** One recorded clip returned by OPFileQuery (msg 1440). */
data class RecordedFile(
    val beginTime: String,
    val endTime: String,
    val fileName: String,
    val sizeText: String,
    val localUri: String? = null,
    val thumbPath: String? = null,
) {
    val isDownloaded: Boolean get() = !localUri.isNullOrBlank()
    val dayKey: String get() = beginTime.substringBefore(' ', beginTime)

    /**
     * XM firmware embeds the trigger in the file name:
     * `[M]` motion, `[A]` alarm, `[R]` scheduled/continuous.
     */
    val hasActivity: Boolean
        get() = "[M]" in fileName || "[A]" in fileName || "[H]" in fileName

    val activityLabel: String
        get() = when {
            "[M]" in fileName || "[H]" in fileName -> "Movimiento"
            "[A]" in fileName -> "Alarma"
            "[R]" in fileName -> "Continua"
            else -> "Grabación"
        }

    val durationLabel: String
        get() {
            val start = runCatching { java.time.LocalDateTime.parse(beginTime, DVR_TIME_FORMAT) }.getOrNull()
                ?: return ""
            val end = runCatching { java.time.LocalDateTime.parse(endTime, DVR_TIME_FORMAT) }.getOrNull()
                ?: return ""
            val seconds = java.time.Duration.between(start, end).seconds.coerceAtLeast(0L)
            val minutes = seconds / 60L
            val remain = seconds % 60L
            return if (minutes > 0) "${minutes} min ${remain} s" else "${remain} s"
        }

    companion object {
        private val DVR_TIME_FORMAT = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

enum class ClipLocalState { Remote, Downloading, Local }

/**
 * One account as reported by `GetAllUser` (msg 1472). [memo] is the telling field
 * on this firmware: the blank-password `admin` backdoor carries `"factory test
 * account"`, while the real per-device admin (a random name like `xkfu`) carries
 * `"admin 's account"`. [hasPassword]/[hasPasswordV2] show whether a real
 * credential is set without exposing it. Used to check whether the login we're
 * using is the transient factory account rather than a real one.
 */
data class DeviceAccount(
    val name: String,
    val group: String,
    val memo: String,
    val reserved: Boolean,
    val sharable: Boolean,
    val hasPassword: Boolean,
    val hasPasswordV2: Boolean,
)

/**
 * Parses a `GetAllUser` (msg 1473) response body into accounts. Tolerant of missing
 * fields and non-object entries. Pure/standalone so it's unit-testable without the
 * Android ViewModel.
 */
fun parseDeviceAccounts(responseText: String): List<DeviceAccount> {
    val root = runCatching { Json.parseToJsonElement(responseText) as? JsonObject }.getOrNull() ?: return emptyList()
    val arr = root["Users"]?.jsonArray ?: return emptyList()
    return arr.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull ?: ""
        fun b(k: String) = o[k]?.jsonPrimitive?.booleanOrNull ?: false
        DeviceAccount(
            name = s("Name"),
            group = s("Group"),
            memo = s("Memo"),
            reserved = b("Reserved"),
            sharable = b("Sharable"),
            hasPassword = s("Password").isNotEmpty(),
            hasPasswordV2 = s("PasswordV2").isNotEmpty(),
        )
    }
}

data class DeviceManagementUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val systemInfo: SystemInfo? = null,
    val storageInfo: JsonElement? = null,
    val deviceTime: String? = null,
    val clockSyncStatus: String? = null,
    val configValues: Map<String, JsonElement> = emptyMap(),
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val rebootRequested: Boolean = false,
    val passwordChangeInFlight: Boolean = false,
    val formatRequested: Boolean = false,
    val recordings: List<RecordedFile>? = null,
    val recordingsQuerying: Boolean = false,
    /** Selected motion/alarm recording's photographic preview (not a firmware-native alarm photo). */
    val photoEventClip: RecordedFile? = null,
    val photoPreviewPath: String? = null,
    val photoFullPath: String? = null,
    val photoSavedUri: String? = null,
    val photoResolution: String? = null,
    val photoBusy: Boolean = false,
    val photoError: String? = null,
    val selectedRecordingDay: String? = null,
    /** Exact DVR position selected from the 24h timeline. */
    val dvrSelectedTime: String? = null,
    /** Remote clip that contains [dvrSelectedTime]. */
    val dvrSelectedClip: RecordedFile? = null,
    val dvrPlaybackOpen: Boolean = false,
    val dvrPlaybackStatus: String? = null,
    /** Playback stream used by this camera. iCSee 8.9.7 uses streamType 0 for card playback. */
    val dvrPlaybackStreamType: Int = 1,
    /** Absolute position inside the selected clip, for the scrubber. */
    val dvrPlaybackPositionMs: Long = 0L,
    val dvrPlaybackDurationMs: Long = 0L,
    /** Aspect ratio obtained from actual DVR video frames (not the phone screen). */
    val dvrPlaybackAspectRatio: Float = 16f / 9f,
    /** Display speed only; recording on the camera is unaffected. */
    val dvrPlaybackSpeed: Float = 1f,
    val downloadingClip: String? = null,
    val downloadProgressBytes: Long = 0,
    val savedVideoUri: String? = null,
    val savedVideoLabel: String? = null,
    /** Local or cache file URI currently open in the in-app player. */
    val playUri: String? = null,
    /** True while streaming a remote clip into the player (not a gallery download). */
    val playBuffering: Boolean = false,
    val playProgressBytes: Long = 0,
    val playTitle: String? = null,
    val playError: String? = null,
    val accounts: List<DeviceAccount>? = null,
    val accountsQuerying: Boolean = false,
)

class DeviceManagementViewModel(application: Application) : AndroidViewModel(application), DefaultLifecycleObserver {
    private val store = CameraStore(application)
    private val recordingIndex = RecordingDownloadIndex(application)
    // Shared session owner -- this ViewModel no longer builds or shuts down managers;
    // it acquires the registry's single session for the camera (shared with live
    // view, for zero extra logins when both are used) and releases it. See
    // [CameraSessionRegistry].
    private val registry = (application as IcseeApplication).sessionRegistry
    private var sessionManager: CameraSessionManager? = null
    private var camera: CameraDescriptor? = null
    private var credentials: CameraCredentials? = null
    private var configChannel: DvripConfigChannel? = null

    // The coroutine observing the shared manager's state. Held so it can be cancelled
    // when we release the session (on re-load or navigation away).
    private var stateJob: Job? = null
    private var clockStatusJob: Job? = null

    // The camera we currently hold a registry acquire for (null = not holding).
    // Makes releaseSession idempotent so leaveFocus and onStop can't double-release.
    private var held: CameraDescriptor? = null

    /**
     * True while MainActivity says a device-mgmt-family screen (including Live's
     * recordings tab) is on screen. Survives [onStop] so [onStart] can re-attach
     * after backgrounding — without this, Live re-acquires but we stay detached
     * and play/download show "sesión de la cámara no disponible".
     */
    private var inFocus: Boolean = false

    private data class ReadySession(
        val transport: DvripTransport,
        val channel: DvripCommandChannel,
        val sessionId: UInt,
    )
    /** Serializes SD-card Claim/Download so thumb prefetch never races a full download. */
    private val sdDownloadMutex = Mutex()
    private var thumbPrefetchJob: Job? = null
    private var photoEventJob: Job? = null
    private var streamPlayJob: Job? = null
    private var recordingDayQueryJob: Job? = null
    /** Days already queried explicitly during this ViewModel lifetime, including empty days. */
    private val queriedRecordingDays = mutableSetOf<String>()
    private var playCacheFile: File? = null

    private var sdPlaybackController: SdPlaybackController? = null
    private var sdPlaybackStateJob: Job? = null
    private var dvrPlaybackSurface: Surface? = null
    private val dvrPlaybackSwitchMutex = Mutex()
    /** Coalesces rapid seek/open requests so only the newest restart reaches the camera. */
    private var dvrPlaybackRestartJob: Job? = null
    /** Monotonically identifies the latest playback request; stale starts are discarded. */
    private var dvrPlaybackGeneration = 0L

    private val _state = MutableStateFlow(DeviceManagementUiState())
    val state: StateFlow<DeviceManagementUiState> = _state.asStateFlow()

    // This ViewModel is Activity-scoped and outlives any individual screen --
    // navigating back to Live Control does NOT clear it. A camera's firmware in
    // this class (Xiongmai/XM-derived DVRIP) is known to be touchy about login
    // *rate*, not just failed passwords, so this app only ever logs in while a
    // screen that needs the session is actually the one in view (enterFocus/
    // leaveFocus below, driven by MainActivity) -- never as a standing background
    // service that reconnects on its own schedule.

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    /**
     * Called by MainActivity exactly when a device-management-family screen becomes
     * the one on screen (includes Live Control, which hosts the recordings tab).
     * Fires only on a real transition into the family (see MainActivity's
     * `LaunchedEffect` keyed on the family's camera id), not on every
     * recomposition, so bouncing between DeviceManagement and its sub-screens
     * (ConfigEditor, ImageSettings, PlaybackBrowser) for the same camera does not
     * re-acquire.
     */
    fun enterFocus(cameraId: String) {
        inFocus = true
        load(cameraId)
    }

    /**
     * Called by MainActivity exactly when navigation leaves the device-management
     * family. Releases the shared session back to the registry (which lingers
     * briefly then tears it down).
     */
    fun leaveFocus() {
        inFocus = false
        releaseSession()
    }

    fun load(cameraId: String) {
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            val found = store.cameras.first().firstOrNull { it.id == cameraId } ?: return@launch

            // Release any previously-held camera before acquiring the new one.
            releaseSession()

            camera = found
            val creds = store.credentialsFor(cameraId) ?: CameraCredentials("", "")
            credentials = creds
            acquireSession(found, creds)
        }
    }

    /**
     * Acquires the shared session for [found] from the registry (connecting it if
     * it isn't already up -- possibly reusing one live view is holding, for zero
     * extra logins) and observes its state to build the config channel.
     * Idempotent while already holding the same camera (safe for onStart + play).
     */
    private fun acquireSession(found: CameraDescriptor, creds: CameraCredentials) {
        if (held?.id == found.id && sessionManager != null) {
            credentials = creds
            return
        }
        val manager = registry.acquire(found.host, found.dvripPort, creds)
        sessionManager = manager
        held = found
        clockStatusJob?.cancel()
        clockStatusJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            manager.clockCoordinator.status.collect { clockStatus ->
                _state.value = _state.value.copy(clockSyncStatus = clockStatus)
            }
        }
        stateJob?.cancel()
        stateJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            manager.state.collect { connState ->
                _state.value = _state.value.copy(connectionState = connState)
                if (connState is ConnectionState.Authenticated) {
                    configChannel = DvripConfigChannel(manager.controlTransport!!, manager.commandChannel!!, connState.sessionId, getApplication())
                    refreshAll()
                }
            }
        }
    }

    /** Releases the shared session back to the registry. Idempotent. */
    private fun releaseSession() {
        val h = held ?: return
        held = null
        stateJob?.cancel()
        stateJob = null
        clockStatusJob?.cancel()
        clockStatusJob = null
        configChannel = null
        sessionManager = null
        registry.release(h.host, h.dvripPort)
    }

    override fun onStop(owner: LifecycleOwner) {
        // App backgrounded: release our registry ref. Live does the same; both
        // re-acquire on onStart while still inFocus. Deliberately NOT clearing
        // inFocus so onStart knows to come back.
        releaseSession()
    }

    override fun onStart(owner: LifecycleOwner) {
        if (!inFocus || held != null) return
        val found = camera ?: return
        val creds = credentials ?: return
        acquireSession(found, creds)
    }

    /**
     * Ensures we hold a live authenticated control session suitable for
     * SD-card Claim/Download. Re-attaches after backgrounding and waits briefly
     * if login is still in flight instead of failing immediately.
     */
    private suspend fun ensurePlaybackSession(timeoutMs: Long = 20_000L): ReadySession? {
        val found = camera ?: return null
        val creds = credentials
            ?: store.credentialsFor(found.id)
            ?: CameraCredentials("", "")
        credentials = creds

        if (held == null || sessionManager == null) {
            acquireSession(found, creds)
        }
        val manager = sessionManager ?: return null

        when (manager.state.value) {
            is ConnectionState.Failed, is ConnectionState.Disconnected -> {
                registry.reconnect(found.host, found.dvripPort, creds)
            }
            else -> Unit
        }

        val settled = withTimeoutOrNull(timeoutMs) {
            manager.state.first {
                it is ConnectionState.Authenticated ||
                    it is ConnectionState.Streaming ||
                    it is ConnectionState.Failed
            }
        }
        val sid = when (settled) {
            is ConnectionState.Authenticated -> settled.sessionId
            is ConnectionState.Streaming -> settled.sessionId
            else -> return null
        }
        val transport = manager.controlTransport ?: return null
        val channel = manager.commandChannel ?: return null
        return ReadySession(transport, channel, sid)
    }

    private fun withChannel(action: suspend (DvripConfigChannel) -> Unit) {
        val channel = configChannel
        if (channel == null) {
            _state.value = _state.value.copy(errorMessage = "Todavía sin conexión")
            return
        }
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, errorMessage = null)
            runCatching { action(channel) }
                .onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "La solicitud falló") }
            _state.value = _state.value.copy(busy = false)
        }
    }

    /** Reintenta una sola configuración sin volver a consultar todo el dispositivo. */
    fun refreshConfig(name: String) {
        withChannel { channel ->
            when (val r = channel.getConfig(name)) {
                is ConfigResult.Success -> _state.value = _state.value.copy(
                    configValues = _state.value.configValues + (name to r.value),
                    errorMessage = null,
                )
                is ConfigResult.Failure -> _state.value = _state.value.copy(
                    errorMessage = "La cámara no respondió a $name (código ${r.ret})",
                )
            }
        }
    }

    fun refreshAll() {
        withChannel { channel ->
            when (val r = channel.getInfo("SystemInfo")) {
                is ConfigResult.Success -> _state.value = _state.value.copy(systemInfo = SystemInfo.fromJson(r.value))
                is ConfigResult.Failure -> _state.value = _state.value.copy(errorMessage = "No se pudo consultar el sistema: código ${r.ret}")
            }
            when (val r = channel.getInfo("StorageInfo")) {
                is ConfigResult.Success -> _state.value = _state.value.copy(storageInfo = r.value)
                is ConfigResult.Failure -> { /* SD card may not be present -- not an error worth surfacing */ }
            }

            // V14 diagnostic: read the camera's real encoder configuration before
            // changing snapshot/event quality. This is READ ONLY: no encoder value
            // is written here. The raw response is logged so we can distinguish
            // Full HD from a genuine 4K main stream instead of upscaling a low-res image.
            when (val r = channel.getConfig("Simplify.Encode")) {
                is ConfigResult.Success -> {
                    Log.i("ICSEE_ENCODER", "Simplify.Encode=${r.value}")
                    _state.value = _state.value.copy(
                        configValues = _state.value.configValues + ("Simplify.Encode" to r.value),
                    )
                }
                is ConfigResult.Failure -> {
                    Log.w("ICSEE_ENCODER", "Simplify.Encode fallo ret=${r.ret} raw=${r.raw}")
                }
            }
            when (val r = channel.getAbility("EncodeCapability")) {
                is ConfigResult.Success -> {
                    Log.i("ICSEE_ENCODER", "EncodeCapability=${r.value}")
                    _state.value = _state.value.copy(
                        configValues = _state.value.configValues + ("EncodeCapability" to r.value),
                    )
                }
                is ConfigResult.Failure -> {
                    Log.w("ICSEE_ENCODER", "EncodeCapability fallo ret=${r.ret} raw=${r.raw}")
                }
            }

            // V18 diagnostics for the two remaining firmware-specific areas.
            // SupportExtRecord tells us whether a second recording configuration exists.
            when (val r = channel.getAbility("SupportExtRecord")) {
                is ConfigResult.Success -> Log.i("ICSEE_RECORD", "SupportExtRecord=${r.value}")
                is ConfigResult.Failure -> Log.i("ICSEE_RECORD", "SupportExtRecord no disponible ret=${r.ret}")
            }
            // Xiongmai's configuration-exchange document names the physical PTZ
            // cruise-route catalog Uart.PTZTour. Read only for now: if this camera
            // exposes it, the next step can program presets 1-4 in the camera itself.
            when (val r = channel.getConfig("Uart.PTZTour")) {
                is ConfigResult.Success -> {
                    Log.i("ICSEE_PTZ_TOUR", "Uart.PTZTour=${r.value}")
                    _state.value = _state.value.copy(
                        configValues = _state.value.configValues + ("Uart.PTZTour" to r.value),
                    )
                }
                is ConfigResult.Failure -> Log.i("ICSEE_PTZ_TOUR", "Uart.PTZTour no disponible ret=${r.ret} raw=${r.raw}")
            }
            AdvancedConfig.entries.forEach { cfg ->
                when (val r = channel.getConfig(cfg.configName)) {
                    is ConfigResult.Success -> {
                        if (cfg == AdvancedConfig.RECORD) {
                            android.util.Log.i("ICSEE_RECORD", "Record=${r.value}")
                        }
                        _state.value = _state.value.copy(
                            configValues = _state.value.configValues + (cfg.configName to r.value),
                        )
                    }
                    is ConfigResult.Failure -> { /* this camera may not support every config name -- skip silently, editor won't offer it */ }
                }
            }
        }
    }

    /**
     * Sends a raw (non-`{"Name":X,"X":{...}}`-catalog) command and awaits its
     * reply by message id, matching the same race-avoidance pattern
     * [DvripConfigChannel] and [com.voidnullvalue.icseelocal.session.DvripLoginNegotiator]
     * use: [DvripCommandChannel.sendJson] only sends -- it never waits for or
     * returns the camera's reply -- so the response must be subscribed to on
     * [DvripTransport.incomingFrames] *before* sending.
     */
    private suspend fun sendAndAwait(
        transport: DvripTransport,
        channel: DvripCommandChannel,
        requestMessageId: Int,
        responseMessageId: Int,
        json: String,
        timeoutMillis: Long = 8000,
    ): String? = withTimeoutOrNull(timeoutMillis) {
        coroutineScope {
            val responseDeferred = async(start = CoroutineStart.UNDISPATCHED) {
                transport.incomingFrames.filter { it.header.messageId == responseMessageId }.first()
            }
            channel.sendJson(requestMessageId, json)
            val frame: DvripFrame = responseDeferred.await()
            channel.decodeResponse(frame)
        }
    }

    /**
     * OPTimeQuery returns a bare string (`"OPTimeQuery":"2026-07-03 05:04:51"`),
     * not the `{"Name":X,"X":{...}}` per-config envelope, so it goes through
     * the command channel directly rather than [DvripConfigChannel].
     */
    fun refreshTime() {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = when (val current = manager.state.value) {
            is ConnectionState.Authenticated -> current.sessionId
            is ConnectionState.Streaming -> current.sessionId
            else -> return
        }
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, errorMessage = null)
            runCatching { manager.clockCoordinator.readClock(transport, channel, sid) }
                .onSuccess { value ->
                    _state.value = _state.value.copy(
                        deviceTime = value ?: _state.value.deviceTime,
                        errorMessage = if (value == null) "No se pudo consultar la hora" else null,
                    )
                }.onFailure {
                    _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudo consultar la hora")
                }
            _state.value = _state.value.copy(busy = false)
        }
    }

    /**
     * Applies the motion-only recording preset and forces the firmware's runtime
     * recorder out of any stale manual/regular state. The final persisted mode
     * remains ConfigRecord with an active TimeSection and recording Mask 0x2 (motion).
     */
    fun applyMotionOnlyRecordPreset(updated: JsonElement) {
        withChannel { channel ->
            fun accepted(r: ConfigResult): Boolean = when (r) {
                is ConfigResult.Success -> true
                is ConfigResult.Failure -> r.ret == 100
            }

            val stopped = replaceRecordMode(updated, "ClosedRecord")
            val scheduled = replaceRecordMode(updated, "ConfigRecord")

            _state.value = _state.value.copy(
                statusMessage = "Reiniciando el modo de grabación…",
                errorMessage = null,
            )

            if (!accepted(channel.setConfig("Record", stopped))) {
                _state.value = _state.value.copy(errorMessage = "No se pudo detener temporalmente la grabación")
                return@withChannel
            }

            kotlinx.coroutines.delay(700L)

            if (!accepted(channel.setConfig("Record", scheduled))) {
                _state.value = _state.value.copy(errorMessage = "No se pudo activar el modo por horario/movimiento")
                return@withChannel
            }

            kotlinx.coroutines.delay(700L)
            when (val verify = channel.getConfig("Record")) {
                is ConfigResult.Success -> {
                    android.util.Log.i("ICSEE_RECORD", "V17 Record verificado=${verify.value}")
                    _state.value = _state.value.copy(
                        statusMessage = "Solo movimiento 24/7 aplicado y motor de grabación reiniciado",
                        configValues = _state.value.configValues + ("Record" to verify.value),
                    )
                }
                is ConfigResult.Failure -> {
                    _state.value = _state.value.copy(
                        statusMessage = "Solo movimiento aplicado; no se pudo releer la configuración",
                        configValues = _state.value.configValues + ("Record" to scheduled),
                    )
                }
            }
        }
    }

    private fun replaceRecordMode(value: JsonElement, mode: String): JsonElement = when (value) {
        is JsonArray -> JsonArray(value.map { replaceRecordMode(it, mode) })
        is JsonObject -> JsonObject(
            value.mapValues { (key, child) ->
                if (key == "RecordMode") JsonPrimitive(mode)
                else replaceRecordMode(child, mode)
            },
        )
        else -> value
    }

    fun saveConfig(name: String, updated: JsonElement) {
        withChannel { channel ->
            val accepted = when (val r = channel.setConfig(name, updated)) {
                is ConfigResult.Success -> true
                is ConfigResult.Failure -> {
                    if (r.ret == 100) true else {
                        _state.value = _state.value.copy(errorMessage = "No se pudo guardar: código ${r.ret}")
                        false
                    }
                }
            }
            if (!accepted) return@withChannel
            kotlinx.coroutines.delay(300L)
            when (val verify = channel.getConfig(name)) {
                is ConfigResult.Success -> {
                    val exact = verify.value == updated
                    _state.value = _state.value.copy(
                        statusMessage = if (exact)
                            "Guardado y verificado en la cámara"
                        else
                            "Guardado; la cámara devolvió algunos valores normalizados",
                        configValues = _state.value.configValues + (name to verify.value),
                    )
                }
                is ConfigResult.Failure -> _state.value = _state.value.copy(
                    statusMessage = "Guardado; no se pudo hacer la lectura de verificación",
                    configValues = _state.value.configValues + (name to updated),
                )
            }
        }
    }

    /**
     * `{"Name":"OPMachine","OPMachine":{"Action":"Reboot"},"SessionID":"0x..."}`
     * on [DvripMessageIds.MACHINE_CONTROL]. The `{"Action":"Reboot"}` body is
     * confirmed from the vendor app's `DevAboutSettingActivity` (its reboot
     * button handler); the outer `{"Name":X,"X":{...},"SessionID":...}`
     * envelope matches every other confirmed-live named command in this app,
     * but this specific command has not itself been sent live (rebooting the
     * camera mid-development would interrupt further testing) -- see
     * PROTOCOL_STATUS.md. The camera drops the connection as it reboots, so a
     * response timeout here is treated as expected, not an error.
     */
    fun reboot() {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = (manager.state.value as? ConnectionState.Authenticated)?.sessionId ?: return
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, rebootRequested = false)
            runCatching {
                val json = """{"Name":"OPMachine","OPMachine":{"Action":"Reboot"},"SessionID":"0x%08x"}""".format(sid.toLong())
                sendAndAwait(transport, channel, DvripMessageIds.MACHINE_CONTROL, DvripMessageIds.MACHINE_CONTROL + 1, json, timeoutMillis = 3000)
                _state.value = _state.value.copy(statusMessage = "Reinicio solicitado; la cámara se desconectará temporalmente")
            }.onFailure { _state.value = _state.value.copy(statusMessage = "Reinicio solicitado; la cámara se desconectará temporalmente") }
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun requestReboot() {
        _state.value = _state.value.copy(rebootRequested = true)
    }

    fun cancelReboot() {
        _state.value = _state.value.copy(rebootRequested = false)
    }

    /**
     * `ChangeRandomUser` (msg 1660/1661) -- the vendor's `SetDevPsdActivity`
     * mechanism, sent over a throwaway **session-less** connection (no login,
     * no `SessionID`; see `ChangeRandomUserClient`). Two earlier approaches
     * were tried and both confirmed NOT to work against a real (non-`admin`)
     * account: legacy `ModifyPassword` alone, and `ModifyPassword` + a
     * `System.ExUserMap` read-modify-write with the vendor's `u()` password
     * obfuscation (both ACK `Ret:100` but the resulting `PasswordV2` never
     * authenticates the new password -- see PASSWORD_CHANGE_RE.md "live-tested
     * against xkfu"). `ChangeRandomUser` is the one that's **live-verified
     * working** (2026-07-07): old password rejected, new password
     * authenticates, immediately, no factory reset needed. Because it doesn't
     * use the shared session at all, it also doesn't touch the per-camera
     * Ret:205 login-rate budget.
     */
    fun changePassword(newPassword: String) {
        val cam = camera ?: return
        val creds = credentials ?: return
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, passwordChangeInFlight = true)
            runCatching {
                val result = ChangeRandomUserClient.changeUser(
                    host = cam.host,
                    port = cam.dvripPort,
                    currentRandomName = creds.username,
                    currentRandomPassword = creds.password,
                    newUsername = creds.username,
                    newPassword = newPassword,
                )
                if (result !is ChangeRandomUserClient.Result.Success) {
                    val detail = (result as? ChangeRandomUserClient.Result.Failure)?.detail
                    val ret = (result as? ChangeRandomUserClient.Result.Failure)?.ret
                    _state.value = _state.value.copy(errorMessage = "La cámara rechazó el cambio de contraseña (código=$ret${detail?.let { ": $it" } ?: ""})")
                    return@runCatching
                }

                // Ret:100 alone is not proof enough given this firmware's history --
                // verify by actually re-authenticating with the new password before
                // persisting or reporting success.
                val newCreds = CameraCredentials(creds.username, newPassword)
                if (reconnectAndAwait(cam, newCreds)) {
                    store.save(cam, newCreds)
                    credentials = newCreds
                    _state.value = _state.value.copy(statusMessage = "Contraseña cambiada")
                } else {
                    // New password doesn't actually authenticate -- restore the live
                    // session under the still-working old credentials.
                    reconnectAndAwait(cam, creds)
                    _state.value = _state.value.copy(
                        errorMessage = "La cámara aceptó el cambio, pero la nueva contraseña todavía no permite " +
                            "iniciar sesión. Se conserva la contraseña local anterior.",
                    )
                }
            }.onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudo cambiar la contraseña") }
            _state.value = _state.value.copy(busy = false, passwordChangeInFlight = false)
        }
    }

    /**
     * Changes the device account's username via `ModifyUser` (msg 1484):
     * fetches the full account object with `GetAllUser` (msg 1472), rewrites
     * its `Name`, and submits it back. Live-confirmed working 2026-07-03.
     * The password is unaffected (it rides along in the object unchanged).
     *
     * Renaming invalidates the current control session, so on success we
     * verify a fresh login under the new name, persist the new credentials,
     * and reconnect the live session under the new identity.
     */
    fun changeUsername(newUsername: String) {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = (manager.state.value as? ConnectionState.Authenticated)?.sessionId ?: return
        val cam = camera ?: return
        val creds = credentials ?: return
        if (newUsername.isBlank() || newUsername == creds.username) return
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true)
            runCatching {
                val sidHex = "0x%08x".format(sid.toLong())
                val listText = sendAndAwait(
                    transport, channel,
                    DvripMessageIds.USER_GET_ALL, DvripMessageIds.USER_GET_ALL_RESPONSE,
                    buildJsonObject { put("Name", "GetAllUser"); put("SessionID", sidHex) }.toString(),
                )
                val users = listText?.let { Json.parseToJsonElement(it) as? JsonObject }
                    ?.get("Users")?.jsonArray
                    ?: run {
                        _state.value = _state.value.copy(errorMessage = "No se pudo leer la lista de cuentas de la cámara")
                        return@runCatching
                    }
                val currentUser = users.map { it as JsonObject }
                    .firstOrNull { it["Name"]?.jsonPrimitive?.content == creds.username }
                    ?: run {
                        _state.value = _state.value.copy(errorMessage = "No se encontró la cuenta '${creds.username}' en la cámara")
                        return@runCatching
                    }
                val renamed = JsonObject(currentUser.toMutableMap().apply { put("Name", JsonPrimitive(newUsername)) })
                val request = buildJsonObject {
                    put("Name", "ModifyUser")
                    put("UserName", creds.username)
                    put("User", renamed)
                    put("SessionID", sidHex)
                }.toString()
                val text = sendAndAwait(transport, channel, DvripMessageIds.USER_MODIFY, DvripMessageIds.USER_MODIFY_RESPONSE, request)
                val ret = text?.let { Regex("\"Ret\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                if (ret != 100) {
                    _state.value = _state.value.copy(errorMessage = "La cámara rechazó el cambio de usuario (código $ret)")
                    return@runCatching
                }
                val newCreds = CameraCredentials(newUsername, creds.password)
                if (reconnectAndAwait(cam, newCreds)) {
                    store.save(cam, newCreds)
                    credentials = newCreds
                    _state.value = _state.value.copy(statusMessage = "Usuario cambiado a '$newUsername'")
                } else {
                    // Restore the live session under the old identity.
                    reconnectAndAwait(cam, creds)
                    _state.value = _state.value.copy(
                        errorMessage = "La cámara aceptó la solicitud, pero falló el acceso con '$newUsername'. " +
                            "Es posible que el nombre de usuario no haya cambiado.",
                    )
                }
            }.onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudo cambiar el usuario") }
            _state.value = _state.value.copy(busy = false)
        }
    }

    /**
     * Reconnects the shared session under [creds] and waits for it to settle,
     * returning true iff it authenticated. This both re-establishes the live session
     * (mandatory after a credential change, which invalidates the old one) and serves
     * as the honest verification that the new credentials actually work -- one login
     * instead of the old throwaway-verify-then-reconnect pair. Routed through the
     * registry so the shared session and its stored credentials update for every
     * consumer, and so it stays under the per-camera login-rate ceiling.
     *
     * connect() tears the old session down synchronously before launching the new
     * attempt, so by the time this awaits, state has already left Authenticated --
     * no risk of reading the pre-reconnect success as if it were the new one.
     */
    private suspend fun reconnectAndAwait(cam: CameraDescriptor, creds: CameraCredentials): Boolean {
        registry.reconnect(cam.host, cam.dvripPort, creds)
        val manager = sessionManager ?: return false
        return withTimeoutOrNull(12_000) {
            manager.state.first {
                it is ConnectionState.Authenticated || it is ConnectionState.Failed
            } is ConnectionState.Authenticated
        } ?: false
    }

    fun clearStatus() {
        _state.value = _state.value.copy(statusMessage = null, errorMessage = null)
    }

    fun requestFormat() { _state.value = _state.value.copy(formatRequested = true) }
    fun cancelFormat() { _state.value = _state.value.copy(formatRequested = false) }

    /**
     * Formats the SD card via `OPStorageManager` (msg 1460). Body taken verbatim
     * from the vendor's `DevStorageSettingActivity.U1()`
     * (`Action:"Clear", Type:"Data"`). SerialNo/PartNo identify the disk/partition;
     * 0/0 targets the (single) card on an IPC. Destructive -- gated behind a
     * confirm dialog in the UI. Built from decompiled spec; not yet run live.
     */
    fun formatSdCard() {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = (manager.state.value as? ConnectionState.Authenticated)?.sessionId ?: return
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, formatRequested = false)
            runCatching {
                val json = buildJsonObject {
                    put("Name", "OPStorageManager")
                    put("OPStorageManager", buildJsonObject {
                        put("Action", "Clear")
                        put("Type", "Data")
                        put("SerialNo", 0)
                        put("PartNo", 0)
                    })
                    put("SessionID", "0x%08x".format(sid.toLong()))
                }.toString()
                val text = sendAndAwait(transport, channel, DvripMessageIds.STORAGE_MANAGER, DvripMessageIds.STORAGE_MANAGER + 1, json, timeoutMillis = 60000)
                val ret = text?.let { Regex("\"Ret\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                if (ret == 100) _state.value = _state.value.copy(statusMessage = "Tarjeta SD formateada")
                else _state.value = _state.value.copy(errorMessage = "Falló el formateo: código $ret")
            }.onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "Falló el formateo") }
            _state.value = _state.value.copy(busy = false)
        }
    }

    /**
     * Loads EVERY recorded clip on the SD card as one flat list (no day picker).
     * The camera rejects a wide multi-year `OPFileQuery` range (Ret:119), so we
     * read the recorded span from `StorageInfo` and query each day in it, then
     * merge. Live-confirmed 2026-07-09.
     */
    /**
     * V16 lightweight startup preload: query only TODAY once. It reuses the shared
     * authenticated camera session and does not scan previous days or download clips.
     */
    fun preloadTodayRecordings() {
        val today = java.time.LocalDate.now().toString()
        if (_state.value.recordingsQuerying || today in queriedRecordingDays) return
        loadRecordingDay(today)
    }

    /** Force a fresh query for the currently selected day (refresh button). */
    fun refreshSelectedRecordingDay() {
        val day = _state.value.selectedRecordingDay ?: java.time.LocalDate.now().toString()
        queriedRecordingDays.remove(day)
        loadRecordingDay(day)
    }

    fun loadAllRecordings() {
        recordingDayQueryJob?.cancel()
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = (manager.state.value as? ConnectionState.Authenticated)?.sessionId ?: return
        val ch = camera?.channel ?: 0
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(recordingsQuerying = true, recordings = null, errorMessage = null)
            runCatching {
                val storageJson = "{\"Name\":\"StorageInfo\",\"StorageInfo\":{},\"SessionID\":\"0x%08x\"}".format(sid.toLong())
                val storageText = sendAndAwait(transport, channel, DvripMessageIds.INFO_GET, DvripMessageIds.INFO_GET_RESPONSE, storageJson)
                val storageDays = recordedDays(storageText).ifEmpty {
                    listOf(java.time.LocalDate.now().toString())
                }
                queriedRecordingDays.clear()
                val all = ArrayList<RecordedFile>()
                var lastDiag: String? = null
                for (day in storageDays) {
                    val (files, diag) = queryDay(transport, channel, sid, ch, day)
                    queriedRecordingDays += day
                    all += files
                    if (diag != null) lastDiag = diag
                }
                all.sortByDescending { it.endTime.ifBlank { it.beginTime } }
                val cameraId = camera?.id ?: ""
                val local = recordingIndex.all().filter { it.cameraId == cameraId }
                val merged = all.map { clip ->
                    val hit = local.firstOrNull { it.fileName == clip.fileName && it.beginTime == clip.beginTime }
                    clip.copy(
                        localUri = hit?.uri?.takeIf { it.isNotBlank() },
                        thumbPath = hit?.thumbPath?.takeIf { path -> File(path).exists() },
                    )
                }
                val dayKeys = merged.map { it.dayKey }.distinct().sortedDescending()
                val selected = _state.value.selectedRecordingDay
                    ?: dayKeys.firstOrNull()
                    ?: storageDays.lastOrNull()
                    ?: java.time.LocalDate.now().toString()
                val diag = when {
                    merged.isNotEmpty() -> null
                    lastDiag != null -> lastDiag
                    else -> null // An empty selected day is valid; the UI shows it without treating it as a protocol error.
                }
                _state.value = _state.value.copy(
                    recordings = merged,
                    selectedRecordingDay = selected,
                    errorMessage = diag,
                )
                prefetchThumbsForDay(selected)
            }.onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "La consulta falló", recordings = emptyList()) }
            _state.value = _state.value.copy(recordingsQuerying = false)
        }
    }

    /** Runs one day's OPFileQuery (msg 1440); returns (clips, diagnostic-or-null). */
    private suspend fun queryDay(
        transport: DvripTransport,
        channel: DvripCommandChannel,
        sid: UInt,
        ch: Int,
        date: String,
    ): Pair<List<RecordedFile>, String?> {
        // Prefer h264 (this firmware's Type label); fall back to h265 if empty.
        val (h264, diag264) = queryDayPaged(transport, channel, sid, ch, date, type = "h264")
        if (h264.isNotEmpty()) return h264 to diag264
        val (h265, diag265) = queryDayPaged(transport, channel, sid, ch, date, type = "h265")
        if (h265.isNotEmpty()) return h265 to diag265
        return emptyList<RecordedFile>() to (diag264 ?: diag265)
    }

    /**
     * OPFileQuery returns at most 64 clips per response (OpenIPC/python-dvr).
     * Continuous recording often packs ~64 clips into ~12 hours, which looked
     * like the timeline was truncated — page by bumping BeginTime to the last
     * clip until a short page arrives.
     */
    private suspend fun queryDayPaged(
        transport: DvripTransport,
        channel: DvripCommandChannel,
        sid: UInt,
        ch: Int,
        date: String,
        type: String,
    ): Pair<List<RecordedFile>, String?> {
        val dayEnd = "$date 23:59:59"
        var begin = "$date 00:00:00"
        val all = ArrayList<RecordedFile>()
        val seen = HashSet<String>()
        var lastDiag: String? = null
        var pages = 0
        while (pages < MAX_FILE_QUERY_PAGES) {
            pages++
            val json = buildJsonObject {
                put("Name", "OPFileQuery")
                put("OPFileQuery", buildJsonObject {
                    put("BeginTime", begin)
                    put("EndTime", dayEnd)
                    put("Channel", ch)
                    put("DriverTypeMask", "0x0000FFFF")
                    // Event="*" is REQUIRED -- omitting it returns Ret:119 (live-confirmed).
                    put("Event", "*")
                    put("Type", type)
                    put("StreamType", "0x00000000")
                })
                put("SessionID", "0x%08x".format(sid.toLong()))
            }.toString()
            val text = sendAndAwait(transport, channel, DvripMessageIds.FILE_QUERY, DvripMessageIds.FILE_QUERY + 1, json, timeoutMillis = 15000)
            val page = text?.let { parseRecordings(it) } ?: emptyList()
            val ret = text?.let { Regex("\"Ret\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1) }
            if (text == null) {
                lastDiag = "La cámara no respondió dentro del tiempo de espera."
                break
            }
            if (page.isEmpty()) {
                // Ret:119 from XM firmware means there are no matching files in
                // this interval. Treat it as an empty day, not as a scary error.
                if (ret != null && ret != "100" && ret != "119" && all.isEmpty()) {
                    lastDiag = "La cámara rechazó la consulta (código $ret)."
                }
                break
            }
            var added = 0
            for (clip in page) {
                val key = clip.fileName + "|" + clip.beginTime
                if (seen.add(key)) {
                    all += clip
                    added++
                }
            }
            // Full page → more clips likely exist after the last BeginTime.
            if (page.size < FILE_QUERY_PAGE_SIZE) break
            val nextBegin = page.last().beginTime
            if (nextBegin.isBlank() || nextBegin <= begin) break
            // Avoid a tight loop if the camera keeps returning the same page.
            if (added == 0) break
            begin = nextBegin
        }
        return all to lastDiag
    }

    companion object {
        /** Firmware hard limit per OPFileQuery response (OpenIPC/python-dvr). */
        private const val FILE_QUERY_PAGE_SIZE = 64
        /** Safety cap: 64 × 40 ≈ 2560 clips/day. */
        private const val MAX_FILE_QUERY_PAGES = 40
    }

    /** Extracts the list of days ("yyyy-MM-dd") spanned by the recorded data in a StorageInfo reply. */
    private fun recordedDays(storageText: String?): List<String> {
        if (storageText == null) return emptyList()
        val dates = Regex("\"(?:Old|New)(?:Start|End)Time\"\\s*:\\s*\"(\\d{4}-\\d{2}-\\d{2}) ")
            .findAll(storageText)
            .map { it.groupValues[1] }
            .filter { it != "0000-00-00" }
            .toSortedSet()
        if (dates.isEmpty()) return emptyList()
        return try {
            val start = java.time.LocalDate.parse(dates.first())
            val end = java.time.LocalDate.parse(dates.last())
            generateSequence(start) { if (it < end) it.plusDays(1) else null }
                .map { it.toString() }
                .toList()
        } catch (e: Exception) {
            dates.toList()
        }
    }

    /** Synchronizes the camera clock to the phone. Uses verified OPTimeSetting and falls back to NoRTC. */
    fun setCameraClock() {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = when (val current = manager.state.value) {
            is ConnectionState.Authenticated -> current.sessionId
            is ConnectionState.Streaming -> current.sessionId
            else -> return
        }
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(busy = true, errorMessage = null, statusMessage = null)
            runCatching { manager.clockCoordinator.sync(transport, channel, sid, manual = true) }
                .onSuccess { outcome ->
                    _state.value = _state.value.copy(
                        deviceTime = outcome.cameraTime ?: _state.value.deviceTime,
                        statusMessage = if (outcome.ok) outcome.detail else null,
                        errorMessage = if (!outcome.ok) outcome.detail else null,
                    )
                }.onFailure {
                    _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudo sincronizar la hora")
                }
            _state.value = _state.value.copy(busy = false)
        }
    }

    /** XM OPFileQuery reports FileLength as hexadecimal/decimal ~KiB blocks. */
    private fun humanRecordingSize(raw: String): String {
        val value = when {
            raw.startsWith("0x", ignoreCase = true) -> raw.drop(2).toLongOrNull(16)
            else -> raw.toLongOrNull()
        } ?: return raw
        if (value <= 0L) return ""
        return if (value >= 1024L) {
            java.lang.String.format(java.util.Locale.US, "%.1f MB", value / 1024.0)
        } else {
            "$value KB"
        }
    }

    private fun parseRecordings(responseText: String): List<RecordedFile> {
        val root = runCatching { Json.parseToJsonElement(responseText) as? JsonObject }.getOrNull() ?: return emptyList()
        val arr = (root["OPFileQuery"] as? kotlinx.serialization.json.JsonArray) ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            fun s(k: String) = o[k]?.jsonPrimitive?.content ?: ""
            RecordedFile(
                beginTime = s("BeginTime"),
                endTime = s("EndTime"),
                fileName = s("FileName"),
                sizeText = humanRecordingSize(s("FileLength")),
            )
        }
    }

    fun selectRecordingDay(day: String) {
        val parsed = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return
        if (parsed.isAfter(java.time.LocalDate.now())) return

        _state.value = _state.value.copy(selectedRecordingDay = day, errorMessage = null)
        if (day in queriedRecordingDays) {
            prefetchThumbsForDay(day)
            return
        }
        loadRecordingDay(day)
    }

    /**
     * Queries one exact calendar day even when StorageInfo did not advertise it.
     * This is what allows the UI arrows to walk backwards through the SD card
     * instead of being limited to the dates initially inferred from StorageInfo.
     */
    fun loadRecordingDay(day: String) {
        val parsed = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return
        if (parsed.isAfter(java.time.LocalDate.now())) return
        val ch = camera?.channel ?: 0

        recordingDayQueryJob?.cancel()
        recordingDayQueryJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(
                selectedRecordingDay = day,
                recordingsQuerying = true,
                errorMessage = null,
            )
            val ready = ensurePlaybackSession()
            if (ready == null) {
                _state.value = _state.value.copy(
                    recordingsQuerying = false,
                    errorMessage = "No se pudo conectar con la cámara para consultar ese día.",
                )
                return@launch
            }
            runCatching {
                val (remote, diag) = queryDay(ready.transport, ready.channel, ready.sessionId, ch, day)
                val cameraId = camera?.id.orEmpty()
                val local = recordingIndex.all().filter { it.cameraId == cameraId }
                val resolved = remote.map { clip ->
                    val hit = local.firstOrNull { it.fileName == clip.fileName && it.beginTime == clip.beginTime }
                    clip.copy(
                        localUri = hit?.uri?.takeIf { it.isNotBlank() },
                        thumbPath = hit?.thumbPath?.takeIf { path -> File(path).exists() },
                    )
                }
                queriedRecordingDays += day
                val merged = (_state.value.recordings.orEmpty().filterNot { it.dayKey == day } + resolved)
                    .distinctBy { it.fileName + "|" + it.beginTime }
                    .sortedByDescending { it.endTime.ifBlank { it.beginTime } }
                _state.value = _state.value.copy(
                    recordings = merged,
                    selectedRecordingDay = day,
                    errorMessage = diag,
                )
                prefetchThumbsForDay(day)
            }.onFailure {
                _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudo consultar ese día")
            }
            _state.value = _state.value.copy(recordingsQuerying = false)
        }
    }

    fun previousRecordingDay() {
        val current = runCatching {
            java.time.LocalDate.parse(_state.value.selectedRecordingDay ?: java.time.LocalDate.now().toString())
        }.getOrDefault(java.time.LocalDate.now())
        selectRecordingDay(current.minusDays(1).toString())
    }

    fun nextRecordingDay() {
        val today = java.time.LocalDate.now()
        val current = runCatching {
            java.time.LocalDate.parse(_state.value.selectedRecordingDay ?: today.toString())
        }.getOrDefault(today)
        if (current.isBefore(today)) selectRecordingDay(current.plusDays(1).toString())
    }

    fun todayRecordingDay() {
        selectRecordingDay(java.time.LocalDate.now().toString())
    }

    /**
     * Resolve an exact timeline position (yyyy-MM-dd HH:mm:ss) to the remote
     * SD-card clip that contains that instant.
     */
    fun selectPlaybackTime(exactTime: String) {
        val target = parseTimelineDateTime(exactTime)
        if (target == null) {
            _state.value = _state.value.copy(
                dvrSelectedTime = exactTime,
                dvrSelectedClip = null,
                dvrPlaybackOpen = false,
                playError = "Hora DVR no válida: $exactTime",
            )
            return
        }

        val clip = _state.value.recordings.orEmpty().firstOrNull { item ->
            val begin = parseTimelineDateTime(item.beginTime)
            val end = parseTimelineDateTime(item.endTime)
            begin != null && end != null &&
                !target.isBefore(begin) &&
                target.isBefore(end)
        }

        if (clip == null) {
            _state.value = _state.value.copy(
                dvrSelectedTime = exactTime,
                dvrSelectedClip = null,
                dvrPlaybackOpen = false,
                dvrPlaybackStatus = null,
                playTitle = exactTime,
                playError = "No hay grabación en $exactTime",
            )
            return
        }

        // Remote DVR playback is shown in the SAME video surface used by Live.
        // Do not download the complete clip first: the direct OPPlayBack stream
        // starts immediately and closing it returns to Live.
        streamPlayJob?.cancel()

        // iCSee serializes this transition: finish the previous card stream before
        // exposing the next selection. This prevents an old Stop from killing a new Start.
        val generation = ++dvrPlaybackGeneration
        dvrPlaybackRestartJob?.cancel()
        dvrPlaybackRestartJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            dvrPlaybackSwitchMutex.withLock {
                if (generation != dvrPlaybackGeneration) return@withLock
                stopDirectDvrPlaybackLockedInternal(clearSurface = false)
                if (generation != dvrPlaybackGeneration) return@withLock
                val clipBegin = parseTimelineDateTime(clip.beginTime)
                val clipEnd = parseTimelineDateTime(clip.endTime)
                val clipDurationMs = if (clipBegin != null && clipEnd != null)
                    java.time.Duration.between(clipBegin, clipEnd).toMillis().coerceAtLeast(0L)
                else 0L
                val offsetMs = if (clipBegin != null)
                    java.time.Duration.between(clipBegin, target).toMillis()
                        .coerceIn(0L, clipDurationMs.coerceAtLeast(0L))
                else 0L
                val keepLigero = dvrLigeroChosenAtMs != 0L &&
                    android.os.SystemClock.elapsedRealtime() - dvrLigeroChosenAtMs < DVR_LIGERO_KEEP_MS
                dvrAutoFhdPending = !keepLigero
                dvrAutoFhdInProgress = false
                dvrLigeroFallbackDone = false
                dvrFhdFallbackDone = false
                _state.value = _state.value.copy(
                    dvrSelectedTime = exactTime,
                    dvrSelectedClip = clip,
                    dvrPlaybackOpen = true,
                    dvrPlaybackStatus = if (keepLigero) "Abriendo modo ligero…" else "Abriendo grabación…",
                    dvrPlaybackPositionMs = offsetMs,
                    dvrPlaybackDurationMs = clipDurationMs,
                    dvrPlaybackAspectRatio = 16f / 9f,
                    // Measured on the TV (V5 firmware): opening a clip directly in the main
                    // (FHD) stream often delivers no video within 8 s, while Ligero starts at
                    // once and a switch to FHD *during* playback works. So every clip starts in
                    // Ligero and moves to Full HD by itself once frames are flowing.
                    dvrPlaybackStreamType = 1,
                    playUri = null,
                    playBuffering = false,
                    playProgressBytes = 0,
                    playError = null,
                )
                // The Live recordings tab keeps its SurfaceView alive when the user
                // selects another event. surfaceCreated() will NOT fire again: start
                // the newly selected OPPlayBack here rather than requiring ↻.
                val surface = dvrPlaybackSurface
                if (surface != null && surface.isValid && generation == dvrPlaybackGeneration) {
                    startDirectDvrPlaybackLocked(surface, generation)
                }
            }
        }
    }

    /**
     * Starts direct SD-card playback (OPPlayBack Start / msg 1422)
     * at the exact time selected on the 24h timeline.
     */
    fun startDirectDvrPlayback(surface: Surface) {
        dvrPlaybackSurface = surface
        if (_state.value.dvrPlaybackOpen) scheduleDvrPlaybackRestart(surface)
    }

    private fun scheduleDvrPlaybackRestart(surface: Surface) {
        val generation = ++dvrPlaybackGeneration
        dvrPlaybackRestartJob?.cancel()
        dvrPlaybackRestartJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            dvrPlaybackSwitchMutex.withLock {
                if (generation == dvrPlaybackGeneration) {
                    startDirectDvrPlaybackLocked(surface, generation)
                }
            }
        }
    }

    /**
     * Start/restart OPPlayBack on the existing Surface. One SurfaceView and one
     * decoder are kept for the DVR session; seek replaces the stream serially.
     */
    private suspend fun startDirectDvrPlaybackLocked(surface: Surface, generation: Long) {
        if (!surface.isValid || generation != dvrPlaybackGeneration) return
        if (_state.value.downloadingClip != null || _state.value.playBuffering) {
            _state.value = _state.value.copy(dvrPlaybackStatus = "Espera a que termine la operación de la SD")
            return
        }
        thumbPrefetchJob?.cancel()
        val clip = _state.value.dvrSelectedClip ?: return
        val selectedTime = _state.value.dvrSelectedTime ?: return
        val ready = ensurePlaybackSession()
        if (generation != dvrPlaybackGeneration || !surface.isValid) return
        if (ready == null) {
            _state.value = _state.value.copy(dvrPlaybackStatus = "Cámara no disponible")
            return
        }

        val old = sdPlaybackController
        sdPlaybackController = null
        sdPlaybackStateJob?.cancel()
        sdPlaybackStateJob = null
        // MediaCodec.stop/release can take hundreds of ms (or longer on a sick
        // decoder). Never do it on the Android main thread.
        // Finish the old decoder/OPPlayBack stop even if a newer tap cancels this
        // request; otherwise the next request can race an orphaned old stream.
        withContext(Dispatchers.Default + NonCancellable) {
            runCatching { old?.stop() }
        }
        if (generation != dvrPlaybackGeneration || !surface.isValid) return

        val controller = SdPlaybackController(
            transport = ready.transport,
            commandChannel = ready.channel,
            sessionId = ready.sessionId,
        )
        sdPlaybackController = controller

        val clipBegin = parseTimelineDateTime(clip.beginTime)
        val selected = parseTimelineDateTime(selectedTime)
        val baseOffsetMs = if (clipBegin != null && selected != null)
            java.time.Duration.between(clipBegin, selected).toMillis().coerceAtLeast(0L)
        else 0L

        sdPlaybackStateJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            controller.state.collect { playback ->
                // A replaced controller can still emit for a moment: ignore it, or its
                // Playing/Error would be taken for the new stream's (Ligero ⇄ Full HD).
                if (sdPlaybackController !== controller) return@collect
                val text = when (playback) {
                    SdPlaybackState.Idle -> "Detenido"
                    SdPlaybackState.Buffering -> "Abriendo grabación…"
                    is SdPlaybackState.Playing ->
                        "Reproduciendo · ${dvrSpeedLabel(_state.value.dvrPlaybackSpeed)}"
                    is SdPlaybackState.Error -> playback.message
                }
                _state.value = _state.value.copy(
                    dvrPlaybackStatus = text,
                    dvrPlaybackPositionMs = if (playback is SdPlaybackState.Playing)
                        (baseOffsetMs + playback.positionMs).coerceAtMost(
                            _state.value.dvrPlaybackDurationMs.coerceAtLeast(baseOffsetMs)
                        )
                    else _state.value.dvrPlaybackPositionMs,
                    dvrPlaybackAspectRatio = if (
                        playback is SdPlaybackState.Playing &&
                        playback.videoWidth > 0 && playback.videoHeight > 0
                    ) {
                        (playback.videoWidth.toFloat() / playback.videoHeight)
                            .takeIf { it in 0.5f..3f } ?: _state.value.dvrPlaybackAspectRatio
                    } else _state.value.dvrPlaybackAspectRatio,
                )

                val type = _state.value.dvrPlaybackStreamType
                // Automatic Full HD: once Ligero is really rendering, switch to FHD at the
                // same second (one restart). Skipped when the user picked Ligero recently.
                if (playback is SdPlaybackState.Playing && type == 1 && dvrAutoFhdPending &&
                    playback.framesRendered >= DVR_AUTO_FHD_MIN_FRAMES
                ) {
                    dvrAutoFhdPending = false
                    dvrAutoFhdInProgress = true
                    _state.value = _state.value.copy(
                        dvrPlaybackStreamType = 0,
                        dvrPlaybackStatus = "Pasando a Full HD…",
                    )
                    seekDvrPlayback(_state.value.dvrPlaybackPositionMs)
                } else if (playback is SdPlaybackState.Playing && type == 0) {
                    dvrAutoFhdInProgress = false
                } else if (playback is SdPlaybackState.Error && type == 0 && !dvrFhdFallbackDone) {
                    // FHD did not answer for this clip (automatic or chosen): go back to Ligero
                    // once, at the same second, instead of leaving a black screen.
                    dvrAutoFhdInProgress = false
                    dvrAutoFhdPending = false
                    dvrFhdFallbackDone = true
                    _state.value = _state.value.copy(
                        dvrPlaybackStreamType = 1,
                        dvrPlaybackStatus = "Full HD no respondió en esta grabación · sigue en modo ligero",
                    )
                    seekDvrPlayback(_state.value.dvrPlaybackPositionMs)
                } else if (playback is SdPlaybackState.Error && type == 1 && !dvrLigeroFallbackDone) {
                    // Ligero is not recorded for every clip: fall back to Full HD at once
                    // (same position) instead of leaving the player stuck on an error.
                    dvrLigeroChosenAtMs = 0L
                    dvrLigeroFallbackDone = true
                    dvrAutoFhdPending = false
                    _state.value = _state.value.copy(
                        dvrPlaybackStreamType = 0,
                        dvrPlaybackStatus = "Modo ligero no disponible en esta grabación · cambiando a Full HD…",
                    )
                    seekDvrPlayback(_state.value.dvrPlaybackPositionMs)
                }
            }
        }

        controller.setPlaybackSpeed(_state.value.dvrPlaybackSpeed)
        if (generation != dvrPlaybackGeneration || !surface.isValid) return
        controller.start(
            scope = viewModelScope,
            surface = surface,
            fileName = clip.fileName,
            begin = selectedTime,
            end = clip.endTime,
            // FHD uses the recorded main stream (0). Ligero probes the card's
            // secondary playback stream (1) when the firmware exposes it.
            streamType = _state.value.dvrPlaybackStreamType,
        )
        controller.setPlaybackSpeed(_state.value.dvrPlaybackSpeed)
    }

    /** Switch card playback quality without touching the LIVE RTSP stream. */
    fun setDvrPlaybackStreamType(streamType: Int) {
        val normalized = if (streamType == 1) 1 else 0
        if (_state.value.dvrPlaybackStreamType == normalized) return
        dvrLigeroChosenAtMs = if (normalized == 1) android.os.SystemClock.elapsedRealtime() else 0L
        dvrAutoFhdPending = false
        dvrAutoFhdInProgress = false
        _state.value = _state.value.copy(
            dvrPlaybackStreamType = normalized,
            dvrPlaybackStatus = if (normalized == 0) "Cambiando a Full HD…" else "Cambiando a modo ligero…",
        )
        if (_state.value.dvrPlaybackOpen) {
            // Same restart as a seek, at the current position: both modes switch in one
            // step and continue where the user was instead of starting the clip over.
            seekDvrPlayback(_state.value.dvrPlaybackPositionMs)
        }
    }

    /** When the user last chose Ligero for SD playback (0 = Full HD). Ligero is kept
     *  for new clips only within [DVR_LIGERO_KEEP_MS]; after that they open in Full HD. */
    private var dvrLigeroChosenAtMs = 0L
    /** This clip should still move from Ligero to Full HD by itself. */
    private var dvrAutoFhdPending = false
    /** An automatic Ligero → Full HD switch is in flight (undo it if FHD fails). */
    private var dvrAutoFhdInProgress = false
    /** Ligero already failed once for this clip and fell back to Full HD (no loops). */
    private var dvrLigeroFallbackDone = false
    /** Full HD already failed once for this clip and fell back to Ligero (no loops). */
    private var dvrFhdFallbackDone = false

    /** Retry the selected DVR event without closing the screen/surface. */
    fun retryDirectDvrPlayback() {
        val surface = dvrPlaybackSurface
        if (surface == null || !surface.isValid) {
            _state.value = _state.value.copy(dvrPlaybackStatus = "Esperando superficie de vídeo…")
            return
        }
        _state.value = _state.value.copy(dvrPlaybackStatus = "Recargando reproducción…")
        scheduleDvrPlaybackRestart(surface)
    }

    fun setDvrPlaybackSpeed(speed: Float) {
        val normalized = when {
            speed >= 3f -> 4f
            speed >= 1.5f -> 2f
            speed <= 0.75f -> 0.5f
            else -> 1f
        }
        _state.value = _state.value.copy(dvrPlaybackSpeed = normalized)
        sdPlaybackController?.setPlaybackSpeed(normalized)
    }

    /** Seek by restarting OPPlayBack at the exact clock time selected in the clip. */
    fun seekDvrPlayback(positionMs: Long) {
        val clip = _state.value.dvrSelectedClip ?: return
        val begin = parseTimelineDateTime(clip.beginTime) ?: return
        val duration = _state.value.dvrPlaybackDurationMs.coerceAtLeast(0L)
        val clamped = positionMs.coerceIn(0L, duration)
        val target = begin.plusNanos(clamped * 1_000_000L)
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

        _state.value = _state.value.copy(
            dvrSelectedTime = target,
            dvrPlaybackPositionMs = clamped,
            dvrPlaybackStatus = "Buscando ${clamped / 1000L} s…",
        )

        val surface = dvrPlaybackSurface
        if (surface != null && surface.isValid) {
            scheduleDvrPlaybackRestart(surface)
        }
    }

    fun stopDirectDvrPlayback(close: Boolean = true) {
        ++dvrPlaybackGeneration
        dvrPlaybackRestartJob?.cancel()
        dvrPlaybackRestartJob = null
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            dvrPlaybackSwitchMutex.withLock {
                stopDirectDvrPlaybackLockedInternal(clearSurface = close)
                _state.value = _state.value.copy(
                    dvrPlaybackOpen = if (close) false else _state.value.dvrPlaybackOpen,
                    dvrPlaybackStatus = if (close) null else "Detenido",
                )
            }
        }
    }

    private suspend fun stopDirectDvrPlaybackLockedInternal(clearSurface: Boolean) {
        val controller = sdPlaybackController
        sdPlaybackController = null
        sdPlaybackStateJob?.cancel()
        sdPlaybackStateJob = null
        withContext(Dispatchers.Default + NonCancellable) {
            runCatching { controller?.stop() }
        }
        if (clearSurface) dvrPlaybackSurface = null
    }

    /**
     * Background: prefer the camera's lightweight OPBreviaryPic JPEG.
     * If the firmware does not expose that command, fall back to a short video
     * prefix only for the missing thumbnail instead of downloading the full clip.
     */
    private fun prefetchThumbsForDay(day: String?) {
        if (day.isNullOrBlank()) return
        thumbPrefetchJob?.cancel()
        thumbPrefetchJob = viewModelScope.launch(Dispatchers.IO + com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            val cameraId = camera?.id ?: return@launch
            val pending = _state.value.recordings.orEmpty()
                .filter {
                    it.dayKey == day &&
                        it.thumbPath.isNullOrBlank()
                }
                .sortedByDescending { it.endTime.ifBlank { it.beginTime } }
                .take(8)
            for (clip in pending) {
                ensureActive()
                if (_state.value.downloadingClip != null || _state.value.dvrPlaybackOpen || _state.value.playBuffering) break
                runCatching { cacheThumbFor(clip, cameraId) }
            }
        }
    }

    private suspend fun cacheThumbFor(clip: RecordedFile, cameraId: String) {
        val app = getApplication<Application>()
        val thumb = recordingIndex.thumbFile(cameraId, clip.beginTime)
        if (thumb.exists() && thumb.length() > 0) {
            recordingIndex.put(
                DownloadedClipRecord(
                    cameraId = cameraId,
                    fileName = clip.fileName,
                    beginTime = clip.beginTime,
                    endTime = clip.endTime,
                    sizeText = clip.sizeText,
                    activityLabel = clip.activityLabel,
                    uri = clip.localUri.orEmpty(),
                    thumbPath = thumb.absolutePath,
                ),
            )
            patchClipThumb(clip, thumb.absolutePath)
            return
        }

        val localUri = clip.localUri
        if (!localUri.isNullOrBlank()) {
            if (ClipThumbnailExtractor.extractToFile(app, localUri, thumb)) {
                recordingIndex.put(
                    DownloadedClipRecord(
                        cameraId = cameraId,
                        fileName = clip.fileName,
                        beginTime = clip.beginTime,
                        endTime = clip.endTime,
                        sizeText = clip.sizeText,
                        activityLabel = clip.activityLabel,
                        uri = localUri,
                        thumbPath = thumb.absolutePath,
                    ),
                )
                patchClipThumb(clip, thumb.absolutePath)
            }
            return
        }

        // Remote SD clip: fetch only a short prefix, remux it to a tiny temporary
        // MP4, and extract its first decoded frame. V18 does this for both event
        // clips and old regular [R] clips so the list never has to fall back to a
        // generic camera icon. The queue is still capped to a few clips at a time.
        if (clip.fileName.isBlank()) return
        val ready = ensurePlaybackSession() ?: return
        sdDownloadMutex.withLock {
            kotlin.coroutines.coroutineContext.ensureActive()
            if (_state.value.downloadingClip != null || _state.value.dvrPlaybackOpen || _state.value.playBuffering) return
            if (_state.value.recordings.orEmpty().any {
                    it.fileName == clip.fileName && it.beginTime == clip.beginTime && !it.thumbPath.isNullOrBlank()
                }
            ) return

            // First ask the camera for its own small JPEG (OPBreviaryPic).
            // This is much cheaper than starting a video download just to decode frame 1.
            val quickJpeg = runCatching {
                DvripBreviaryThumbnailClient(ready.transport, ready.channel, ready.sessionId)
                    .fetch(camera?.channel ?: 0, clip.beginTime, clip.endTime)
            }.getOrNull()
            if (quickJpeg != null && quickJpeg.isNotEmpty()) {
                thumb.parentFile?.mkdirs()
                thumb.writeBytes(quickJpeg)
                recordingIndex.put(
                    DownloadedClipRecord(
                        cameraId = cameraId,
                        fileName = clip.fileName,
                        beginTime = clip.beginTime,
                        endTime = clip.endTime,
                        sizeText = clip.sizeText,
                        activityLabel = clip.activityLabel,
                        uri = "",
                        thumbPath = thumb.absolutePath,
                    ),
                )
                patchClipThumb(clip, thumb.absolutePath)
                return
            }

            // Firmware without OPBreviaryPic: retain the short-video-prefix fallback.
            val temp = File(app.cacheDir, "event_thumb_${System.currentTimeMillis()}.mp4")
            try {
                val exporter = RecordedClipExporter(ready.transport, ready.channel, ready.sessionId)
                exporter.exportThumbMp4(clip.fileName, clip.beginTime, clip.endTime, temp)
                val ok = ClipThumbnailExtractor.extractToFile(app, temp.absolutePath, thumb)
                if (ok) {
                    recordingIndex.put(
                        DownloadedClipRecord(
                            cameraId = cameraId,
                            fileName = clip.fileName,
                            beginTime = clip.beginTime,
                            endTime = clip.endTime,
                            sizeText = clip.sizeText,
                            activityLabel = clip.activityLabel,
                            uri = "",
                            thumbPath = thumb.absolutePath,
                        ),
                    )
                    patchClipThumb(clip, thumb.absolutePath)
                }
            } finally {
                runCatching { temp.delete() }
            }
        }
        return
    }

    /**
     * Display an on-demand thumbnail before the user downloads anything. The
     * camera's OPBreviaryPic (or frame fallback) is ONLY a preview of the event
     * recording; it is not claimed to be the camera's separate alarm JPEG.
     */
    fun openEventPhoto(clip: RecordedFile) {
        if (!clip.hasActivity) return
        photoEventJob?.cancel()
        val cached = clip.thumbPath?.takeIf { File(it).length() > 0L }
        _state.value = _state.value.copy(
            photoEventClip = clip,
            photoPreviewPath = cached,
            photoFullPath = null,
            photoSavedUri = null,
            photoResolution = null,
            photoBusy = cached == null,
            photoError = null,
        )
        if (cached != null) return
        val cameraId = camera?.id ?: return
        thumbPrefetchJob?.cancel()
        photoEventJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            if (_state.value.dvrPlaybackOpen || _state.value.playBuffering || _state.value.downloadingClip != null) {
                _state.value = _state.value.copy(
                    photoBusy = false,
                    photoError = "Cierra el reproductor o espera la descarga para cargar la vista previa.",
                )
                return@launch
            }
            runCatching { cacheThumbFor(clip, cameraId) }
                .onFailure {
                    if (_state.value.photoEventClip?.fileName == clip.fileName)
                        _state.value = _state.value.copy(photoError = it.message ?: "No se pudo cargar la foto previa.")
                }
            if (_state.value.photoEventClip?.fileName != clip.fileName) return@launch
            val cachedPath = recordingIndex.thumbFile(cameraId, clip.beginTime)
                .takeIf { it.exists() && it.length() > 0L }?.absolutePath
            _state.value = _state.value.copy(
                photoPreviewPath = cachedPath,
                photoBusy = false,
                photoError = if (cachedPath == null) "La cámara no ofreció miniatura; prueba preparar el fotograma del video principal." else null,
            )
        }
    }

    /**
     * Decode the original-resolution main-stream frame on demand, with no
     * upscaling. Use the already-saved video when possible. If remote, request
     * ONLY a short main-stream prefix to keep bandwidth/login churn low.
     * A separately saved *firmware* alarm JPEG is NOT accessible via this path.
     */
    fun prepareEventPhoto() {
        val clip = _state.value.photoEventClip ?: return
        if (_state.value.photoBusy || _state.value.downloadingClip != null) return
        photoEventJob?.cancel()
        thumbPrefetchJob?.cancel()
        _state.value = _state.value.copy(photoBusy = true, photoError = null)
        photoEventJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            val app = getApplication<Application>()
            val output = File(app.cacheDir, "event_photo_${(camera?.id.orEmpty() + clip.beginTime).hashCode()}.jpg")
            runCatching {
                if (clip.isDownloaded) {
                    val source = requireNotNull(clip.localUri)
                    withContext(Dispatchers.IO) {
                        require(com.voidnullvalue.icseelocal.video.EventFramePhotoStore.extractFrame(app, source, output)) {
                            "No se pudo extraer el fotograma del video guardado."
                        }
                    }
                } else {
                    // Opening a remote download and playback at once may stall DVRIP.
                    if (_state.value.dvrPlaybackOpen || _state.value.playBuffering) {
                        dvrPlaybackRestartJob?.cancel()
                        dvrPlaybackSwitchMutex.withLock { stopDirectDvrPlaybackLockedInternal(clearSurface = false) }
                        _state.value = _state.value.copy(dvrPlaybackOpen = false)
                    }
                    val ready = ensurePlaybackSession()
                        ?: error("Sin sesión DVRIP. Usa Diagnóstico antes de intentar otra conexión.")
                    withContext(Dispatchers.IO) {
                        sdDownloadMutex.withLock {
                            val shortVideo = File(app.cacheDir, "event_photo_${System.currentTimeMillis()}.mp4")
                            try {
                                RecordedClipExporter(ready.transport, ready.channel, ready.sessionId)
                                    .exportThumbMp4(clip.fileName, clip.beginTime, clip.endTime, shortVideo)
                                require(com.voidnullvalue.icseelocal.video.EventFramePhotoStore.extractFrame(app, shortVideo.absolutePath, output)) {
                                    "No fue posible extraer una imagen del fragmento principal. Descarga el video original primero."
                                }
                            } finally {
                                shortVideo.delete()
                            }
                        }
                    }
                }
                require(output.length() > 0) { "No se pudo generar el JPEG del fotograma." }
                val dimensions = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(output.absolutePath, dimensions)
                val w = dimensions.outWidth
                val h = dimensions.outHeight
                require(w > 0 && h > 0) { "Imagen de evento inválida." }
                val quality = if (maxOf(w, h) >= 1920 && minOf(w, h) >= 1080) "FHD real" else "No FHD"
                "$quality · ${w}×${h} (fotograma del video principal)"
            }.onSuccess { quality ->
                if (_state.value.photoEventClip?.beginTime == clip.beginTime) {
                    _state.value = _state.value.copy(
                        photoFullPath = output.absolutePath,
                        photoResolution = quality,
                        photoPreviewPath = output.absolutePath,
                        photoBusy = false,
                        photoError = null,
                    )
                }
            }.onFailure { exc ->
                if (_state.value.photoEventClip?.beginTime == clip.beginTime) {
                    _state.value = _state.value.copy(
                        photoBusy = false,
                        photoError = exc.message ?: "No se pudo preparar la imagen.",
                    )
                }
                output.delete()
            }
        }
    }

    /** Explicit save only; previews remain private app cache, not gallery files. */
    fun savePreparedEventPhoto() {
        val clip = _state.value.photoEventClip ?: return
        val path = _state.value.photoFullPath ?: return
        if (_state.value.photoBusy) return
        _state.value = _state.value.copy(photoBusy = true, photoError = null)
        photoEventJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            val result = withContext(Dispatchers.IO) {
                com.voidnullvalue.icseelocal.video.EventFramePhotoStore.saveJpeg(
                    getApplication(), File(path), camera?.displayName ?: "camara", clip.beginTime,
                )
            }
            result.onSuccess { uri ->
                _state.value = _state.value.copy(
                    photoBusy = false,
                    photoSavedUri = uri,
                    statusMessage = "Fotograma guardado en Fotografías: $uri",
                )
            }.onFailure {
                _state.value = _state.value.copy(
                    photoBusy = false,
                    photoError = it.message ?: "No se pudo guardar el fotograma.",
                )
            }
        }
    }

    fun closeEventPhoto() {
        photoEventJob?.cancel()
        photoEventJob = null
        _state.value = _state.value.copy(
            photoEventClip = null,
            photoPreviewPath = null,
            photoFullPath = null,
            photoSavedUri = null,
            photoBusy = false,
            photoError = null,
            photoResolution = null,
        )
    }

    private fun patchClipThumb(clip: RecordedFile, thumbPath: String) {
        val updated = _state.value.recordings?.map {
            if (it.fileName == clip.fileName && it.beginTime == clip.beginTime) it.copy(thumbPath = thumbPath)
            else it
        }
        _state.value = _state.value.copy(recordings = updated)
    }

    fun openLocalClip(clip: RecordedFile) {
        val uri = clip.localUri ?: return
        _state.value = _state.value.copy(
            playUri = uri,
            playBuffering = false,
            playProgressBytes = 0,
            playTitle = clip.beginTime,
            playError = null,
        )
    }

    /**
     * Opens a recording. Already-downloaded evidence uses the local Media3 player;
     * remote SD-card clips use direct OPPlayBack in the Live video surface so the
     * user does not wait for the complete file to download first.
     */
    fun playClip(clip: RecordedFile) {
        // Saved evidence is already local, so Media3 can open it immediately.
        if (clip.isDownloaded) {
            openLocalClip(clip)
            return
        }

        if (clip.fileName.isBlank()) {
            _state.value = _state.value.copy(
                playError = "La grabación no tiene un nombre de archivo"
            )
            return
        }

        // Remote clips use direct DVR streaming in the Live video area.
        // Evidence download remains a separate full-quality action.
        selectPlaybackTime(clip.beginTime)
    }

    fun clearPlayUri() {
        streamPlayJob?.cancel()
        streamPlayJob = null
        // Keep playCacheFile on disk until the next play clears the cache dir —
        // deleting here races ExoPlayer still releasing the previous MediaItem.
        playCacheFile = null
        _state.value = _state.value.copy(
            playUri = null,
            playBuffering = false,
            playProgressBytes = 0,
            playTitle = null,
            playError = null,
        )
    }

    /**
     * Stream/play all clips that overlap [date] between [startTime] and [endTime].
     * Queries matching clips then downloads+concatenates them into one playable MP4.
     *
     * @param date "yyyy-MM-dd"
     * @param startTime "HH:mm" (e.g. "08:30")
     * @param endTime "HH:mm" (e.g. "14:00")
     */
    fun playTimeRange(date: String, startTime: String, endTime: String) {
        val begin = "$date $startTime:00"
        val end = "$date $endTime:59"
        if (_state.value.downloadingClip != null) {
            _state.value = _state.value.copy(playError = "Espera a que termine la descarga.")
            return
        }
        thumbPrefetchJob?.cancel()
        streamPlayJob?.cancel()
        playCacheFile = null
        _state.value = _state.value.copy(
            playUri = null,
            playBuffering = true,
            playProgressBytes = 0,
            playTitle = "$date $startTime–$endTime",
            playError = null,
        )
        streamPlayJob = viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            try {
                dvrPlaybackRestartJob?.cancel()
                dvrPlaybackRestartJob = null
                dvrPlaybackSwitchMutex.withLock {
                    stopDirectDvrPlaybackLockedInternal(clearSurface = false)
                }
                val ready = ensurePlaybackSession()
                if (ready == null) {
                    _state.value = _state.value.copy(playBuffering = false, playError = "No se pudo conectar con la cámara.")
                    return@launch
                }
                val sid = ready.sessionId
                val ch = camera?.channel ?: 0
                val clips = queryTimeRange(ready.transport, ready.channel, sid, ch, begin, end)
                if (clips.isEmpty()) {
                    _state.value = _state.value.copy(playBuffering = false, playError = "No hay grabaciones entre $startTime y $endTime del $date.")
                    return@launch
                }
                val finalFile = withContext(Dispatchers.IO) {
                    sdDownloadMutex.withLock {
                        val app = getApplication<Application>()
                        val cache = File(app.cacheDir, "range_stream").also { it.mkdirs() }
                        cache.listFiles()?.forEach { runCatching { it.delete() } }
                        val exporter = RecordedClipExporter(ready.transport, ready.channel, ready.sessionId)
                        downloadAndConcatClips(exporter, clips, cache, begin, end) { bytes ->
                            _state.value = _state.value.copy(playProgressBytes = bytes)
                        }
                    }
                }
                playCacheFile = finalFile
                _state.value = _state.value.copy(
                    playUri = android.net.Uri.fromFile(finalFile).toString(),
                    playBuffering = false,
                    playError = null,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(playBuffering = false, playError = e.message ?: "Falló la reproducción")
            }
        }
    }

    /**
     * Download all clips overlapping [date] between [startTime] and [endTime]
     * into the device gallery as a single MP4.
     */
    fun downloadTimeRange(date: String, startTime: String, endTime: String) {
        val begin = "$date $startTime:00"
        val end = "$date $endTime:59"
        if (_state.value.downloadingClip != null || _state.value.playBuffering) {
            _state.value = _state.value.copy(errorMessage = "Hay otra operación en curso.")
            return
        }
        val cameraId = camera?.id ?: return
        thumbPrefetchJob?.cancel()
        streamPlayJob?.cancel()
        _state.value = _state.value.copy(
            downloadingClip = "range", downloadProgressBytes = 0,
            errorMessage = null, statusMessage = null, savedVideoUri = null, savedVideoLabel = null,
        )
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            try {
                dvrPlaybackRestartJob?.cancel()
                dvrPlaybackRestartJob = null
                dvrPlaybackSwitchMutex.withLock {
                    stopDirectDvrPlaybackLockedInternal(clearSurface = false)
                }
                val ready = ensurePlaybackSession()
                if (ready == null) {
                    _state.value = _state.value.copy(downloadingClip = null, errorMessage = "No se pudo conectar con la cámara.")
                    return@launch
                }
                val sid = ready.sessionId
                val ch = camera?.channel ?: 0
                val clips = queryTimeRange(ready.transport, ready.channel, sid, ch, begin, end)
                if (clips.isEmpty()) {
                    _state.value = _state.value.copy(downloadingClip = null, errorMessage = "No hay grabaciones en ese intervalo.")
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    sdDownloadMutex.withLock {
                        val app = getApplication<Application>()
                        val cache = File(app.cacheDir, "range_download").also { it.mkdirs() }
                        cache.listFiles()?.forEach { runCatching { it.delete() } }
                        val exporter = RecordedClipExporter(ready.transport, ready.channel, ready.sessionId)
                        val mp4 = downloadAndConcatClips(exporter, clips, cache, begin, end) { bytes ->
                            _state.value = _state.value.copy(downloadProgressBytes = bytes)
                        }
                        val name = "icsee_${date.replace("-", "")}_${startTime.replace(":", "")}-${endTime.replace(":", "")}.mp4"
                        val saved = RecordedVideoStore.save(getApplication(), mp4, name)
                        runCatching { mp4.delete() }
                        saved
                    }
                }
                when (result) {
                    is SavedVideo.Success -> _state.value = _state.value.copy(
                        savedVideoUri = result.uri, savedVideoLabel = result.label,
                        statusMessage = buildString {
                            append("Evidencia original guardada: ${date} ${startTime}–${endTime}")
                            probeSavedVideoQuality(result.uri)?.let { append(" · $it") }
                        },
                    )
                    is SavedVideo.Failure -> _state.value = _state.value.copy(errorMessage = result.reason)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(errorMessage = e.message ?: "La descarga falló")
            }
            _state.value = _state.value.copy(downloadingClip = null)
        }
    }

    private suspend fun queryTimeRange(
        transport: DvripTransport,
        channel: DvripCommandChannel,
        sid: UInt,
        ch: Int,
        begin: String,
        end: String,
    ): List<RecordedFile> {
        val date = begin.substringBefore(' ')
        val (h264, _) = queryDayPaged(transport, channel, sid, ch, date, type = "h264")
        val clips = h264.ifEmpty {
            val (h265, _) = queryDayPaged(transport, channel, sid, ch, date, type = "h265")
            h265
        }
        return clips.filter { clip ->
            clip.endTime >= begin && clip.beginTime <= end
        }.sortedBy { it.beginTime }
    }

    private suspend fun downloadAndConcatClips(
        exporter: RecordedClipExporter,
        clips: List<RecordedFile>,
        cacheDir: File,
        rangeBegin: String,
        rangeEnd: String,
        onProgress: (Long) -> Unit,
    ): File {
        var totalBytes = 0L
        val partFiles = ArrayList<File>()
        for (clip in clips) {
            val part = File(cacheDir, "part_${partFiles.size}.mp4")
            exporter.exportToMp4(clip.fileName, clip.beginTime, clip.endTime, part) { bytes ->
                onProgress(totalBytes + bytes)
            }
            totalBytes += part.length()
            onProgress(totalBytes)
            partFiles += part
        }
        if (partFiles.size == 1) return partFiles.first()
        val concat = File(cacheDir, "range_${System.currentTimeMillis()}.mp4")
        concatMp4Files(partFiles, concat)
        partFiles.forEach { runCatching { it.delete() } }
        return concat
    }

    private fun concatMp4Files(inputs: List<File>, output: File) {
        // Simple append: since all clips share codec config, we re-mux all samples
        // with adjusted timestamps. This works because all clips are from the same
        // camera with identical codec settings.
        val reader = android.media.MediaExtractor()
        val muxer = android.media.MediaMuxer(output.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            // Use the first file to set up tracks
            reader.setDataSource(inputs.first().absolutePath)
            val trackMap = IntArray(reader.trackCount)
            for (i in 0 until reader.trackCount) {
                trackMap[i] = muxer.addTrack(reader.getTrackFormat(i))
            }
            muxer.start()
            reader.release()

            var timeOffsetUs = 0L
            val buf = java.nio.ByteBuffer.allocate(2 * 1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()

            for (file in inputs) {
                val ext = android.media.MediaExtractor()
                ext.setDataSource(file.absolutePath)
                var maxPtsUs = 0L
                for (t in 0 until ext.trackCount) {
                    ext.selectTrack(t)
                }
                while (true) {
                    val size = ext.readSampleData(buf, 0)
                    if (size < 0) break
                    val trackIdx = ext.sampleTrackIndex
                    val pts = ext.sampleTime + timeOffsetUs
                    if (pts > maxPtsUs) maxPtsUs = pts
                    info.set(0, size, pts, extractorSampleFlagsToCodecFlags(ext.sampleFlags))
                    muxer.writeSampleData(trackMap[trackIdx], buf, info)
                    ext.advance()
                }
                ext.release()
                timeOffsetUs = maxPtsUs + 33_333 // ~1 frame gap
            }
            muxer.stop()
        } finally {
            runCatching { muxer.release() }
        }
    }

    /**
     * MediaExtractor sample flags and MediaCodec buffer flags are different namespaces
     * (e.g. SAMPLE_FLAG_PARTIAL_FRAME=4 vs BUFFER_FLAG_END_OF_STREAM=4).
     */
    private fun extractorSampleFlagsToCodecFlags(sampleFlags: Int): Int {
        var codecFlags = 0
        if (sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
            codecFlags = codecFlags or android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
            codecFlags = codecFlags or android.media.MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
    }

    /**
     * Downloads [clip] off the SD card into the device Movies collection.
     * Does not open the player — use [playClip] for that.
     */
    fun downloadClip(clip: RecordedFile) {
        if (clip.isDownloaded) {
            _state.value = _state.value.copy(statusMessage = "Ya está guardado en este dispositivo")
            return
        }
        if (clip.fileName.isBlank()) return
        val cameraId = camera?.id ?: return
        if (_state.value.playBuffering) {
            _state.value = _state.value.copy(errorMessage = "Detén la reproducción antes de descargar.")
            return
        }
        thumbPrefetchJob?.cancel()
        streamPlayJob?.cancel()
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(
                downloadingClip = clip.fileName, downloadProgressBytes = 0,
                errorMessage = null, statusMessage = null, savedVideoUri = null, savedVideoLabel = null,
            )
            dvrPlaybackRestartJob?.cancel()
            dvrPlaybackRestartJob = null
            dvrPlaybackSwitchMutex.withLock {
                stopDirectDvrPlaybackLockedInternal(clearSurface = false)
            }
            val ready = ensurePlaybackSession()
            if (ready == null) {
                _state.value = _state.value.copy(
                    downloadingClip = null,
                    errorMessage = "No se pudo conectar con la cámara. Revisa el wifi y pulsa Reconectar.",
                )
                return@launch
            }
            runCatching {
                withContext(Dispatchers.IO) {
                    sdDownloadMutex.withLock {
                        val app = getApplication<Application>()
                        val exporter = RecordedClipExporter(ready.transport, ready.channel, ready.sessionId)
                        val temp = File(app.cacheDir, "recording_${System.currentTimeMillis()}.mp4")
                        exporter.exportToMp4(clip.fileName, clip.beginTime, clip.endTime, temp) { bytes ->
                            _state.value = _state.value.copy(downloadProgressBytes = bytes)
                        }
                        val name = "icsee_${clip.beginTime.replace(Regex("[^0-9]"), "")}.mp4"
                        val saved = RecordedVideoStore.save(app, temp, name)
                        runCatching { temp.delete() }
                        if (saved is SavedVideo.Success) {
                            val thumb = recordingIndex.thumbFile(cameraId, clip.beginTime)
                            val ok = ClipThumbnailExtractor.extractToFile(app, saved.uri, thumb)
                            recordingIndex.put(
                                DownloadedClipRecord(
                                    cameraId = cameraId,
                                    fileName = clip.fileName,
                                    beginTime = clip.beginTime,
                                    endTime = clip.endTime,
                                    sizeText = clip.sizeText,
                                    activityLabel = clip.activityLabel,
                                    uri = saved.uri,
                                    thumbPath = if (ok) thumb.absolutePath else null,
                                ),
                            )
                            Triple(saved, if (ok) thumb.absolutePath else null, saved.uri)
                        } else {
                            Triple(saved, null, null)
                        }
                    }
                }
            }.onSuccess { (saved, thumbPath, uri) ->
                when (saved) {
                    is SavedVideo.Success -> {
                        val updated = _state.value.recordings?.map {
                            if (it.fileName == clip.fileName && it.beginTime == clip.beginTime) {
                                it.copy(localUri = uri, thumbPath = thumbPath ?: it.thumbPath)
                            } else it
                        }
                        _state.value = _state.value.copy(
                            recordings = updated,
                            savedVideoUri = saved.uri,
                            savedVideoLabel = saved.label,
                            statusMessage = buildString {
                                append("Evidencia original guardada en ${saved.label}")
                                probeSavedVideoQuality(saved.uri)?.let { append(" · $it") }
                            },
                        )
                    }
                    is SavedVideo.Failure -> _state.value = _state.value.copy(errorMessage = saved.reason)
                }
            }.onFailure {
                _state.value = _state.value.copy(errorMessage = it.message ?: "La descarga falló")
            }
            _state.value = _state.value.copy(downloadingClip = null)
            prefetchThumbsForDay(_state.value.selectedRecordingDay)
        }
    }

    private fun probeSavedVideoQuality(uri: String): String? {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(getApplication<Application>(), android.net.Uri.parse(uri))
            val width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (width == null || height == null || width <= 0 || height <= 0) return null
            val longSide = maxOf(width, height)
            val shortSide = minOf(width, height)
            if (longSide >= 1920 && shortSide >= 1080) "FHD real ${width}×${height} · stream principal"
            else "${width}×${height} · stream principal"
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun clearSavedVideo() {
        _state.value = _state.value.copy(savedVideoUri = null, savedVideoLabel = null, statusMessage = null)
    }

    /**
     * Reads the camera's account list (`GetAllUser`, msg 1472) so we can see whether
     * the login we're using is the transient blank-password `admin` "factory test
     * account" versus a real per-device account (random name, memo "admin 's
     * account"). This is a diagnostic for the "the factory account idles out after
     * provisioning, which is why login dies after a while" theory -- see [DeviceAccount].
     */
    fun loadAccounts() {
        val manager = sessionManager ?: return
        val transport = manager.controlTransport ?: return
        val channel = manager.commandChannel ?: return
        val sid = (manager.state.value as? ConnectionState.Authenticated)?.sessionId ?: return
        viewModelScope.launch(com.voidnullvalue.icseelocal.ui.common.DvripIoGuard) {
            _state.value = _state.value.copy(accountsQuerying = true, errorMessage = null)
            runCatching {
                val sidHex = "0x%08x".format(sid.toLong())
                val text = sendAndAwait(
                    transport, channel,
                    DvripMessageIds.USER_GET_ALL, DvripMessageIds.USER_GET_ALL_RESPONSE,
                    buildJsonObject { put("Name", "GetAllUser"); put("SessionID", sidHex) }.toString(),
                )
                _state.value = _state.value.copy(accounts = text?.let { parseAccounts(it) } ?: emptyList())
            }.onFailure { _state.value = _state.value.copy(errorMessage = it.message ?: "No se pudieron consultar las cuentas", accounts = emptyList()) }
            _state.value = _state.value.copy(accountsQuerying = false)
        }
    }

    private fun parseAccounts(responseText: String): List<DeviceAccount> = parseDeviceAccounts(responseText)

    suspend fun getConfigMetadata(configName: String) = configChannel?.getCachedMetadata(configName)

    override fun onCleared() {
        thumbPrefetchJob?.cancel()
        streamPlayJob?.cancel()
        dvrPlaybackRestartJob?.cancel()
        sdPlaybackStateJob?.cancel()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        releaseSession()
    }
}

/** "0,5x" (cámara lenta), "1x", "2x", "4x" — shared by Grabaciones and Calendario. */
internal fun dvrSpeedLabel(speed: Float): String =
    if (speed < 1f) "0,5x" else "${speed.toInt()}x"

/** Ligero chosen by the user for SD playback is kept for new clips this long, then Full HD again. */
private const val DVR_LIGERO_KEEP_MS = 180_000L

/** Frames Ligero must render before the automatic switch to Full HD (~4-5 s of video;
 *  on the test camera an earlier switch got no FHD video, a later one worked). */
private const val DVR_AUTO_FHD_MIN_FRAMES = 100L
