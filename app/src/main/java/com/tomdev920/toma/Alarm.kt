package com.tomdev920.toma

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.AlarmClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Toma's face: the cut-out head itself, no circle, no frame. */
class RoundFace(ctx: android.content.Context) : View(ctx) {
    private var bmp: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        // one decode for the whole process, shared by every avatar and the header
        bmp = Bitmaps.face(ctx)
    }

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // fit the whole head inside the box, keeping its shape; nothing is clipped
        val s = Math.min(w / b.width, h / b.height)
        val dw = b.width * s
        val dh = b.height * s
        canvas.drawBitmap(b, null, RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), p)
    }
}

/**
 * "المنبه توما جمبك", design 1: the card with Toma's face at its corner, the time and the
 * message inside it, and the three actions under a hairline.
 *
 * The whole page scrolls, so a long list of alarms is reachable instead of running off the
 * bottom of the screen.
 */
class AlarmScreen(private val act: MainActivity) : ScrollView(act) {

    private val col = LinearLayout(act)
    private val listBox = LinearLayout(act)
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
        col.orientation = LinearLayout.VERTICAL
        listBox.orientation = LinearLayout.VERTICAL
        background = AppBgDrawable()
        isFillViewport = true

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
        col.addView(top, lp(-1, dpi(56f)))

