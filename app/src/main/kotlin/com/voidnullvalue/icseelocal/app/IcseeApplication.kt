package com.voidnullvalue.icseelocal.app

import android.app.Application
import com.voidnullvalue.icseelocal.ptz.PtzSettings
import com.voidnullvalue.icseelocal.session.CameraSessionRegistry
import com.voidnullvalue.icseelocal.session.LoginRateLimiter
import com.voidnullvalue.icseelocal.session.CameraSessionManager
import com.voidnullvalue.icseelocal.session.CameraClockCoordinator
import java.security.MessageDigest

class IcseeApplication : Application() {
    /**
     * The single, app-wide owner of DVRIP control sessions. Lives here (not in any
     * ViewModel) precisely so one session per camera is shared across every
     * Activity-scoped screen family, and its login-rate ceiling can't be reset by a
     * screen coming or going. See [CameraSessionRegistry].
     */
    val sessionRegistry: CameraSessionRegistry by lazy {
        // Persist only numeric attempt timestamps, never passwords or session IDs.
        // This prevents Android process recreation from resetting the app-side
        // limiter and unintentionally flooding a camera with fresh logins.
        val prefs = getSharedPreferences("camera_login_budget_v20", MODE_PRIVATE)
        val clockPrefs = getSharedPreferences("camera_clock_v20", MODE_PRIVATE)
        fun keyFor(cameraKey: String): String = MessageDigest.getInstance("SHA-256")
            .digest(cameraKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        CameraSessionRegistry(
            managerFactory = { host, port, limiter ->
                val key = keyFor("$host:$port")
                CameraSessionManager(host, port, loginRateLimiter = limiter,
                    clockCoordinator = CameraClockCoordinator(
                        getLastAutoAttempt = { clockPrefs.getLong(key, 0L) },
                        saveLastAutoAttempt = { value -> clockPrefs.edit().putLong(key, value).commit() },
                    ))
            },
            limiterFactory = { cameraKey ->
            val key = keyFor(cameraKey)
            val original = prefs.getString(key, "").orEmpty()
                .split(',').mapNotNull { it.toLongOrNull() }
            LoginRateLimiter(
                initialAttempts = original,
                onHistoryChanged = { items ->
                    // Synchronous commit: store the budget BEFORE opening a new
                    // control login; app termination must not forget the attempt.
                    prefs.edit().putString(key, items.joinToString(",")).commit()
                },
            )
        },
        )
    }

    override fun onCreate() {
        super.onCreate()
        PtzSettings.initialize(this)
    }
}
