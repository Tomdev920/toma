package com.tomdev920.toma

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * TOMA's own alarms: scheduled with AlarmManager inside this app, so nothing depends on the
 * phone's clock app, and the card that fires is ours. Survives a reboot because every alarm is
 * persisted and re-registered on BOOT_COMPLETED.
 */
data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String,
    val enabled: Boolean,
    // -1 = once, 0 = every day, 1..7 = a weekday (Calendar.DAY_OF_WEEK: 1 Sunday .. 7 Saturday)
    val dow: Int = -1
)

object AlarmStore {
    private const val PREFS = "toma_alarms"
    private const val KEY = "list_v1"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(ctx: Context): MutableList<AlarmItem> {
        val out = ArrayList<AlarmItem>()
        try {
            val s = prefs(ctx).getString(KEY, null) ?: return out
            val arr = JSONArray(s)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    AlarmItem(
                        o.optInt("id"),
                        o.optInt("h"),
                        o.optInt("m"),
                        o.optString("label"),
                        o.optBoolean("on", true),
                        o.optInt("dow", -1)
                    )
                )
            }
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "read failed: " + t.javaClass.simpleName)
        }
        return out
    }

    private fun write(ctx: Context, list: List<AlarmItem>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject().put("id", a.id).put("h", a.hour).put("m", a.minute)
                    .put("label", a.label).put("on", a.enabled).put("dow", a.dow)
            )
        }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(ctx: Context, hour: Int, minute: Int, label: String, dow: Int = -1): AlarmItem {
        val list = all(ctx)
        val id = (list.maxOfOrNull { it.id } ?: 0) + 1
        val item = AlarmItem(id, hour, minute, label, true, dow)
        list.add(item)
        write(ctx, list)
        return item
    }

    fun remove(ctx: Context, id: Int) {
        write(ctx, all(ctx).filterNot { it.id == id })
    }

    fun disable(ctx: Context, id: Int) {
        val list = all(ctx)
        write(ctx, list.map { if (it.id == id) it.copy(enabled = false) else it })
    }

    fun setEnabled(ctx: Context, id: Int, on: Boolean) {
        val list = all(ctx)
        write(ctx, list.map { if (it.id == id) it.copy(enabled = on) else it })
    }

    fun byId(ctx: Context, id: Int): AlarmItem? = all(ctx).firstOrNull { it.id == id }

    /** The alarm the page is showing: the one set for that exact time, if there is one. */
    fun atTime(ctx: Context, hour: Int, minute: Int): AlarmItem? =
        all(ctx).firstOrNull { it.enabled && it.hour == hour && it.minute == minute }
}

object AlarmScheduler {
    const val ACTION_FIRE = "com.tomdev920.toma.ALARM_FIRE"
    const val ACTION_DISMISS = "com.tomdev920.toma.ALARM_DISMISS"
    const val ACTION_REMOVE = "com.tomdev920.toma.ALARM_REMOVE"
    const val ACTION_CLOSE = "com.tomdev920.toma.ALARM_CLOSE"
    const val EXTRA_ID = "id"
    const val EXTRA_HOUR = "h"
    const val EXTRA_MINUTE = "m"
    const val EXTRA_LABEL = "label"

