package com.voidnullvalue.icseelocal.session

import com.voidnullvalue.icseelocal.diagnostics.BoundedHistory
import com.voidnullvalue.icseelocal.diagnostics.CommandHistoryEntry
import com.voidnullvalue.icseelocal.dvrip.DvripTransport
import com.voidnullvalue.icseelocal.model.ConnectionState
import com.voidnullvalue.icseelocal.model.ConnectionStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns the connection lifecycle for one camera: state machine transitions,
 * keepalive and a bounded reconnect after an unexpected link drop.
 *
 * Reconnect is intentionally conservative: only a session that was already
 * authenticated is retried, at 2 s / 5 s / 10 s, and every login still passes
 * through [LoginRateLimiter]. Manual disconnect never reconnects in the
 * background.
 */
class CameraSessionManager(
    private val host: String,
    private val port: Int,
    private val loginNegotiator: LoginNegotiator = DvripLoginNegotiator(),
    // Shared, per-camera login budget. Defaults to a private one for standalone use
    // (tests, a manager built directly), but CameraSessionRegistry injects a single
    // instance shared across every manager it builds for the same camera so the
    // Ret:205 rate ceiling survives this manager being torn down and rebuilt.
    private val loginRateLimiter: LoginRateLimiter = LoginRateLimiter(),
    val clockCoordinator: CameraClockCoordinator = CameraClockCoordinator(),
) {
    private val ownerJob = SupervisorJob()
    private val scope = CoroutineScope(ownerJob + Dispatchers.IO)

    /**
     * One monotonic sequence counter for the whole session, shared with every
     * connection that reuses this session (video/talk). DVRIP correlates a
     * media/talk claim to the session by a sequence that continues the
     * session's own progression; a secondary connection using its own counter
     * from 0 gets Ret:100 but no stream. See [DvripTransport]'s `sequence`.
     */
    val sessionSequence = java.util.concurrent.atomic.AtomicLong(0)

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val history = BoundedHistory()
    val commandHistory get() = history.snapshot()

    private var transport: DvripTransport? = null
    private var keepalive: KeepaliveTask? = null
    private var connectJob: Job? = null
    private var reconnectJob: Job? = null
    private var clockCheckJob: Job? = null
    private var lastCredentials: CameraCredentials? = null

    /** Read-only access to the control connection's transport for diagnostics (byte counters, last message id, etc). */
    val controlTransport: DvripTransport? get() = transport

    /** The authenticated control connection's command channel -- null until [ConnectionState.Authenticated]. PTZ (and any other control-channel command) reuses this rather than opening a new connection. */
    var commandChannel: DvripCommandChannel? = null
        private set

    private fun transition(to: ConnectionState) {
        val from = _state.value
        check(ConnectionStateMachine.canTransition(from, to)) {
            "illegal state transition ${from.label} -> ${to.label}"
        }
        _state.value = to
    }

    /** Manual connect / reconnect entry point. */
    fun connect(credentials: CameraCredentials) {
        // Manual action always wins over a pending automatic retry.
        resetSession(clearCredentials = false)
        lastCredentials = credentials
        connectJob = scope.launch { attemptConnect(credentials) }
    }

    fun disconnect() {
        resetSession(clearCredentials = true)
    }

    private fun resetSession(clearCredentials: Boolean) {
        clockCheckJob?.cancel()
        clockCheckJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        connectJob?.cancel()
        connectJob = null
        keepalive?.stop()
        keepalive = null
        transport?.close()
        transport = null
        commandChannel = null
        if (clearCredentials) lastCredentials = null
        if (ConnectionStateMachine.canTransition(_state.value, ConnectionState.Disconnected)) {
            _state.value = ConnectionState.Disconnected
        }
    }

    private suspend fun attemptConnect(credentials: CameraCredentials) {
        transition(ConnectionState.Connecting)
        if (!loginRateLimiter.tryAcquire()) {
            val waitMs = loginRateLimiter.millisUntilAvailable().coerceAtLeast(1_000L)
            val seconds = ((waitMs + 999L) / 1_000L).coerceAtLeast(1L)
            val friendlyWait = if (seconds >= 60L) {
                val minutes = (seconds + 59L) / 60L
                "$minutes min"
            } else {
                "$seconds s"
            }
            transition(
                ConnectionState.Failed(
                    "Pausa de seguridad: se alcanzó el límite de intentos de acceso. " +
                        "Reconexión automática en $friendlyWait; no hace falta pulsar varias veces.",
                ),
            )

            // V18: the old Reconnect button could never succeed while our own
            // rolling-window limiter was full. Keep one cancellable delayed retry
            // inside the same connect job. Pressing Reconnect again merely cancels
            // and reschedules this one wait; it never hammers the camera.
            delay(waitMs + 250L)
            if (lastCredentials != credentials || _state.value !is ConnectionState.Failed) return
            _state.value = ConnectionState.Disconnected
            attemptConnect(credentials)
            return
        }
        // Each attemptConnect establishes a *new* DVRIP session (new login, new
        // SessionID from the camera). Its sequence must therefore start at 0 --
        // the value the very first login is live-confirmed to be accepted at
        // (Ret:100). sessionSequence is shared with (and continued by) the
        // video/talk connections, so it climbs for the whole life of this
        // manager as keepalives and commands consume it; if we DIDN'T reset it
        // here, a reconnect after some uptime would send its login frame with a
        // large, stale sequence continuing the dead session's counter, and the
        // camera rejects a session-0 login that doesn't begin at 0 with Ret:203.
        // That is exactly the "works right after provisioning, then goes Ret:203
        // x minutes later" symptom -- the longer the session ran (more keepalives
        // = higher counter) before the reconnect, the more wrong the login's
        // sequence. Reset to 0 so every reconnect's login matches the confirmed
        // first-login frame; video/talk (rebuilt on Authenticated) then continue
        // from wherever the counter has advanced to by then.
        sessionSequence.set(0)
        val t = DvripTransport(host, port, sequence = sessionSequence)
        try {
            t.connect()
            transport = t
            transition(ConnectionState.NegotiatingCrypto)
            // negotiate() performs both crypto negotiation and credential submission in one
            // call today (see DvripLoginNegotiator); there is no intermediate progress signal
            // to distinguish the two phases yet, so Authenticating covers the whole call.
            transition(ConnectionState.Authenticating)
            val session = loginNegotiator.negotiate(t, credentials)
            val channel = DvripCommandChannel(t, session.sessionId, session.crypto)
            commandChannel = channel
            keepalive = KeepaliveTask(
                channel = channel,
                aliveIntervalSeconds = session.aliveIntervalSeconds,
                sessionIdHex = "0x%08X".format(session.sessionId.toLong()),
                // A dropped keepalive means the link is gone. Do NOT relogin -- tear
                // down and report it, and let the user reconnect on purpose. See the
                // class doc on why auto-reconnect was removed.
                onFailure = { onConnectionLost("falló la comprobación de enlace") },
            ).also { it.start(scope) }
            // Authenticated is an externally-observable StateFlow value. Publish
            // it only after the resources its contract promises are initialized;
            // collectors otherwise race this coroutine and can observe null
            // controlTransport/commandChannel values.
            transition(ConnectionState.Authenticated(session.sessionId, session.aliveIntervalSeconds))
            // Check time on this authenticated socket; no new login and no background service.
            clockCheckJob?.cancel()
            clockCheckJob = scope.launch {
                delay(2_500L) // Allow the screen's initial system info requests to settle.
                while (transport === t && t.isConnected) {
                    runCatching { clockCoordinator.sync(t, channel, session.sessionId, manual = false) }
                    delay(CameraClockCoordinator.ACTIVE_CHECK_INTERVAL_MS)
                }
            }
        } catch (e: Exception) {
            t.close()
            transport = null
            history.add(
                CommandHistoryEntry(
                    System.currentTimeMillis(),
                    CommandHistoryEntry.Direction.RECEIVED,
                    0,
                    "falló la conexión: ${e.message}",
                ),
            )
            val authRejection = e as? LoginNegotiationBlockedException
            if (authRejection?.isAuthRejection == true) {
                transition(ConnectionState.Failed(authFailureReason(authRejection)))
            } else {
                transition(ConnectionState.Failed(e.message ?: e.toString()))
            }
        }
    }

    /** Unexpected control-link drop: close the dead socket and retry conservatively. */
    private fun onConnectionLost(reason: String) {
        clockCheckJob?.cancel()
        clockCheckJob = null
        keepalive?.stop()
        keepalive = null
        transport?.close()
        transport = null
        commandChannel = null
        val failed = ConnectionState.Failed("Se perdió la conexión con la cámara ($reason). Reconectando…")
        if (ConnectionStateMachine.canTransition(_state.value, failed)) {
            _state.value = failed
        }
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        val credentials = lastCredentials ?: return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            for (waitMs in RECONNECT_DELAYS_MS) {
                delay(waitMs)
                if (_state.value !is ConnectionState.Failed) return@launch
                attemptConnect(credentials)
                if (_state.value is ConnectionState.Authenticated) return@launch

                val reason = (_state.value as? ConnectionState.Failed)?.reason.orEmpty()
                // Do not keep retrying authentication failures or a safety-limit pause.
                if (reason.contains("Ret:205", ignoreCase = true) ||
                    reason.contains("credenciales", ignoreCase = true) ||
                    reason.contains("Pausa de seguridad", ignoreCase = true)
                ) return@launch
            }
        }
    }

    private fun authFailureReason(e: LoginNegotiationBlockedException): String =
        if (e.isAccountLocked) {
            "La cámara bloqueó temporalmente el acceso (Ret:205). Espera unos minutos " +
                "antes de volver a intentarlo; si persiste, reinicia la cámara y conecta una sola vez."
        } else {
            "La cámara rechazó las credenciales (Ret:${e.ret}). Revisa el usuario y la contraseña."
        }

    /** Releases everything; this manager instance must not be reused after calling shutdown(). */
    fun shutdown() {
        disconnect()
        ownerJob.cancel()
    }

    companion object {
        private val RECONNECT_DELAYS_MS = longArrayOf(2_000L, 5_000L, 10_000L)
    }
}
