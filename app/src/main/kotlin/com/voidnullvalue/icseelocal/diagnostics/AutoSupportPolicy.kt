package com.voidnullvalue.icseelocal.diagnostics

/**
 * The recovery policy is pure and testable: TCP probes NEVER authenticate.
 * A failed video connection may be refreshed independently of DVRIP control.
 * A control login is strictly a last resort with rate budget remaining.
 */
internal object AutoSupportPolicy {
    enum class Action { NONE, REFRESH_RTSP, RECONNECT_CONTROL }

    data class Situation(
        val rtspPortOpen: Boolean,
        val dvripPortOpen: Boolean,
        val controlAuthenticated: Boolean,
        val controlConnecting: Boolean,
        val videoLive: Boolean,
        val dvrPlaybackActive: Boolean,
        val authFailureOrLock: Boolean,
        val automaticReconnectPending: Boolean,
        val recentAutoLogin: Boolean,
        val loginAttemptsUsed: Int,
        val loginLimit: Int,
        val loginWaitMs: Long,
    )

    fun choose(s: Situation): Action {
        if (s.dvrPlaybackActive) return Action.NONE
        // Never disturb an already healthy image and authenticated controller.
        if (s.videoLive && s.controlAuthenticated) return Action.NONE
        // The live image does not need a fresh login: fix only broken RTSP.
        if (s.controlAuthenticated) {
            return if (!s.videoLive && s.rtspPortOpen) Action.REFRESH_RTSP else Action.NONE
        }
        // Cannot safely fix the DVRIP session when offline, authenticating or locked.
        if (s.dvripPortOpen && !s.controlConnecting && !s.authFailureOrLock &&
            !s.automaticReconnectPending && !s.recentAutoLogin &&
            s.loginWaitMs <= 0L && s.loginAttemptsUsed <= s.loginLimit - 3
        ) return Action.RECONNECT_CONTROL
        // RTSP can be restored without touching the control session or login counter.
        return if (!s.videoLive && s.rtspPortOpen) Action.REFRESH_RTSP else Action.NONE
    }
}
