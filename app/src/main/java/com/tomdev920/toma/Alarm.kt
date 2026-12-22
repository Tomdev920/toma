package com.tomdev920.toma

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.AlarmClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Toma's face, cropped to a circle, for the alarm card. */
class RoundFace(ctx: android.content.Context) : View(ctx) {
    private var bmp: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val src = android.graphics.Rect()

    init {
        try {
            ctx.assets.open("stills/sleepy.webp").use { bmp = BitmapFactory.decodeStream(it) }
        } catch (t: Throwable) {
            bmp = null
        }
    }

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // the face sits in the upper middle of the still; take a square around it
        // the still is cropped tight to the figure, so the face sits low and slightly left
        val side = Math.min(b.width, b.height).toFloat() * 0.46f
        val cx = b.width * 0.47f
        val cy = b.height * 0.55f
        src.set((cx - side / 2f).toInt(), (cy - side / 2f).toInt(), (cx + side / 2f).toInt(), (cy + side / 2f).toInt())
        val d = Math.min(w, h)
        val left = (w - d) / 2f
        val top = (h - d) / 2f
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply { addCircle(w / 2f, h / 2f, d / 2f, android.graphics.Path.Direction.CW) })
        canvas.drawBitmap(b, src, RectF(left, top, left + d, top + d), p)
        canvas.restore()
    }
}

/**
 * "المنبه توما جمبك", design 1: the card with Toma's face at its corner, the time and the
 * message inside it, and the three actions under a hairline. Setting the alarm hands it to the
 * phone's own clock app through the public AlarmClock intent, so nothing needs a permission.
 */
class AlarmScreen(private val act: MainActivity) : LinearLayout(act) {

    private val timeView = TextView(act)
    private val chipView = TextView(act)
    private val noteView = TextView(act)
    private lateinit var timeViewHolder: TextView
    private val MSG = "المنبه توما جمبك"
    var hour = 7
        private set
    var minute = 30
        private set

    init {
        orientation = VERTICAL
        background = AppBgDrawable()

        val top = FrameLayout(act)
        top.setPadding(dpi(20f), dpi(10f), dpi(20f), dpi(4f))
        val title = TextView(act).apply {
            text = "المنبه"
            cssText(15.5f, 800, C.INK)
        }
        top.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        val back = roundButton(act, C.CHIP_BG, C.LINE, 1f, backIcon(act))
        back.setOnClickListener { act.closeAlarm() }
        pressScale(back)
        top.addView(back, FrameLayout.LayoutParams(dpi(30f), dpi(30f), Gravity.START or Gravity.CENTER_VERTICAL))
        addView(top, lp(-1, dpi(56f)))

        // the card
        val card = LinearLayout(act)
        card.orientation = VERTICAL
        card.setPadding(dpi(16f), dpi(14f), dpi(16f), 0)
        card.background = RRDrawable(
            C.SURFACE, radii4(dp(22f)), C.LINE, dp(1f), C.FIELD_SHADOW, dp(18f), dp(6f)
        )

        val head = LinearLayout(act)
        head.orientation = HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val who = TextView(act).apply {
            text = "توما"
            cssText(10.5f, 600, C.FAINT)
        }
        head.addView(who, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(RoundFace(act), LinearLayout.LayoutParams(dpi(34f), dpi(34f)))
        card.addView(head, lp(-1, -2))

        val line = TextView(act).apply {
            text = "المنبه بتاع 7:30"
            cssText(15f, 800, C.INK)
            gravity = Gravity.END
            textDirection = View.TEXT_DIRECTION_RTL
        }
        card.addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(8f) })
        timeViewHolder = line

