package com.veysel.kilotakip.work

import android.app.Application
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.veysel.kilotakip.data.Repo
import com.veysel.kilotakip.widget.KiloWidget
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Scheduler.schedule(this)
    }
}

/** ~30 dakikada bir adımları okur ve widget'ı yeniler (Android pil politikasına göre gecikebilir). */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            Repo.get(applicationContext).syncSteps()
        } catch (_: Exception) {
        }
        KiloWidget.refresh(applicationContext)
        return Result.success()
    }
}

/** Gece yarısından hemen sonra widget'ı yeni güne geçirir, sonra kendini ertesi geceye kurar. */
class MidnightWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        KiloWidget.refresh(applicationContext)
        Scheduler.scheduleMidnight(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

object Scheduler {
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            "adim-esitleme",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES).build(),
        )
        scheduleMidnight(context, ExistingWorkPolicy.REPLACE)
    }

    fun scheduleMidnight(context: Context, policy: ExistingWorkPolicy) {
        val now = LocalDateTime.now()
        val next = LocalDate.now().plusDays(1).atStartOfDay().plusMinutes(1)
        val delay = Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
        WorkManager.getInstance(context).enqueueUniqueWork(
            "gece-yarisi",
            policy,
            OneTimeWorkRequestBuilder<MidnightWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
        )
    }
}
