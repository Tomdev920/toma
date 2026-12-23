package com.tomdev920.toma

import android.app.Activity
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The alarm taking over the screen, the way design 1 shows it: Toma's card, the time, his line,
 * the chip and the three actions. Rings until one of them is pressed.
 *
 * The three actions do three different things now: «أنا طاحي» and «قفل» stop the ringing and
 * leave the alarm the way it was scheduled, and «شيله» really removes it, pending intent and all.
 */
class AlarmActivity : Activity() {

    private var player: MediaPlayer? = null
    private var alarmId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DENSITY = resources.displayMetrics.density
        try {
            if (android.os.Build.VERSION.SDK_INT >= 27) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } catch (t: Throwable) {
            // keep going without the lock screen takeover
        }

        val hour = intent.getIntExtra(AlarmScheduler.EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(AlarmScheduler.EXTRA_MINUTE, 30)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "المنبه توما جمبك"
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, 0)
        alarmId = id
        val time = String.format("%02d:%02d", hour, minute)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.background = AppBgDrawable()
        root.setPadding(dpi(18f), dpi(40f), dpi(18f), dpi(30f))

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dpi(16f), dpi(14f), dpi(16f), 0)
        card.background = RRDrawable(
            C.SURFACE, radii4(dp(22f)), C.LINE, dp(1f), C.FIELD_SHADOW, dp(18f), dp(6f)
        )

        val who = TextView(this).apply {
            text = if (label.isNotEmpty()) label else "توما"
            cssText(10.5f, 600, C.FAINT)
            gravity = Gravity.END
        }
        card.addView(who, LinearLayout.LayoutParams(-1, -2))

        val title = TextView(this).apply {
            text = "المنبه بتاع $time"
            cssText(15f, 800, C.INK)
            gravity = Gravity.END
        }
        card.addView(title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(8f) })

        val body = TextView(this).apply {
            text = "قوم يا تامر، أنا مش هقفل وأسيبك."
            cssText(12f, 400, C.B_IN_TEXT, lineHeight = 1.7f)
            gravity = Gravity.END
        }
        card.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(4f) })

        val chip = TextView(this).apply {
            text = time + (if (hour < 12) " ص" else " م")
            cssText(12f, 700, C.INK)
            gravity = Gravity.CENTER
            background = RRDrawable(0xFFE7EDDD.toInt(), radii4(dp(14f)))
        }
        card.addView(chip, LinearLayout.LayoutParams(dpi(78f), dpi(30f)).apply {
            topMargin = dpi(10f); gravity = Gravity.END
        })

        val hair = View(this)
        hair.setBackgroundColor(C.LINE)
        card.addView(hair, LinearLayout.LayoutParams(-1, Math.max(1, dpi(1f))).apply { topMargin = dpi(12f) })

        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.gravity = Gravity.CENTER_VERTICAL
        actions.setPadding(0, dpi(10f), 0, dpi(10f))

        fun actionBtn(text: String, filled: Boolean, run: () -> Unit): TextView {
            val v = TextView(this)
            v.text = text
            v.cssText(12.5f, 700, if (filled) 0xFFFFFFFF.toInt() else C.INK)
            v.gravity = Gravity.CENTER
            if (filled) v.background = RRDrawable(C.OLIVE, radii4(dp(19f)))
            v.setOnClickListener { run() }
            return v
        }

        actions.addView(actionBtn("قفل", false) { stopAndLeave() }, LinearLayout.LayoutParams(0, dpi(40f), 1f))
        actions.addView(actionBtn("شيله", false) { removeAlarm() }, LinearLayout.LayoutParams(0, dpi(40f), 1f))
        actions.addView(actionBtn("أنا طاحي", true) { stopAndLeave() }, LinearLayout.LayoutParams(0, dpi(38f), 1.2f))
        card.addView(actions, LinearLayout.LayoutParams(-1, -2))

        root.addView(card, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        startSound()
    }

    private fun startSound() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmActivity, uri)
                isLooping = true
                prepare()
                start()
            }
            shared = player
        } catch (t: Throwable) {
            player = null
        }
    }

    /** «أنا طاحي» and «قفل»: stop the ringing, leave the alarm scheduled as it was. */
    private fun stopAndLeave() {
        Log.i("TOMA_ALARM", "screen: dismissed id=" + alarmId + ", left=" +
            AlarmStore.all(this).count { it.enabled })
        close()
    }

    /** «شيله»: take the alarm out of the store and cancel its pending intent. */
    private fun removeAlarm() {
        AlarmScheduler.cancelId(this, alarmId)
        AlarmStore.remove(this, alarmId)
        Log.i("TOMA_ALARM", "screen: removed id=" + alarmId + ", left=" +
            AlarmStore.all(this).count { it.enabled })
        close()
    }

    private fun close() {
        stopSound()
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.cancel(AlarmNotifier.NOTIF_ID)
        } catch (t: Throwable) {
            // nothing to cancel
        }
        finish()
    }

    @Deprecated("the platform still calls this on API 33 and below")
    override fun onBackPressed() {
        close()
    }

    override fun onDestroy() {
        stopSound()
        super.onDestroy()
    }

    companion object {
        private var shared: MediaPlayer? = null

        fun stopSound() {
            try {
                shared?.stop()
                shared?.release()
            } catch (t: Throwable) {
                // already gone
            }
            shared = null
        }
    }
}
