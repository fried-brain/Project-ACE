package com.example.ace.scheduler

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.ace.data.local.LocalNotificationEntity
import com.example.ace.data.model.ScheduleFrequency
import com.example.ace.di.AceContainer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

object AceScheduler {
    const val CHANNEL_ID = "ace_autonomous_engine"
    private const val PERIODIC_WORK_PREFIX = "ace_periodic_"
    private const val ONETIME_WORK_PREFIX = "ace_run_"
    const val EXTRA_USER_ID = "extra_user_id"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ACE Autonomous Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Status updates for autonomous content production and approvals."
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun triggerImmediateRun(
        context: Context,
        userId: String,
        existingRunId: String? = null,
        bypassBudgetOnce: Boolean = false
    ) {
        ensureNotificationChannel(context)
        val input = Data.Builder()
            .putString(AutonomousCycleWorker.KEY_USER_ID, userId)
            .apply {
                if (!existingRunId.isNullOrBlank()) putString(AutonomousCycleWorker.KEY_RUN_ID, existingRunId)
                putBoolean(AutonomousCycleWorker.KEY_BYPASS_BUDGET, bypassBudgetOnce)
            }
            .build()

        val req = OneTimeWorkRequestBuilder<AutonomousCycleWorker>()
            .setInputData(input)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "$ONETIME_WORK_PREFIX$userId",
            ExistingWorkPolicy.KEEP,
            req
        )
    }

    fun scheduleRecurringCycle(
        context: Context,
        userId: String,
        frequency: ScheduleFrequency,
        scheduleTimeHhMm: String
    ) {
        ensureNotificationChannel(context)
        val wm = WorkManager.getInstance(context)
        if (frequency == ScheduleFrequency.MANUAL) {
            wm.cancelUniqueWork("$PERIODIC_WORK_PREFIX$userId")
            cancelExactAlarm(context, userId)
            return
        }

        val intervalHours = if (frequency == ScheduleFrequency.WEEKLY) 168L else 24L
        val initialDelayMs = computeDelayUntilNextRunMs(scheduleTimeHhMm)

        val periodic = PeriodicWorkRequestBuilder<AutonomousCycleWorker>(intervalHours, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                Data.Builder()
                    .putString(AutonomousCycleWorker.KEY_USER_ID, userId)
                    .build()
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        wm.enqueueUniquePeriodicWork(
            "$PERIODIC_WORK_PREFIX$userId",
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic
        )

        scheduleExactAlarmIfPermitted(context, userId, System.currentTimeMillis() + initialDelayMs)
    }

    fun cancelAllWork(context: Context, userId: String) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("$ONETIME_WORK_PREFIX$userId")
        wm.cancelUniqueWork("$PERIODIC_WORK_PREFIX$userId")
        cancelExactAlarm(context, userId)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    private fun scheduleExactAlarmIfPermitted(context: Context, userId: String, triggerAtMs: Long) {
        if (!canScheduleExactAlarms(context)) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AceAlarmReceiver::class.java).apply {
            putExtra(EXTRA_USER_ID, userId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            userId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun cancelExactAlarm(context: Context, userId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AceAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            userId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) am.cancel(pi)
    }

    fun computeDelayUntilNextRunMs(hhMm: String): Long {
        val parts = hhMm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    }
}

class AutonomousCycleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_USER_ID = "user_id"
        const val KEY_RUN_ID = "run_id"
        const val KEY_BYPASS_BUDGET = "bypass_budget"
        private const val NOTIF_ID = 4109
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        AceScheduler.ensureNotificationChannel(applicationContext)
        val notif = NotificationCompat.Builder(applicationContext, AceScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Project ACE Autonomous Engine")
            .setContentText("Running scheduled multi-agent content cycle...")
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notif)
        }
    }

    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID)
            ?: Firebase.auth.currentUser?.uid
            ?: return Result.failure()
        val runId = inputData.getString(KEY_RUN_ID)
        val bypass = inputData.getBoolean(KEY_BYPASS_BUDGET, false)

        runCatching { setForeground(getForegroundInfo()) }

        val container = AceContainer.get(applicationContext)
        return try {
            val res = container.orchestrator.runAutonomousCycle(
                userId = userId,
                existingRunId = runId,
                bypassBudgetGateOnce = bypass
            )
            if (res.isSuccess) Result.success()
            else {
                container.aceDao.insertNotification(
                    LocalNotificationEntity(
                        userId = userId,
                        title = "Autonomous Run Stopped",
                        message = res.exceptionOrNull()?.message ?: "Workflow requires attention.",
                        category = "WORKFLOW",
                        actionRoute = "dashboard"
                    )
                )
                Result.retry()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

class AceBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = AceContainer.get(context)
                val ws = container.firestoreRepo.getWorkspaceOnce(uid)
                if (ws != null && ws.onboardingComplete && !ws.killSwitchActive) {
                    AceScheduler.scheduleRecurringCycle(
                        context = context,
                        userId = uid,
                        frequency = ws.frequencyEnum(),
                        scheduleTimeHhMm = ws.scheduleTime
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class AceAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uid = intent.getStringExtra(AceScheduler.EXTRA_USER_ID)
            ?: Firebase.auth.currentUser?.uid
            ?: return
        AceScheduler.triggerImmediateRun(context, uid)
    }
}