        // the card
        val card = LinearLayout(act)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dpi(16f), dpi(14f), dpi(16f), 0)
        card.background = RRDrawable(
            C.SURFACE, radii4(dp(22f)), C.LINE, dp(1f), C.FIELD_SHADOW, dp(18f), dp(6f)
        )

        val head = LinearLayout(act)
        head.orientation = LinearLayout.HORIZONTAL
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
        actions.orientation = LinearLayout.HORIZONTAL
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
        // «شيله» used to only close the page. Now it takes the alarm set for the time on the
        // card out of the store and cancels it, and says so.
        off.setOnClickListener { removeAtShownTime() }
        actions.addView(off, LinearLayout.LayoutParams(0, -1, 1f))

        val close = TextView(act).apply {
            text = "قفل"
            cssText(12.5f, 600, C.INK)
            gravity = Gravity.CENTER
        }
        close.setOnClickListener { act.closeAlarm() }
        actions.addView(close, LinearLayout.LayoutParams(0, -1, 1f))

        card.addView(actions, lp(-1, -2))
        col.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(18f); rightMargin = dpi(18f); topMargin = dpi(8f)
        })

        noteView.apply {
            text = ""
            cssText(10.5f, 400, C.FAINT, lineHeight = 1.6f)
            gravity = Gravity.CENTER
        }
        col.addView(noteView, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(24f); rightMargin = dpi(24f); topMargin = dpi(10f)
        })

        val buttons = LinearLayout(act)
        buttons.orientation = LinearLayout.HORIZONTAL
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

        col.addView(buttons, lp(-1, -2))

        val listTitle = TextView(act).apply {
            text = "المنبهات المتظبطة"
            cssText(11f, 700, C.FAINT)
            gravity = Gravity.END
            textDirection = View.TEXT_DIRECTION_RTL
        }
        col.addView(listTitle, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(26f); rightMargin = dpi(26f); topMargin = dpi(18f)
        })
        col.addView(listBox, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dpi(18f); rightMargin = dpi(18f); topMargin = dpi(6f); bottomMargin = dpi(28f)
        })

        addView(col, LayoutParams(-1, -2))
        refreshList()
        showTime(hour, minute)
    }

    private fun dayName(dow: Int): String = when (dow) {
        0 -> "كل يوم"
        1 -> "الأحد"
        2 -> "الاتنين"
        3 -> "الثلاثاء"
        4 -> "الأربع"
        5 -> "الخميس"
        6 -> "الجمعة"
        7 -> "السبت"
        else -> "مرة واحدة"
    }

    /** «شيله» on the card: drop the alarm that is set for the time the card shows. */
    private fun removeAtShownTime() {
        val item = AlarmStore.atTime(act, hour, minute)
        if (item == null) {
            noteView.text = "مفيش منبه متظبط على " + label() + " " + suffix()
            Log.i("TOMA_ALARM", "screen remove: nothing at " + hour + ":" + minute)
            return
        }
        AlarmScheduler.cancel(act, item)
        AlarmStore.remove(act, item.id)
        noteView.text = "شيلت منبه " + label() + " " + suffix()
        Log.i("TOMA_ALARM", "screen remove id=" + item.id + " at " + hour + ":" + minute +
            " left=" + AlarmStore.all(act).count { it.enabled })
        refreshList()
    }

    /** Every alarm that is set, oldest first, with a way to drop each one. */
    fun refreshList() {
        listBox.removeAllViews()
        val items = AlarmStore.all(act).filter { it.enabled }.sortedBy { it.hour * 60 + it.minute }
        Log.i("TOMA_ALARM", "list rows=" + items.size)
        Log.i("TOMA_ALARM", "store=" + AlarmStore.all(act).joinToString(";") {
            "id=" + it.id + " " + String.format("%02d:%02d", it.hour, it.minute) + " dow=" + it.dow +
                " on=" + it.enabled
        })
        if (items.isEmpty()) {
            val empty = TextView(act).apply {
                text = "مفيش منبهات متظبطة"
                cssText(11.5f, 400, C.FAINT)
                gravity = Gravity.CENTER
            }
            listBox.addView(empty, LinearLayout.LayoutParams(-1, dpi(40f)))
            return
        }
        for (item in items) {
            val row = LinearLayout(act)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = RRDrawable(C.SURFACE, radii4(dp(16f)), C.LINE, dp(1f))
            row.setPadding(dpi(12f), dpi(10f), dpi(12f), dpi(10f))

            val drop = TextView(act).apply {
                text = "شيل"
                cssText(10.5f, 600, 0xFF7A4A32.toInt())
                gravity = Gravity.CENTER
            }
            drop.setOnClickListener {
                Log.i("TOMA_ALARM", "tap remove id=" + item.id)
                AlarmScheduler.cancel(act, item)
                AlarmStore.remove(act, item.id)
                Log.i("TOMA_ALARM", "removed id=" + item.id)
                refreshList()
            }
            row.addView(drop, LinearLayout.LayoutParams(dpi(46f), dpi(30f)))

            val when_ = TextView(act).apply {
                text = dayName(item.dow)
                cssText(10.5f, 400, C.FAINT)
                gravity = Gravity.END
                textDirection = View.TEXT_DIRECTION_RTL
            }
            row.addView(when_, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dpi(10f) })

            val time = TextView(act).apply {
                text = String.format("%02d:%02d", item.hour, item.minute)
                cssText(14f, 800, C.INK)
            }
            row.addView(time, LinearLayout.LayoutParams(-2, -2))

            listBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dpi(6f) })
        }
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
        // our own alarm first: it is the one we can list and prove
        AlarmNotifier.ensureChannel(act)
        val item = AlarmStore.add(act, hour, minute, MSG, -1)
        val r = AlarmScheduler.schedule(act, item)
        Log.i("TOMA_ALARM", "screen add id=" + item.id + " at=" + r.at +
            " exact=" + r.exact + " notify=" + r.notifyOk)
        if (r.at > 0L) {
            noteView.text = if (r.notifyOk) {
                "المنبه اتظبط على " + label() + " " + suffix()
            } else {
                // never claim a ring we cannot deliver: ask for the permission instead
                act.ensureNotifPermission()
                "المنبه اتظبط على " + label() + " " + suffix() +
                    "، بس محتاج تسمح بالإشعارات عشان يرن"
            }
        } else {
            val sysR = Alarms.set(act, hour, minute, MSG)
            Log.i("TOMA_ALARM", "screen fallback route=" + sysR.route + " ok=" + sysR.ok)
            noteView.text = if (sysR.ok) "المنبه اتظبط على " + label() + " " + suffix() + " في ساعة الموبايل"
            else "مفيش تطبيق منبه بيرد على الموبايل ده. ظبّطه من ساعة الموبايل وأنا هفكرك."
        }
        refreshList()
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
        Log.i("TOMA_ALARM", "system resolve=" + who)
        if (resolved == null) return Result(false, "no-resolver")
        return try {
            act.startActivity(intent)
            Result(true, "system")
        } catch (t: Throwable) {
            Log.i("TOMA_ALARM", "system start failed: " + t.javaClass.simpleName)
            Result(false, t.javaClass.simpleName)
        }
    }

    fun set(act: android.app.Activity, hour: Int, minute: Int, msg: String): Result {
        // Only routes that really carry the time count as a set. A bare SET_ALARM opens the
        // clock app on its own default time, so it is reported as "opened", not "set".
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
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        )
        for ((name, intent) in routes) {
            val resolved = try {
                act.packageManager.resolveActivity(intent, 0)
            } catch (t: Throwable) {
                null
            }
            val who = resolved?.activityInfo?.let { it.packageName + "/" + it.name } ?: "null"
            Log.i("TOMA_ALARM", name + " resolves to " + who)
            if (resolved == null) continue
            try {
                act.startActivity(intent)
                Log.i("TOMA_ALARM", name + " started")
                return Result(true, name)
            } catch (t: Throwable) {
                Log.i("TOMA_ALARM", name + " start failed: " + t.javaClass.simpleName)
            }
        }
        Log.i("TOMA_ALARM", "no route worked")
        return Result(false, "none")
    }
}
