package com.beworkall.medialocker.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Debug
import android.provider.Settings
import java.io.File

enum class Tamper(val label: String, val detail: String) {
    ADB_ENABLED(
        "USB debugging is on",
        "A connected computer can talk to this device. Your files stay encrypted, but turn it off in Developer options when you are not using it."
    ),
    DEVELOPER_MODE(
        "Developer options are on",
        "Not dangerous by itself. Worth switching off on a phone you carry."
    ),
    DEBUGGER_ATTACHED(
        "A debugger is attached",
        "The vault will not open while a process is inspecting this app's memory."
    ),
    ROOTED(
        "This device looks rooted",
        "Root lets other apps read this app's private folder. Containers are still encrypted, but a rooted phone is a weaker place to keep secrets."
    ),
    EMULATOR(
        "Running on an emulator",
        "Emulated hardware has no secure element, so the hardware-bound layer of the key is not real here."
    )
}

/**
 * Honest reporting, not theatre.
 *
 * We cannot stop adb from existing — no app can. What we can do is refuse to hold
 * the key in memory while a debugger is attached, and tell the user plainly what
 * their device is currently exposing.
 */
object TamperGuard {

    private val rootPaths = listOf(
        "/system/app/Superuser.apk", "/sbin/su", "/system/bin/su", "/system/xbin/su",
        "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su",
        "/system/bin/failsafe/su", "/data/local/su", "/su/bin/su",
        "/system/bin/magisk", "/sbin/magisk"
    )

    fun scan(context: Context): List<Tamper> {
        val found = mutableListOf<Tamper>()

        if (isAdbEnabled(context)) found += Tamper.ADB_ENABLED
        if (isDeveloperMode(context)) found += Tamper.DEVELOPER_MODE
        if (isDebuggerAttached()) found += Tamper.DEBUGGER_ATTACHED
        if (isRooted()) found += Tamper.ROOTED
        if (isEmulator()) found += Tamper.EMULATOR

        return found
    }

    /** Hard stop. Called before the key is ever derived. */
    fun blocksUnlock(context: Context): Tamper? =
        if (isDebuggerAttached()) Tamper.DEBUGGER_ATTACHED else null

    fun isAdbEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    }.getOrDefault(false)

    fun isDeveloperMode(context: Context): Boolean = runCatching {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0
        ) == 1
    }.getOrDefault(false)

    fun isDebuggerAttached(): Boolean =
        Debug.isDebuggerConnected() || Debug.waitingForDebugger()

    fun isDebuggableBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun isRooted(): Boolean {
        if (Build.TAGS?.contains("test-keys") == true) return true
        return rootPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }
    }

    fun isEmulator(): Boolean {
        val f = Build.FINGERPRINT ?: ""
        val m = Build.MODEL ?: ""
        val p = Build.PRODUCT ?: ""
        return f.startsWith("generic") || f.contains("vbox") || f.contains("emulator") ||
            m.contains("Emulator") || m.contains("Android SDK built for") ||
            p == "google_sdk" || p.contains("sdk_gphone")
    }
}