    fun triggerAt(hour: Int, minute: Int, dow: Int = -1): Long {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, hour)
        cal.set(java.util.Calendar.MINUTE, minute)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val now = System.currentTimeMillis() + 1000L
        if (dow in 1..7) {
            // the weekday he asked for, not "tomorrow"
            var guard = 0
            while ((cal.get(java.util.Calendar.DAY_OF_WEEK) != dow || cal.timeInMillis <= now) && guard < 14) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                guard++
            }
            return cal.timeInMillis
        }
        if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun firePending(ctx: Context, item: AlarmItem): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, item.id)
            .putExtra(EXTRA_HOUR, item.hour)
            .putExtra(EXTRA_MINUTE, item.minute)
            .putExtra(EXTRA_LABEL, item.label)
        return PendingIntent.getBroadcast(
            ctx, 1000 + item.id, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    data class Scheduled(val at: Long, val exact: Boolean, val notifyOk: Boolean)

    fun notificationsAllowed(ctx: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT < 33) true
            else ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            true
        }
    }

    /** Exact when the platform allows it, inexact when it does not, never a throw. */
    fun schedule(ctx: Context, item: AlarmItem): Scheduled {
        val at = triggerAt(item.hour, item.minute, item.dow)
        return fire(ctx, item, at)
    }

    private fun fire(ctx: Context, item: AlarmItem, at: Long): Scheduled {
        val notifyOk = notificationsAllowed(ctx)
        return try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = firePending(ctx, item)
            var exact = true
            if (Build.VERSION.SDK_INT >= 31) {
                if (!am.canScheduleExactAlarms()) {
                    exact = false
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
            Log.i("TOMA_ALARM", "scheduled id=" + item.id + " at=" + at + " exact=" + exact +
                " notify=" + notifyOk + " label=" + item.label)
            Scheduled(at, exact, notifyOk)
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "schedule failed: " + t.javaClass.simpleName + " " + t.message)
            Scheduled(0L, false, notifyOk)
        }
    }

    @Deprecated("kept for the old call shape")
    fun scheduleOld(ctx: Context, item: AlarmItem): Long {
        val at = triggerAt(item.hour, item.minute, item.dow)
        return try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = firePending(ctx, item)
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
            Log.i("TOMA_ALARM", "scheduled id=" + item.id + " at=" + at + " label=" + item.label)
            at
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "schedule failed: " + t.javaClass.simpleName + " " + t.message)
            0L
        }
    }

    /** Used by the snapshot harness to fire one alarm a fixed number of seconds from now. */
    fun scheduleAt(ctx: Context, item: AlarmItem, atMillis: Long): Scheduled = fire(ctx, item, atMillis)

    fun cancel(ctx: Context, item: AlarmItem) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(firePending(ctx, item))
        } catch (t: Throwable) {
            // nothing to cancel
        }
    }

    /** Cancel from the id alone, for when the stored row is already gone. */
    fun cancelId(ctx: Context, id: Int) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(firePending(ctx, AlarmItem(id, 0, 0, "", false, -1)))
            Log.i("TOMA_ALARM", "cancelled pending id=" + id)
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "cancel failed for id=" + id + ": " + t.javaClass.simpleName)
        }
    }
}

