package dev.dietapp.data.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.dietapp.data.R
import dev.dietapp.data.domain.AgentStep
import dev.dietapp.data.domain.Lang.t
import dev.dietapp.data.local.AgentActivity
import dev.dietapp.data.local.LocalEngine
import dev.dietapp.data.local.ModeStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** Room owns the payload. One job per message keeps a burst of sends within WorkManager's time limit. */
@HiltWorker
class AgentWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val mode: ModeStore,
    private val engine: LocalEngine,
    private val notifications: AgentNotifications,
) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo() = ForegroundInfo(
        NOTIFICATION_ID, notifications.build(),
        if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
    )

    override suspend fun doWork(): Result {
        if (!mode.isLocal) return Result.success()
        // Expedited jobs already use a foreground service before Android 12. On newer
        // devices request it explicitly so dismissing the task won't break the HTTP call.
        val foreground = if (Build.VERSION.SDK_INT < 31) true else try {
            setForeground(getForegroundInfo())
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: IllegalStateException) {
            // The user may already have left or the system may have restarted this job in the background.
            false
        }
        notifications.duringProcessing(foreground) { engine.run(limit = 1) }
        // The parser owns retries. A failed row stays in the chat until manually retried.
        return Result.success()
    }

    companion object {
        private const val QUEUE = "local-agent"

        private fun request() = OneTimeWorkRequestBuilder<AgentWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(QUEUE, ExistingWorkPolicy.APPEND_OR_REPLACE, request())
        }

        fun recover(context: Context, count: Int) {
            if (count == 0) return
            var chain = WorkManager.getInstance(context).beginUniqueWork(QUEUE, ExistingWorkPolicy.KEEP, request())
            repeat(count - 1) { chain = chain.then(request()) }
            chain.enqueue()
        }
    }
}

private const val NOTIFICATION_ID = 6101
private const val CHANNEL = "agent_processing"

@Singleton
class AgentNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val activity: AgentActivity,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    val statuses get() = activity.statuses

    internal fun build(): Notification {
        val title = t("Обработка сообщения", "Processing message")
        manager.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_LOW))
        val retry = statuses.value.values.firstOrNull { it.step == AgentStep.Retrying }?.detail
        val line = if (retry == null) t("DeepSeek обрабатывает запрос", "DeepSeek is processing your request")
            else t("DeepSeek · попытка $retry", "DeepSeek · attempt $retry")
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return Notification.Builder(context, CHANNEL)
            .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }
            .setSmallIcon(R.drawable.ic_agent_notification)
            .setContentTitle(title)
            .setContentText(line)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .setTimeoutAfter(10 * 60_000L)
            .build()
    }

    /** Also called if notification permission is granted while the first request is running. */
    fun refresh() {
        if (statuses.value.isEmpty() || !manager.areNotificationsEnabled()) return
        try {
            manager.notify(NOTIFICATION_ID, build())
        } catch (_: SecurityException) {
            // Permission can be revoked during a request.
        }
    }

    internal suspend fun duringProcessing(foreground: Boolean, process: suspend () -> Unit) {
        try {
            coroutineScope {
                val observer = launch {
                    statuses.mapNotNull { it.values.firstOrNull() }
                        .map { if (it.step == AgentStep.Retrying) it.detail else null }
                        .distinctUntilChanged().collect { refresh() }
                }
                try {
                    process()
                } finally {
                    observer.cancel()
                }
            }
        } finally {
            // WorkManager removes its foreground notification when the job finishes.
            if (!foreground) manager.cancel(NOTIFICATION_ID)
        }
    }
}
