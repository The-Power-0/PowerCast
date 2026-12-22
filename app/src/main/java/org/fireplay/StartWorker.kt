package org.fireplay

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class StartWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (!ReceiverPreferences.autoStart(applicationContext)) return Result.success()
        return if (ReceiverPreferences.requestStart(applicationContext)) Result.success() else Result.retry()
    }
}
