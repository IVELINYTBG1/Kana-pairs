package com.example.kana_pairs.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.MainActivity
import com.example.kana_pairs.R
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

object Reminders {
    const val CHANNEL_ID = "daily_reminder"
    private const val WORK_NAME = "daily_reminder"
    private const val NOTIFICATION_ID = 1

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "Reminds you to review your cards" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** (Re)schedules the next reminder at [hour]:00 local time. */
    fun schedule(context: Context, hour: Int) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(millisUntilNext(hour), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun millisUntilNext(hour: Int): Long {
        val now = ZonedDateTime.now()
        var next = now.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
    }

    fun show(context: Context, dueCount: Int, streak: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val intent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = buildString {
            if (dueCount > 0) append("$dueCount cards waiting for you") else append("A quick review keeps kana fresh")
            if (streak > 0) append(" · don't lose your $streak-day streak 🔥")
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("時間ですよ — time to study!")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as KanaApp
        val dao = app.container.dao
        val settings = app.container.settings.flow.first()
        if (!settings.reminderEnabled) return Result.success()

        val now = System.currentTimeMillis()
        val today = dayIndexOf(now)
        val newAllowed = minOf(
            dao.newCount(),
            (settings.newPerDay - dao.introducedOn(today)).coerceAtLeast(0),
        )
        val due = dao.learningCount(now) + dao.reviewCount(now) + newAllowed
        val reviewDays = dao.reviewDays()
        val studiedToday = reviewDays.firstOrNull() == today

        // Stay quiet only when there is nothing to do and today's studying is done.
        if (!(due == 0 && studiedToday)) {
            Reminders.show(applicationContext, due, currentStreak(reviewDays, today))
        }

        Reminders.schedule(applicationContext, settings.reminderHour)
        return Result.success()
    }
}
