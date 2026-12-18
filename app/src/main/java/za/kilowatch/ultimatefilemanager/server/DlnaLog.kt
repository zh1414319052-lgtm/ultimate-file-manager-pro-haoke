package za.kilowatch.ultimatefilemanager.server

import android.util.Log
import za.kilowatch.ultimatefilemanager.BuildConfig

/**
 * Lightweight logging helper for the DLNA server and SSDP modules (parallel to GoRoLog).
 * Added because upstream tag v2.3.3 omits DlnaLog.kt from the public repository.
 * Debug/info logs are gated on [BuildConfig.DEBUG] and all calls are guarded so plain-JVM
 * unit tests never fail on unmocked android.util.Log stubs.
 */
object DlnaLog {
    private val isDebug: Boolean by lazy {
        try {
            BuildConfig.DEBUG
        } catch (_: Throwable) {
            false
        }
    }

    fun d(tag: String, message: String, throwable: Throwable? = null) {
        if (!isDebug) return
        try {
            if (throwable != null) Log.d(tag, message, throwable) else Log.d(tag, message)
        } catch (_: Throwable) {}
    }

    fun i(tag: String, message: String, throwable: Throwable? = null) {
        if (!isDebug) return
        try {
            if (throwable != null) Log.i(tag, message, throwable) else Log.i(tag, message)
        } catch (_: Throwable) {}
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) Log.w(tag, message, throwable) else Log.w(tag, message)
        } catch (_: Throwable) {}
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) Log.e(tag, message, throwable) else Log.e(tag, message)
        } catch (_: Throwable) {}
    }
}