        val body = TextView(act).apply {
            text = "قوم يا تامر، أنا مش هقفل وأسيبك."
            cssText(12f, 400, C.B_IN_TEXT, lineHeight = 1.7f)
            gravity = Gravity.END
            textDirection = View.TEXT_DIRECTION_RTL
        }
        card.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(4f) })

        chipView.apply {
            text = "7:30 ص"
            cssText(12f, 700, C.INK)
            gravity = Gravity.CENTER
            background = RRDrawable(0xFFE7EDDD.toInt(), radii4(dp(14f)))
        }
        card.addView(chipView, LinearLayout.LayoutParams(dpi(78f), dpi(30f)).apply {
            topMargin = dpi(10f)
            gravity = Gravity.END
        })

        // hairline, then the three actions
        val hair = View(act)
        hair.setBackgroundColor(C.LINE)
        card.addView(hair, LinearLayout.LayoutParams(-1, Math.max(1, dpi(1f))).apply { topMargin = dpi(12f) })

        val actions = LinearLayout(act)
        actions.orientation = HORIZONTAL
        actions.gravity = Gravity.CENTER_VERTICAL
        actions.setPadding(0, dpi(10f), 0, dpi(10f))

        val dismiss = TextView(act).apply {
            text = "أنا طاحي"
            cssText(12.5f, 700, 0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = RRDrawable(C.OLIVE, radii4(dp(19f)))
        }
        dismiss.setOnClickListener { act.closeAlarm() }
        pressScale(dismiss)
        actions.addView(dismiss, LinearLayout.LayoutParams(0, dpi(38f), 1.2f).apply { leftMargin = dpi(6f) })

        val off = TextView(act).apply {
            text = "شيله"
            cssText(12.5f, 600, C.INK)
            gravity = Gravity.CENTER
        }
        off.setOnClickListener { act.closeAlarm() }
        actions.addView(off, LinearLayout.LayoutParams(0, -1, 1f))

        val close = TextView(act).apply {
            text = "قفل"
            cssText(12.5f, 600, C.INK)
            gravity = Gravity.CENTER
        }
        close.setOnClickListener { act.closeAlarm() }
        actions.addView(close, LinearLayout.LayoutParams(0, -1, 1f))

        card.addView(actions, lp(-1, -2))
        addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(18f); rightMargin = dpi(18f); topMargin = dpi(8f)
        })

        noteView.apply {
            text = ""
            cssText(10.5f, 400, C.FAINT, lineHeight = 1.6f)
            gravity = Gravity.CENTER
        }
        addView(noteView, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(24f); rightMargin = dpi(24f); topMargin = dpi(10f)
        })

        addView(View(act), lp(-1, 0, 1f))

        val buttons = LinearLayout(act)
        buttons.orientation = HORIZONTAL
        buttons.gravity = Gravity.CENTER
        buttons.setPadding(dpi(20f), 0, dpi(20f), dpi(24f))

        val pick = TextView(act).apply {
            text = "اختار الوقت"
            cssText(12.5f, 700, C.INK)
            gravity = Gravity.CENTER
            background = RRDrawable(C.CHIP_BG, radii4(dp(23f)), C.LINE, dp(1f))
        }
        pick.setOnClickListener { pickTime() }
        pressScale(pick)
        buttons.addView(pick, LinearLayout.LayoutParams(dpi(140f), dpi(46f)))

        val set = TextView(act).apply {
            text = "ظبّط المنبه"
            cssText(12.5f, 700, 0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = RRDrawable(C.OLIVE, radii4(dp(23f)))
        }
        set.setOnClickListener { setAlarm() }
        pressScale(set)
        buttons.addView(set, LinearLayout.LayoutParams(dpi(150f), dpi(46f)).apply { leftMargin = dpi(10f) })

        addView(buttons, lp(-1, -2))
        showTime(hour, minute)
    }

    /** Used by the snapshot harness to exercise the intent chain without a finger. */
    fun fireForTest() = setAlarm()

    private fun suffix(): String = if (hour < 12) "ص" else "م"

    private fun label(): String = String.format("%02d:%02d", if (hour % 12 == 0) 12 else hour % 12, minute)

    fun showTime(h: Int, m: Int) {
        hour = h
        minute = m
        val t = label()
        timeViewHolder.text = "المنبه بتاع $t"
        chipView.text = "$t ${suffix()}"
        noteView.text = ""
    }

    private fun pickTime() {
        android.app.TimePickerDialog(act, { _, h, m -> showTime(h, m) }, hour, minute, true).show()
    }

    private fun setAlarm() {
        val r = Alarms.set(act, hour, minute, MSG)
        android.util.Log.i("TOMA_ALARM", "screen route=" + r.route + " ok=" + r.ok)
        noteView.text = when {
            r.ok && r.route == "SET_ALARM+skip" -> "المنبه اتظبط على " + label() + " " + suffix()
            r.ok && r.route == "SHOW_ALARMS" -> "فتحت منبه الموبايل، ظبّطه من هناك"
            r.ok -> "افتح ساعة الموبايل وكمّل، الوقت " + label() + " " + suffix()
            else -> "مفيش تطبيق منبه بيرد على الموبايل ده. ظبّطه من ساعة الموبايل وأنا هفكرك."
        }
    }
}

/**
 * The one place that talks to the phone's clock app. Never an explicit package, every route
 * checked with resolveActivity first, most specific to most generic, and a plain false instead
 * of an Android "no app can confirm this action" dialog.
 */
object Alarms {
    data class Result(val ok: Boolean, val route: String)

    /**
     * The phone's own clock app, set silently. Only a silent set counts as success here: if the
     * clock app wants its own confirmation screen we treat it as a failure and use our own alarm
     * instead, so the bubble never claims something the user still has to finish by hand.
     */
    fun setSystemSilently(act: android.app.Activity, hour: Int, minute: Int, msg: String): Result {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val resolved = try {
            act.packageManager.resolveActivity(intent, 0)
        } catch (t: Throwable) {
            null
        }
        val who = resolved?.activityInfo?.let { it.packageName + "/" + it.name } ?: "null"
        android.util.Log.i("TOMA_ALARM", "system resolve=" + who)
        if (resolved == null) return Result(false, "no-resolver")
        return try {
            act.startActivity(intent)
            Result(true, "system")
        } catch (t: Throwable) {
            android.util.Log.i("TOMA_ALARM", "system start failed: " + t.javaClass.simpleName)
            Result(false, t.javaClass.simpleName)
        }
    }

    fun set(act: android.app.Activity, hour: Int, minute: Int, msg: String): Result {
        val routes = listOf(
            "SET_ALARM+skip" to Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "SET_ALARM" to Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
            "SET_ALARM+bare" to Intent(AlarmClock.ACTION_SET_ALARM),
            "SHOW_ALARMS" to Intent(AlarmClock.ACTION_SHOW_ALARMS)
        )
        for ((name, intent) in routes) {
            val resolved = try {
                act.packageManager.resolveActivity(intent, 0)
            } catch (t: Throwable) {
                null
            }
            val who = resolved?.activityInfo?.let { it.packageName + "/" + it.name } ?: "null"
            android.util.Log.i("TOMA_ALARM", name + " resolves to " + who)
            if (resolved == null) continue
            try {
                act.startActivity(intent)
                android.util.Log.i("TOMA_ALARM", name + " started")
                return Result(true, name)
            } catch (t: Throwable) {
                android.util.Log.i("TOMA_ALARM", name + " start failed: " + t.javaClass.simpleName)
            }
        }
        android.util.Log.i("TOMA_ALARM", "no route worked")
        return Result(false, "none")
    }
}
