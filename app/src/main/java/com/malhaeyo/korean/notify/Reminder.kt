package com.malhaeyo.korean.notify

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
import com.malhaeyo.korean.MainActivity
import com.malhaeyo.korean.R
import com.malhaeyo.korean.data.Store
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/** Shared notification plumbing. */
object Notes {
    const val CH_DAILY = "daily"
    const val CH_LOVE = "love"
    const val CH_STARRED = "starred"

    fun canPost(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        fun ch(id: String, name: String, desc: String) {
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT).apply { description = desc })
            }
        }
        ch(CH_DAILY, "Daily reminder", "A little nudge to practise, only if you haven't yet")
        ch(CH_LOVE, "Sweet messages", "Milestones and the occasional surprise")
        ch(CH_STARRED, "Starred words", "Brings back words you starred")
    }

    fun openApp(context: Context, req: Int, extra: String? = null): PendingIntent = PendingIntent.getActivity(
        context, req,
        Intent(context, MainActivity::class.java).apply { if (extra != null) putExtra(extra, true) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun post(context: Context, id: Int, channel: String, msg: Love.Msg, open: PendingIntent) {
        if (!canPost(context)) return
        ensureChannels(context)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFC0566E.toInt())
            .setContentTitle(msg.title)
            .setContentText(msg.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}

/** Daily reminder at her chosen time – only if she hasn't practised yet that day. */
object Reminder {
    private const val REQ = 4711

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQ, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Schedules (or cancels) the next daily reminder according to the settings. */
    fun sync(context: Context) {
        val store = Store(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        if (!store.reminderOn) return
        val now = LocalDateTime.now()
        var next = now.withHour(store.reminderHour).withMinute(store.reminderMinute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(context))
    }

    fun show(context: Context) {
        val store = Store(context)
        Notes.post(context, 1, Notes.CH_DAILY, Love.daily(store), Notes.openApp(context, 0))
    }
}

/** A sweet surprise with a Korean word, at a random daytime moment about once a week. */
object Surprise {
    private const val REQ = 4713

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQ, Intent(context, SurpriseReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Keeps the planned surprise, or plans one 5–9 days ahead between 11:00 and 18:59. */
    fun sync(context: Context, replan: Boolean = false) {
        val store = Store(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        if (!store.surprisesOn) return
        var at = store.nextSurprise
        if (replan || at <= System.currentTimeMillis()) {
            val day = LocalDateTime.now().plusDays(5L + Random.nextInt(5))
                .withHour(11 + Random.nextInt(8)).withMinute(Random.nextInt(60)).withSecond(0).withNano(0)
            at = day.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            store.nextSurprise = at
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
    }

    fun show(context: Context) {
        Notes.post(context, 3, Notes.CH_LOVE, Love.surprise(Store(context)), Notes.openApp(context, 3))
    }
}

/** Streak milestones (3, 7, 14, 30, 50, 100 days) – a notification on top of the in-app celebration. */
object Milestone {
    fun show(context: Context, streak: Int) {
        val msg = Love.milestone(Store(context), streak) ?: return
        Notes.post(context, 4, Notes.CH_LOVE, msg, Notes.openApp(context, 4))
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        store.refreshStreak()
        if (!store.practicedToday()) Reminder.show(context)
        Reminder.sync(context) // schedule tomorrow
    }
}

class SurpriseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Surprise.show(context)
        Surprise.sync(context, replan = true)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Reminder.sync(context)
            Stars.schedule(context)
            Surprise.sync(context)
        }
    }
}
