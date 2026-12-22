package com.tomdev920.toma

import android.app.Application
import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Any uncaught exception is written to files/crash.txt before the process dies, and the next
 * launch shows it on screen instead of the app. On a phone with no adb, that screenshot is the
 * crash report.
 */
object Crash {
    const val FILE = "crash.txt"

    fun install(ctx: Context) {
        val appCtx = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                File(appCtx.filesDir, FILE).writeText(sw.toString())
                Log.e("TOMA_CRASH", sw.toString())
            } catch (t: Throwable) {
                Log.e("TOMA_CRASH", "could not write the crash file", t)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun lastTrace(ctx: Context): String? {
        return try {
            val f = File(ctx.filesDir, FILE)
            if (f.exists()) f.readText() else null
        } catch (t: Throwable) {
            null
        }
    }

    fun clear(ctx: Context) {
        try {
            File(ctx.filesDir, FILE).delete()
        } catch (t: Throwable) {
            // ignore
        }
    }
}

class TomaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Crash.install(this)
    }
}
