package com.example.util

import android.content.Context
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Lightweight local crash recorder so if a device-specific fatal error occurs,
 * the next launch can offer to copy the diagnostic details instead of failing silently.
 */
object StartupCrashLog {
    private const val PREFS_NAME = "sauge_crash_log"
    private const val KEY_LAST_CRASH = "last_crash_trace"
    private const val MAX_TRACE_LENGTH = 2500

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val summary = buildString {
                    append(throwable.javaClass.simpleName)
                    val msg = throwable.message
                    if (!msg.isNullOrBlank()) {
                        append(": ").append(msg)
                    }
                    append("\n")
                    append(sw.toString())
                }.take(MAX_TRACE_LENGTH)
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, summary)
                    .commit()
            }
            Log.e("SaugeCrash", "Uncaught exception on thread ${thread.name}", throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun getLastCrash(context: Context): String? = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CRASH, null)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_CRASH)
                .apply()
        }
    }
}
