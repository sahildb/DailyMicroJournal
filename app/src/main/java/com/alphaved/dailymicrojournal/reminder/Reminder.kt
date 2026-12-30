package com.alphaved.dailymicrojournal.reminder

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
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.MainActivity
import com.alphaved.dailymicrojournal.R
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private const val WORK = "daily-reminder"
private const val CHANNEL = "reminders"

object Reminder {
    fun schedule(context: Context, minutes: Int, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val now = ZonedDateTime.now()
        var next = now.with(LocalTime.of(minutes / 60, minutes % 60))
        if (!next.isAfter(now.plusMinutes(1))) next = next.plusDays(1)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as JournalApp
        val settings = app.settings.settings.first()
        if (!settings.reminderOn) return Result.success()
        val today = LocalDate.now().toEpochDay()
        if (!app.repository.hasMoment(today)) notifyUser()
        // Appending keeps this running job alive while queuing tomorrow's.
        Reminder.schedule(app, settings.reminderMinutes, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    private fun notifyUser() {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        // Opens like the app icon does. A bare intent would start a second copy of the app on top,
        // hiding an entry that is still unsaved.
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        NotificationManagerCompat.from(context).notify(
            1,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("One day. One moment.")
                .setContentText("Take a minute to save today's memory.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
