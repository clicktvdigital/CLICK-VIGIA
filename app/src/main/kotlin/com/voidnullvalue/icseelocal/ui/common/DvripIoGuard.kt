package com.voidnullvalue.icseelocal.ui.common

import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * A camera that drops the DVRIP socket (Wi-Fi repeater hiccup, reboot, sleep) makes
 * the next command throw IOException("transport closed") inside a ViewModel
 * coroutine — previously an app crash. Lost connections are expected on a home LAN:
 * log them and let the session/reconnect logic recover. Any OTHER exception keeps
 * the default behaviour (crash report), so real bugs are not hidden.
 */
val DvripIoGuard = CoroutineExceptionHandler { _, error ->
    if (error is java.io.IOException) {
        Log.w("CLICK_VIGIA", "Camera connection lost during a command: ${error.message}")
    } else {
        val thread = Thread.currentThread()
        Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(thread, error) ?: throw error
    }
}
