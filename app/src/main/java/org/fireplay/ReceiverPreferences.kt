package org.fireplay

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.UUID
import java.util.concurrent.TimeUnit

object ReceiverPreferences {
    const val PREFS = "powercast"
    const val AUTO_START = "auto_start"
    const val AUTO_OPEN = "auto_open"
    const val NAME = "receiver_name"
    private const val WORK = "powercast-keepalive"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Synchronized fun identity(context: Context): String {
        val prefs = prefs(context)
        val stored = prefs.getString("pi", null)
        if (stored != null) {
            try { return UUID.fromString(stored).toString() } catch (_: IllegalArgumentException) {}
        }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString("pi", id).apply()
        return id
    }
    fun name(context: Context) = ReceiverPolicy.customName(prefs(context).getString(NAME, null))
        ?: ReceiverPolicy.defaultName(identity(context))
    fun autoStart(context: Context) = prefs(context).getBoolean(AUTO_START, true)
    fun autoOpen(context: Context) = prefs(context).getBoolean(AUTO_OPEN, true)

    fun requestStart(context: Context): Boolean = try {
        context.startForegroundService(Intent(context, FirePlayService::class.java))
        true
    } catch (e: RuntimeException) {
        Log.w("PowerCast", "Receiver start restricted; open PowerCast manually", e)
        false
    }

    fun schedule(context: Context) {
        val manager = WorkManager.getInstance(context)
        if (autoStart(context)) {
            manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<StartWorker>(15, TimeUnit.MINUTES).build())
        } else manager.cancelUniqueWork(WORK)
    }
}
