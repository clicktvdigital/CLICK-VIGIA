package com.voidnullvalue.icseelocal.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoSupportPolicyTest {
    private fun situation(vararg changes: Pair<String, Any>) : AutoSupportPolicy.Situation {
        val v = changes.toMap()
        fun b(k: String) = v[k] as? Boolean ?: false
        return AutoSupportPolicy.Situation(
            rtspPortOpen = b("rtsp"), dvripPortOpen = b("dvrip"),
            controlAuthenticated = b("authenticated"), controlConnecting = b("connecting"),
            videoLive = b("video"), dvrPlaybackActive = b("playback"),
            authFailureOrLock = b("locked"), automaticReconnectPending = b("pending"),
            recentAutoLogin = b("recent"), loginAttemptsUsed = v["used"] as? Int ?: 0,
            loginLimit = 8, loginWaitMs = v["wait"] as? Long ?: 0L,
        )
    }
    @Test fun healthyPathIsNotInterrupted() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("rtsp" to true, "dvrip" to true,
            "authenticated" to true, "video" to true)))

    @Test fun brokenVideoRefreshesWithoutControlLogin() = assertEquals(
        AutoSupportPolicy.Action.REFRESH_RTSP,
        AutoSupportPolicy.choose(situation("rtsp" to true, "authenticated" to true)))

    @Test fun controlIsRecoveredOnlyWhenPortAndBudgetAllow() = assertEquals(
        AutoSupportPolicy.Action.RECONNECT_CONTROL,
        AutoSupportPolicy.choose(situation("dvrip" to true, "rtsp" to true, "used" to 2)))

    @Test fun lockedAccountNeverRetries() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("dvrip" to true, "locked" to true)))

    @Test fun pendingAutoReconnectNeverDuplicatesLogin() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("dvrip" to true, "pending" to true)))

    @Test fun rateBudgetLowStopsNewLogin() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("dvrip" to true, "used" to 7)))

    @Test fun playbackIsNeverInterrupted() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("dvrip" to true, "rtsp" to true, "playback" to true)))

    @Test fun recentLoginNeverRepeats() = assertEquals(
        AutoSupportPolicy.Action.NONE,
        AutoSupportPolicy.choose(situation("dvrip" to true, "recent" to true)))

    @Test fun onlyRtspUpCanRefreshWithoutLogin() = assertEquals(
        AutoSupportPolicy.Action.REFRESH_RTSP,
        AutoSupportPolicy.choose(situation("rtsp" to true, "locked" to true)))
}
