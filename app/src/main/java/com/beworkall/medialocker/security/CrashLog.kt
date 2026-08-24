package com.beworkall.medialocker.security

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Catches whatever killed the app and writes it down.
 *
 * This app has no internet permission, so it cannot report a crash anywhere — and it
 * should not be able to. But "it closed unexpectedly" is useless to whoever has to fix
 * it, so the trace is saved to the app's private storage and shown in Settings, where
 * the user can read it and choose to share it.
 *
 * Nothing here touches the vault. The report is a stack trace and device model, never
 * a filename, never a key, never anything the user locked away.
 */
object CrashLog {

    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            // Lock before dying, so a crash can never leave a key sitting in memory
            // for whatever process picks the pieces up.
            runCatching { Session.lock() }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        val report = buildString {
            appendLine("MediaLocker crash report")
            appendLine("time    : $stamp")
            appendLine("thread  : ${thread.name}")
            appendLine("device  : ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("android : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine()
            append(stack)
        }
        File(context.filesDir, FILE).writeText(report)
    }

    fun read(context: Context): String? {
        val file = File(context.filesDir, FILE)
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }
}