/** Fires at the alarm time and puts design 1 in the shade. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, 0)
        val hour = intent.getIntExtra(AlarmScheduler.EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(AlarmScheduler.EXTRA_MINUTE, 30)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "المنبه توما جمبك"
        Log.i("TOMA_ALARM", "fired id=" + id + " " + hour + ":" + minute)
        try {
            AlarmNotifier.show(ctx, id, hour, minute, label)
        } catch (t: Throwable) {
            Log.w("TOMA_ALARM", "notify failed: " + t.javaClass.simpleName + " " + t.message)
        }
        // A repeating alarm schedules its next occurrence; a one-shot is marked off.
        // A disabled alarm never comes back: dismissing it stops the chain for good.
        val item = AlarmStore.byId(ctx, id)
        if (item == null) {
            Log.i("TOMA_ALARM", "fired id=" + id + " but it is gone from the store, not rescheduling")
        } else if (!item.enabled) {
            Log.i("TOMA_ALARM", "fired id=" + id + " while switched off, not rescheduling")
        } else if (item.dow >= 0) {
            val next = AlarmScheduler.schedule(ctx, item)
            Log.i("TOMA_ALARM", "repeating id=" + id + " next=" + next.at)
        } else {
            AlarmStore.disable(ctx, id)
        }
    }
}

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, 0)
        Log.i("TOMA_ALARM", "action " + intent.action + " id=" + id)
        AlarmNotifier.stop(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(AlarmNotifier.NOTIF_ID)
        when (intent.action) {
            AlarmScheduler.ACTION_REMOVE -> {
                AlarmScheduler.cancelId(ctx, id)
                AlarmStore.remove(ctx, id)
                Log.i("TOMA_ALARM", "shade: removed id=" + id + " left=" + AlarmStore.all(ctx).count { it.enabled })
            }
            AlarmScheduler.ACTION_DISMISS -> {
                AlarmStore.disable(ctx, id)
                AlarmScheduler.cancelId(ctx, id)
                Log.i("TOMA_ALARM", "shade: dismissed id=" + id + " left=" + AlarmStore.all(ctx).count { it.enabled })
            }
            else -> {
                Log.i("TOMA_ALARM", "shade: closed id=" + id + ", alarm left as it is")
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        for (a in AlarmStore.all(ctx)) {
            if (a.enabled) AlarmScheduler.schedule(ctx, a)
        }
        Log.i("TOMA_ALARM", "reboot: re-registered")
    }
}

object AlarmNotifier {
    const val CHANNEL = "toma_alarm"
    const val NOTIF_ID = 7301

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "منبه توما", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "المنبه توما جمبك"
        ch.enableVibration(true)
        ch.vibrationPattern = longArrayOf(0, 400, 250, 400)
        ch.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    private fun action(ctx: Context, id: Int, action: String): PendingIntent {
        val i = Intent(ctx, AlarmActionReceiver::class.java)
            .setAction(action)
            .putExtra(AlarmScheduler.EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            ctx, action.hashCode() + id, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun show(ctx: Context, id: Int, hour: Int, minute: Int, label: String) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val time = String.format("%02d:%02d", hour, minute)
        val views = android.widget.RemoteViews(ctx.packageName, R.layout.alarm_card)
        views.setTextViewText(R.id.alarm_title, "المنبه بتاع $time")
        views.setTextViewText(R.id.alarm_body, "قوم يا تامر، أنا مش هقفل وأسيبك.")
        views.setTextViewText(R.id.alarm_chip, time + (if (hour < 12) " ص" else " م"))
        views.setTextViewText(R.id.alarm_label, label)
        views.setOnClickPendingIntent(
            R.id.alarm_ok, action(ctx, id, AlarmScheduler.ACTION_DISMISS)
        )
        views.setOnClickPendingIntent(
            R.id.alarm_remove, action(ctx, id, AlarmScheduler.ACTION_REMOVE)
        )
        views.setOnClickPendingIntent(
            R.id.alarm_close, action(ctx, id, AlarmScheduler.ACTION_CLOSE)
        )

        val full = Intent(ctx, AlarmActivity::class.java)
            .putExtra(AlarmScheduler.EXTRA_ID, id)
            .putExtra(AlarmScheduler.EXTRA_HOUR, hour)
            .putExtra(AlarmScheduler.EXTRA_MINUTE, minute)
            .putExtra(AlarmScheduler.EXTRA_LABEL, label)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val fullPi = PendingIntent.getActivity(
            ctx, 2000 + id, full,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val b = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(ctx, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setContentTitle("المنبه بتاع $time")
            .setContentText(label)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_MAX)
            b.setDefaults(Notification.DEFAULT_ALL)
        }
        try {
            nm.notify(NOTIF_ID, b.build())
            Log.i("TOMA_ALARM", "notification posted id=" + id + " allowed=" + notificationsAllowed(ctx))
        } catch (t: Throwable) {
            // API 34+ may refuse a full screen intent; fall back to a plain heads-up
            Log.w("TOMA_ALARM", "notify with full screen failed: " + t.javaClass.simpleName)
            try {
                b.setFullScreenIntent(null, false)
                nm.notify(NOTIF_ID, b.build())
            } catch (t2: Throwable) {
                Log.w("TOMA_ALARM", "notify failed: " + t2.javaClass.simpleName)
            }
        }
    }

    private fun notificationsAllowed(ctx: Context): Boolean = AlarmScheduler.notificationsAllowed(ctx)

    fun stop(ctx: Context) {
        AlarmActivity.stopSound()
    }
}
