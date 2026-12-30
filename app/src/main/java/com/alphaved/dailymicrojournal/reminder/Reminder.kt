package com.alphaved.dailymicrojournal.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.MainActivity
import com.alphaved.dailymicrojournal.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

private const val CHANNEL = "daily-reminder"
// Made with normal importance, which never pops up, and an app cannot raise that afterwards.
private const val OLD_CHANNEL = "reminders"
private const val RING = "com.alphaved.dailymicrojournal.REMIND"

/** The first time later than [after] that the clock shows [minutes] after midnight. */
fun nextReminder(after: ZonedDateTime, minutes: Int): ZonedDateTime {
    val time = after.with(LocalTime.of(minutes / 60, minutes % 60))
    return if (time.isAfter(after)) time else time.plusDays(1)
}

/**
 * The daily reminder is a system alarm. Background work would not do: it waits while the phone is
 * idle, so the notification came only when the phone was picked up again.
 */
object Reminder {
    /** Books the reminder for the next time [minutes] comes round after [after]. */
    fun schedule(context: Context, minutes: Int, after: ZonedDateTime = ZonedDateTime.now()) {
        createChannel(context)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val time = nextReminder(after, minutes).toInstant().toEpochMilli()
        if (canBeExact(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(context))
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm(context))
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
    }

    /** False on Android 12 and later while the phone does not allow this app "Alarms & reminders". */
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Books it again if it is on: the phone forgets alarms when it restarts or the app is force-stopped. */
    suspend fun restore(app: JournalApp) {
        val settings = app.settings.settings.first()
        if (settings.reminderOn) schedule(app, settings.reminderMinutes)
    }

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).setAction(RING),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.deleteNotificationChannel(OLD_CHANNEL)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_HIGH)
        )
    }
}

/** Shows the reminder when its alarm goes off, and books it again when the phone has dropped or moved it. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JournalApp
        val pending = goAsync()
        app.scope.launch {
            try {
                if (intent.action == RING) ring(app) else Reminder.restore(app)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun ring(app: JournalApp) {
        val settings = app.settings.settings.first()
        if (!settings.reminderOn) return
        if (!app.repository.hasMoment(LocalDate.now().toEpochDay())) notifyUser(app)
        // A minute's margin, so that an alarm that comes slightly early cannot book today's reminder again.
        Reminder.schedule(app, settings.reminderMinutes, ZonedDateTime.now().plusMinutes(1))
    }

    private fun notifyUser(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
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
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("One day. One moment.")
                .setContentText("Take a minute to save today's memory.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                // These two make it pop up before Android 8; later the channel decides.
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .build(),
        )
    }
}
