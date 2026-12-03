package com.malhaeyo.korean.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.malhaeyo.korean.data.DeckIO
import com.malhaeyo.korean.data.Store
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Starred words come back as notifications at growing intervals:
 * 2 h → 1 day → 3 days → 1 week → 2 weeks. A wrong answer starts again at 2 h; an ignored
 * reminder repeats the next day. Nothing is sent between 22:00 and 08:00.
 */
object Stars {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    val INTERVALS = longArrayOf(2 * HOUR, DAY, 3 * DAY, 7 * DAY, 14 * DAY)

    const val EXTRA_REVIEW = "star_review"
    private const val REQ = 4712
    private const val NOTIF_ID = 2

    private const val QUIET_FROM = 22
    private const val QUIET_UNTIL = 8

    /** Moves a time out of the quiet hours to 09:00. */
    fun outsideQuietHours(millis: Long): Long {
        val zone = ZoneId.systemDefault()
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        val fixed = when {
            t.hour >= QUIET_FROM -> t.toLocalDate().plusDays(1).atTime(9, 0)
            t.hour < QUIET_UNTIL -> t.toLocalDate().atTime(9, 0)
            else -> return millis
        }
        return fixed.atZone(zone).toInstant().toEpochMilli()
    }

    fun star(context: Context, id: String) {
        val now = System.currentTimeMillis()
        Store(context).setStar(id, Store.Star(0, outsideQuietHours(now + INTERVALS[0])))
        schedule(context)
    }

    fun unstar(context: Context, id: String) {
        Store(context).setStar(id, null)
        schedule(context)
    }

    /** Called after a starred item was answered in any round. */
    fun reviewed(context: Context, id: String, correct: Boolean) {
        val store = Store(context)
        val s = store.stars()[id] ?: return
        val stage = if (correct) (s.stage + 1).coerceAtMost(INTERVALS.size - 1) else 0
        store.setStar(id, Store.Star(stage, outsideQuietHours(System.currentTimeMillis() + INTERVALS[stage])))
        schedule(context)
    }

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQ, Intent(context, StarReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** One alarm for the earliest upcoming reminder. */
    fun schedule(context: Context) {
        val store = Store(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        val stars = store.stars()
        if (!store.starReminders || stars.isEmpty()) return
        val next = maxOf(stars.values.minOf { it.nextAt }, System.currentTimeMillis() + 60_000L)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(context))
    }

    fun onAlarm(context: Context) {
        val store = Store(context)
        val now = System.currentTimeMillis()
        val due = store.stars().filter { it.value.nextAt <= now + 60_000L }
        if (due.isNotEmpty() && store.starReminders) {
            if (outsideQuietHours(now) != now) {
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = outsideQuietHours(now))) }
            } else {
                val byId = DeckIO.load(context)?.items.orEmpty().associateBy { it.id }
                val items = due.keys.mapNotNull { byId[it] }
                if (items.isNotEmpty()) {
                    val first = items.first()
                    val msg = Love.star(store, first.meaning, first.ko)
                    val more = if (items.size > 1) "\n+ ${items.size - 1} more starred" else ""
                    Notes.post(context, NOTIF_ID, Notes.CH_STARRED, msg.copy(text = msg.text + more), Notes.openApp(context, 1, EXTRA_REVIEW))
                }
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = outsideQuietHours(now + DAY))) }
            }
        }
        schedule(context)
    }

    fun cancelNotification(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_ID)
}

class StarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Stars.onAlarm(context)
}
