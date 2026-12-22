// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Records uncaught exceptions to local app-private storage (`filesDir/crash_logs/last_crash.txt`)
 * for transparent post-mortem debugging without hiding or swallowing crashes.
 */
object CrashDiagnosticsLogger {
    private const val TAG = "DwrCrashDiagnostics"
    private const val LOG_DIR = "crash_logs"
    private const val LAST_CRASH_FILE = "last_crash.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext ?: context
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrashReport(appContext, thread, throwable)
            }
            Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrashSummary(context: Context): String {
        val file = File(File(context.filesDir, LOG_DIR), LAST_CRASH_FILE)
        if (!file.exists()) return ""
        return runCatching { file.readText(Charsets.UTF_8).take(4000) }.getOrDefault("")
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, LOG_DIR).apply { mkdirs() }
        val file = File(dir, LAST_CRASH_FILE)
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val report = buildString {
            appendLine("Dare World Radio Android Crash Report")
            appendLine("Timestamp UTC: ${Instant.now()}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Thread: ${thread.name}")
            appendLine("----------------------------------------")
            append(sw.toString())
        }
        file.writeText(report, Charsets.UTF_8)
    }
}
