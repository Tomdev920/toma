package com.tomdev920.toma

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(w, h, weight)

private fun margins(lp: ViewGroup.MarginLayoutParams, l: Float, t: Float, r: Float, b: Float) {
    lp.setMargins(dpi(l), dpi(t), dpi(r), dpi(b))
}

/** A view that draws in CSS px units inside its own box. */
class IconView(ctx: Context, private val cssW: Float, private val cssH: Float, private val block: (Canvas, Paint) -> Unit) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        setWillNotDraw(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(dpi(cssW), dpi(cssH))
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(width / cssW, height / cssH)
        block(canvas, p)
        canvas.restore()
    }
}

class BatteryView(ctx: Context, private val color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(1f)
        p.color = color
        r.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f))
        canvas.drawRoundRect(r, dp(2.5f), dp(2.5f), p)
        p.style = Paint.Style.FILL
        val right = w - dp(1f) - dp(1.6f)
        val left = right - dp(9f)
        r.set(left, dp(1f) + dp(1.6f), right, h - dp(1f) - dp(1.6f))
        canvas.drawRoundRect(r, dp(1f), dp(1f), p)
    }
}

fun statusRow(ctx: Context, textColor: Int, batColor: Int): FrameLayout {
    val row = FrameLayout(ctx)
    val t = TextView(ctx).apply {
        text = "9:41"
        cssText(11f, 600, textColor)
    }
    row.addView(t, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
    val bat = BatteryView(ctx, batColor)
    row.addView(bat, FrameLayout.LayoutParams(dpi(17f), dpi(9f), Gravity.END or Gravity.CENTER_VERTICAL))
    row.setPadding(dpi(24f), 0, dpi(24f), 0)
    return row
}

fun homeIndicator(ctx: Context): FrameLayout {
    val wrap = FrameLayout(ctx)
    val pill = View(ctx)
    pill.background = RRDrawable(C.HOME_IND, radii4(dp(2f)))
    wrap.addView(pill, FrameLayout.LayoutParams(dpi(112f), dpi(4f), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
        topMargin = dpi(8f)
    })
    return wrap
}

class TypingDotsView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private var anim: android.animation.ValueAnimator? = null

    init {
        setWillNotDraw(false)
        anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100
            repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener {
                t = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(dpi(5f * 3 + 4f * 2), dpi(5f))
    }

    override fun onDraw(canvas: Canvas) {
        val d = dp(5f)
        val gap = dp(4f)
        p.color = C.DOT_IDLE
        for (i in 0 until 3) {
            val phase = (t - i * 0.15f + 1f) % 1f
            val k = if (phase < 0.3f) phase / 0.3f else if (phase < 0.6f) 1f - (phase - 0.3f) / 0.3f else 0f
            val alpha = (0.35f + 0.65f * k)
            val dy = -dp(2f) * k
            p.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            val cx = i * (d + gap) + d / 2f
            canvas.drawCircle(cx, d / 2f + dy, d / 2f, p)
        }
        p.alpha = 255
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        super.onDetachedFromWindow()
    }
}

/** The 30x30 round button used for the home menu and the chat back arrow. */
internal fun roundButton(ctx: Context, bg: Int, border: Int, borderW: Float, icon: View): FrameLayout {
    val b = FrameLayout(ctx)
    b.background = RRDrawable(bg, radii4(dp(15f)), border, dp(borderW))
    b.addView(icon, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
    return b
}

/** The page's own SVG geometry, as vectors, so the icons are the page's icons. */
fun iconImage(ctx: Context, res: Int, sizeDp: Float): ImageView {
    val v = ImageView(ctx)
    v.setImageResource(res)
    v.layoutParams = LinearLayout.LayoutParams(dpi(sizeDp), dpi(sizeDp))
    return v
}

fun menuIcon(ctx: Context): View = iconImage(ctx, R.drawable.ic_menu, 14f)

fun backIcon(ctx: Context): View = iconImage(ctx, R.drawable.ic_back, 14f)

fun micIcon(ctx: Context): View = iconImage(ctx, R.drawable.ic_mic, 16f)

fun sendIcon(ctx: Context): View = iconImage(ctx, R.drawable.ic_send, 16f)

fun chatInput(ctx: Context): EditText {
    val e = EditText(ctx)
    e.background = null
    e.hint = "اكتب رسالتك…"
    e.setHintTextColor(C.FAINT)
    e.setTextColor(C.INK)
    e.cssText(13.5f, 400, C.INK)
    e.inputType = InputType.TYPE_CLASS_TEXT
    e.isSingleLine = true
    e.setPadding(dpi(14f), 0, 0, 0)
    e.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(13.5f))
    e.gravity = Gravity.CENTER_VERTICAL or Gravity.START
    return e
}

/** The white 48px pill with the input, the attach button, the mic and the send button —
 *  plus the two little popovers the page shows above it: the mic message and the attached
 *  picture. */
class Dock(
    val wrap: LinearLayout,
    val status: TextView,
    val pending: LinearLayout,
    val pendingImg: ImageView,
    val mic: View,
    val att: View
) {
    fun say(msg: String?) {
        if (msg.isNullOrEmpty()) {
            status.visibility = View.GONE
        } else {
            status.text = msg
            status.visibility = View.VISIBLE
        }
    }

    fun setPending(bmp: android.graphics.Bitmap?) {
        if (bmp == null) {
            pending.visibility = View.GONE
            pendingImg.setImageDrawable(null)
        } else {
            pendingImg.setImageBitmap(bmp)
            pending.visibility = View.VISIBLE
        }
    }
}

fun dock(
    ctx: Context,
    input: EditText,
    onSend: () -> Unit,
    onMic: () -> Unit,
    onAttach: () -> Unit,
    onClearPending: () -> Unit
): Dock {
    val wrap = LinearLayout(ctx)
    wrap.orientation = LinearLayout.VERTICAL
    wrap.setPadding(dpi(20f), dpi(8f), dpi(20f), 0)

    // .mic-say — the little dark bubble above the field
    val status = TextView(ctx)
    status.cssText(10.5f, 400, 0xFFF6F3EA.toInt(), lineHeight = 1.5f)
    status.setPadding(dpi(9f), dpi(5f), dpi(9f), dpi(5f))
    status.background = RRDrawable(C.DARK, radii4(dp(10f)))
    status.maxWidth = dpi(230f).toInt()
    status.visibility = View.GONE
    wrap.addView(status, LinearLayout.LayoutParams(-2, -2).apply {
        gravity = Gravity.END
        bottomMargin = dpi(6f)
    })

    // .pending — the attached picture, with its remove cross
    val pending = LinearLayout(ctx)
    pending.orientation = LinearLayout.HORIZONTAL
    pending.gravity = Gravity.CENTER_VERTICAL
    pending.setPadding(dpi(6f), dpi(5f), dpi(6f), dpi(5f))
    pending.background = RRDrawable(0xEBFFFFFF.toInt(), radii4(dp(12f)), 0x1F1C1B17, dp(1f))
    val pendingImg = ImageView(ctx)
    pendingImg.scaleType = ImageView.ScaleType.CENTER_CROP
    pending.addView(pendingImg, LinearLayout.LayoutParams(dpi(38f), dpi(38f)))
    val cross = TextView(ctx)
    cross.text = "×"
    cross.cssText(13f, 600, C.MUTED)
    cross.gravity = Gravity.CENTER
    cross.setPadding(dpi(4f), 0, dpi(4f), 0)
    cross.setOnClickListener { onClearPending() }
    pending.addView(cross, LinearLayout.LayoutParams(-2, -2))
    pending.visibility = View.GONE
    wrap.addView(pending, LinearLayout.LayoutParams(-2, -2).apply {
        gravity = Gravity.END
        bottomMargin = dpi(6f)
    })

    val field = LinearLayout(ctx)
    field.orientation = LinearLayout.HORIZONTAL
    field.gravity = Gravity.CENTER_VERTICAL
    field.setPadding(dpi(6f), 0, dpi(6f), 0)
    field.background = RRDrawable(
        C.SURFACE, radii4(dp(24f)), C.FIELD_BORDER, dp(1f), C.FIELD_SHADOW, dp(22f), dp(8f)
    )

    field.addView(input, LinearLayout.LayoutParams(0, -1, 1f))

    val att = FrameLayout(ctx)
    att.addView(iconImage(ctx, R.drawable.ic_attach, 16f), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
    att.setOnClickListener { onAttach() }
    pressScale(att)
    field.addView(att, LinearLayout.LayoutParams(dpi(32f), -1))

    val mic = FrameLayout(ctx)
    mic.addView(micIcon(ctx), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
    mic.setOnClickListener { onMic() }
    pressScale(mic)
    field.addView(mic, LinearLayout.LayoutParams(dpi(32f), -1))

    val send = FrameLayout(ctx)
    send.background = RRDrawable(C.OLIVE, radii4(dp(18f)))
    send.addView(sendIcon(ctx), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
    send.setOnClickListener { onSend() }
    field.addView(send, LinearLayout.LayoutParams(dpi(36f), dpi(36f)))

    wrap.addView(field, LinearLayout.LayoutParams(-1, dpi(48f)))
    return Dock(wrap, status, pending, pendingImg, mic, att)
}

/** .say — the small pill under a reply that reads it out loud. */
fun sayButton(ctx: Context, onClick: (TextView) -> Unit): TextView {
    val b = TextView(ctx)
    b.text = "اسمع"
    b.tag = "say"
    b.cssText(10f, 400, C.SAY_TEXT, lineHeight = 1.2f)
    b.setPadding(dpi(8f), dpi(3f), dpi(8f), dpi(3f))
    b.background = RRDrawable(0xB3FFFFFF.toInt(), radii4(dp(99f)), 0x1F1C1B17, dp(1f))
    b.setOnClickListener { onClick(b) }
    return b
}

fun bubbleBackground(mine: Boolean): RRDrawable {
    return if (mine) {
        RRDrawable(C.B_OUT_BG, radii4(dp(17f), dp(17f), dp(17f), dp(6f)), C.B_OUT_BG, dp(1f), C.B_OUT_SHADOW, dp(10f), dp(3f))
    } else {
        RRDrawable(C.B_IN_BG, radii4(dp(17f), dp(17f), dp(6f), dp(17f)), C.B_IN_BORDER, dp(1f), C.B_IN_SHADOW, dp(8f), dp(2f))
    }
}

fun bubble(ctx: Context, text: String, mine: Boolean): TextView {
    val t = TextView(ctx)
    t.text = text
    t.cssText(13.5f, 400, if (mine) C.B_OUT_TEXT else C.B_IN_TEXT, lineHeight = 1.8f)
    t.setPadding(dpi(12f), dpi(9f), dpi(12f), dpi(9f))
    t.background = bubbleBackground(mine)
    t.textDirection = View.TEXT_DIRECTION_RTL
    // long answers wrap instead of running off the side of the screen
    t.maxWidth = (ctx.resources.displayMetrics.widthPixels * 0.74f).toInt()
    return t
}

fun bubbleRow(ctx: Context, child: View, mine: Boolean): LinearLayout {
    val row = LinearLayout(ctx)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.TOP or (if (mine) Gravity.END else Gravity.START)
    if (!mine) {
        // the small Toma face beside his bubbles, aligned to the top of the bubble
        val av = RoundFace(ctx)
        row.addView(av, LinearLayout.LayoutParams(dpi(26f), dpi(26f)).apply {
            topMargin = dpi(2f)
            leftMargin = dpi(6f)
        })
    }
    row.addView(child, LinearLayout.LayoutParams(-2, -2))
    return row
}

/** Doyouni's linksCard(), carried over: three pills, same sizes, colours and icons. */
fun pressScale(v: View, scale: Float = 0.97f) {
    v.setOnTouchListener { view, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> view.animate().scaleX(scale).scaleY(scale).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
        }
        false
    }
}

private class LinkItem(val label: String, val url: String, val bg: Int, val icon: Int)

fun linksCard(ctx: Context, onOpen: (String) -> Unit): LinearLayout {
    val box = LinearLayout(ctx)
    box.orientation = LinearLayout.VERTICAL
    val items = listOf(
        LinkItem("البورتفوليو", "https://tamer.is-a-good.dev/", 0xFF3D5A78.toInt(), R.drawable.ic_globe),
        LinkItem("جيتهاب", "https://github.com/Tomdev920", 0xFF1F2933.toInt(), R.drawable.ic_github),
        LinkItem("صفحة التطبيقات", "https://tomdev920.github.io/tamer-apps/", 0xFF6B7F94.toInt(), R.drawable.ic_apps)
    )
    items.forEachIndexed { idx, item ->
        val pill = LinearLayout(ctx)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setPadding(dpi(12f), 0, dpi(12f), 0)
        pill.background = RRDrawable(item.bg, radii4(dp(17.6f)), 0, 0f, 0x241F2933, dp(4f), 0f)

        val icon = ImageView(ctx)
        icon.setImageResource(item.icon)
        icon.setColorFilter(C.SURFACE)
        pill.addView(icon, LinearLayout.LayoutParams(dpi(16f), dpi(16f)).apply { marginEnd = dpi(8.8f) })

        val label = TextView(ctx)
        label.text = item.label
        label.cssText(11.8f, 600, C.SURFACE)
        label.textDirection = View.TEXT_DIRECTION_RTL
        pill.addView(label, LinearLayout.LayoutParams(0, -2, 1f))

        val arrow = TextView(ctx)
        arrow.text = "↗"
        arrow.cssText(12.5f, 700, 0xCCFFFFFF.toInt())
        pill.addView(arrow, LinearLayout.LayoutParams(-2, -2))

        pill.setOnClickListener { onOpen(item.url) }
        pressScale(pill, 0.97f)
        box.addView(pill, LinearLayout.LayoutParams(-1, dpi(35.2f)).apply {
            bottomMargin = if (idx < items.lastIndex) dpi(6.4f) else 0
        })
    }
    return box
}

/** Home screen — direction 1 of the page. */
class HomeScreen(private val act: MainActivity) : LinearLayout(act) {

    val charView = CharView(act)
    lateinit var input: EditText
        private set
    lateinit var dockObj: Dock
        private set
    private val chipViews = ArrayList<TextView>()
    private var contChip: TextView? = null
    lateinit var markView: TextView
        private set
    lateinit var copyView: LinearLayout
        private set
    lateinit var chipsView: LinearLayout
    lateinit var dockView: LinearLayout
        private set

    private var topInset = 0

    init {
        orientation = VERTICAL

        val top = FrameLayout(act)
        val mark = TextView(act).apply {
            text = "TOMA"
            cssText(15.5f, 800, C.INK, letterSpacingPx = -0.3f)
        }
        markView = mark
        top.addView(mark, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
        val menu = roundButton(act, C.CHIP_BG, C.LINE, 1f, menuIcon(act))
        menu.setOnClickListener { act.openAlarm() }
        pressScale(menu)
        top.addView(menu, FrameLayout.LayoutParams(dpi(30f), dpi(30f), Gravity.END or Gravity.CENTER_VERTICAL))
        top.setPadding(dpi(24f), 0, dpi(24f), 0)
        addView(top, lp(-1, dpi(44f)))

        // .hero
        val hero = FrameLayout(act)
        hero.setPadding(0, dpi(6f), 0, 0)
        val glow = View(act)
        glow.background = GlowDrawable()
        hero.addView(glow, FrameLayout.LayoutParams(dpi(380f), dpi(380f), Gravity.CENTER))

        val stage = FrameLayout(act)
        val shadow = View(act)
        shadow.background = EllipseGlowDrawable(74, 60, 40, 0.30f, 0.11f, 0.45f)
        stage.addView(shadow, FrameLayout.LayoutParams(dpi(140f), dpi(17f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = -dpi(5f)
        })
        hero.addView(stage, FrameLayout.LayoutParams(dpi(252f), dpi(302f), Gravity.CENTER))
        charView.slotWidthDp = 252f
        // exactly as it was before 3.30: a fixed 302dp view, drawn at its own size
        hero.addView(charView, FrameLayout.LayoutParams(-1, dpi(302f), Gravity.CENTER))
        hero.clipChildren = false
        addView(hero, lp(-1, 0, 1f))

        // .copy
        val copy = LinearLayout(act)
        copy.orientation = VERTICAL
        copy.gravity = Gravity.CENTER_HORIZONTAL
        copy.setPadding(dpi(30f), 0, dpi(30f), 0)
        val h1 = TextView(act).apply {
            text = "إزيك يا تامر"
            cssText(25f, 800, C.INK, lineHeight = 1.35f, letterSpacingPx = -0.5f)
            gravity = Gravity.CENTER
        }
        copy.addView(h1, lp(-1, -2))
        val sub = TextView(act).apply {
            text = "أنا توم. اسألني أي حاجة، أو اختار من تحت."
            cssText(12.5f, 400, C.MUTED, lineHeight = 1.7f)
            gravity = Gravity.CENTER
        }
        copy.addView(sub, lp(-1, -2).apply { topMargin = dpi(6f) })
        copyView = copy
        addView(copy, lp(-1, -2))

        // .chips
        val chips = LinearLayout(act)
        chips.orientation = HORIZONTAL
        chips.gravity = Gravity.CENTER_HORIZONTAL
        // leave a lane at the right edge for the floating face capsule on home
        chips.setPadding(dpi(20f), dpi(15f), dpi(58f), 0)
        val data = listOf(
            "فكرة مشروع" to "عايز فكرة مشروع",
            "لخّص يومي" to "لخّص يومي",
            "اشرحلي حاجة" to "اشرحلي حاجة"
        )
        data.forEachIndexed { i, pair ->
            val chip = TextView(act)
            chip.text = pair.first
            chip.cssText(11.5f, 600, if (i == 0) C.CHIP_ON_TEXT else C.CHIP_TEXT)
            chip.setPadding(dpi(13f), dpi(8f), dpi(13f), dpi(8f))
            chip.background = chipBg(i == 0)
            chip.setOnClickListener { act.openChat(pair.second) }
            val p = lp(-2, -2)
            p.setMargins(dpi(3.5f), 0, dpi(3.5f), 0)
            chips.addView(chip, p)
            chipViews.add(chip)
        }
        // «كمل شات» — the fourth chip, only when there is an old thread to go back to
        val cont = TextView(act)
        cont.text = "كمل شات"
        cont.cssText(11.5f, 600, C.CHIP_TEXT)
        cont.setPadding(dpi(13f), dpi(8f), dpi(13f), dpi(8f))
        cont.background = chipBg(false)
        cont.setOnClickListener { act.continueChat() }
        val cp = lp(-2, -2)
        cp.setMargins(dpi(3.5f), 0, dpi(3.5f), 0)
        chips.addView(cont, cp)
        contChip = cont
        chipsView = chips
        addView(chips, lp(-1, -2))

        input = chatInput(act)
        dockObj = dock(act, input, { act.submitFrom(input) }, { act.onMicClick(true) },
            { act.pickImage() }, { act.clearPendingImage() })
        val d = dockObj.wrap
        dockView = d
        addView(d, lp(-1, -2))

        addView(homeIndicator(act), lp(-1, dpi(24f)))
    }

    /** syncCont(): «كمل شات» appears only when the phone still has an old thread. */
    fun setContinue(on: Boolean) {
        contChip?.visibility = if (on) View.VISIBLE else View.GONE
    }

    fun applyTopInset(px: Int) {
        if (px == topInset) return
        topInset = px
        setPadding(0, px, 0, 0)
        requestLayout()
    }

    private fun chipBg(on: Boolean): RRDrawable =
        if (on) RRDrawable(C.DARK, radii4(dp(99f)), C.DARK, dp(1f))
        else RRDrawable(C.CHIP_BG, radii4(dp(99f)), C.CHIP_BORDER, dp(1f))

    /** Keyboard up: the copy and chips step aside so the character keeps its full height. */
    fun setCompact(on: Boolean) {
        android.util.Log.i("TOMA", "home setCompact=" + on)
        val v = if (on) View.GONE else View.VISIBLE
        copyView.visibility = v
        chipsView.visibility = v
    }

    fun setChipSelected(index: Int) {
        chipViews.forEachIndexed { i, chip ->
            chip.background = chipBg(i == index)
            chip.setTextColor(if (i == index) C.CHIP_ON_TEXT else C.CHIP_TEXT)
        }
    }
}

/** Chat screen — direction 3 of the page. */
class ChatScreen(private val act: MainActivity) : LinearLayout(act) {

    val charView = CharView(act)
    lateinit var input: EditText
        private set
    lateinit var dockObj: Dock
        private set
    val threadInner = LinearLayout(act)
    /** the page's thread scroll: any real activity brings the walk back */
    var onScroll: (() -> Unit)? = null
    private val threadScroll = ScrollView(act)
    private val presence = TextView(act)
    private val presenceDot = View(act)
    private val whoRow = LinearLayout(act)
    private val bandSlot = FrameLayout(act)
    private val band = FrameLayout(act)
    private val bandShadow = View(act)
    var bandHeightDp = 252f
        private set
    private var topInset = 0
    private var bandApplied = false

    init {
        orientation = VERTICAL

        // .band
        band.setPadding(0, topInset, 0, 0)
        band.background = VGradientDrawable(intArrayOf(C.BAND1, C.BAND2, C.BAND3), floatArrayOf(0f, 0.58f, 1f))

        bandShadow.background = EllipseGlowDrawable(56, 64, 44, 0.30f, 0.12f, 0.46f)
        bandShadow.alpha = 0f
        bandSlot.addView(bandShadow, FrameLayout.LayoutParams(dpi(98f), dpi(15f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dpi(2f)
        })
        charView.bandInOnSwitch = true
        // the page lets the figure overflow its slot (.band-slot has no overflow rule), so a
        // frame that reaches above the slot's top edge is not sliced off here either
        bandSlot.clipChildren = false
        bandSlot.addView(charView, FrameLayout.LayoutParams(-1, -1))
        band.addView(bandSlot, FrameLayout.LayoutParams(-1, dpi(252f - 76f), Gravity.BOTTOM).apply {
            bottomMargin = dpi(14f)
        })

        // .band-top
        whoRow.orientation = HORIZONTAL
        whoRow.gravity = Gravity.CENTER_VERTICAL
        val who = LinearLayout(act)
        who.orientation = VERTICAL
        val title = TextView(act).apply {
            text = "TOMA"
            cssText(19f, 800, C.WHO_TITLE, lineHeight = 1.15f, letterSpacingPx = -0.4f)
            includeFontPadding = false
        }
        who.addView(title, lp(-2, -2))
        val sub = LinearLayout(act)
        sub.orientation = HORIZONTAL
        sub.gravity = Gravity.CENTER_VERTICAL
        presenceDot.background = RRDrawable(C.DOT_ONLINE, radii4(dp(3f)))
        sub.addView(presenceDot, LinearLayout.LayoutParams(dpi(5f), dpi(5f)).apply { marginEnd = dpi(5f) })
        presence.text = "متصل دلوقتي"
        presence.cssText(9.5f, 400, C.WHO_SUB, lineHeight = 1.35f)
        // keep the font padding: without it the descenders of «دلوقتي» get sliced off
        presence.includeFontPadding = true
        presence.maxLines = 1
        presence.ellipsize = android.text.TextUtils.TruncateAt.END
        sub.addView(presence, lp(-2, -2))
        who.addView(sub, lp(-2, -2))
        // the face sits immediately beside the name, and the pair is one unit
        val face = RoundFace(act)
        val head = LinearLayout(act)
        head.orientation = HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(who, LinearLayout.LayoutParams(-2, -2))
        head.addView(face, LinearLayout.LayoutParams(dpi(34f), dpi(34f)).apply { marginStart = dpi(9f) })
        whoRow.addView(head, LinearLayout.LayoutParams(-2, -2))
        whoRow.addView(View(act), LinearLayout.LayoutParams(0, 1, 1f))
        val back = roundButton(act, C.BACK_BG, C.BACK_BORDER, 1f, backIcon(act))
        back.setOnClickListener { act.goHome() }
        whoRow.addView(back, LinearLayout.LayoutParams(dpi(30f), dpi(30f)))
        whoRow.setPadding(dpi(18f), 0, dpi(18f), 0)
        band.addView(whoRow, FrameLayout.LayoutParams(-1, dpi(52f), Gravity.TOP))

        addView(band, lp(-1, dpi(252f)))

        // .sheet — use VGradientDrawable directly so we never allocate a huge full-screen shadow Bitmap
        val sheet = LinearLayout(act)
        sheet.orientation = VERTICAL
        sheet.background = VGradientDrawable(
            intArrayOf(C.SHEET1, C.SHEET2, C.SHEET3),
            floatArrayOf(0f, 0.58f, 1f),
            radii4(dp(24f), dp(24f), 0f, 0f)
        )

        threadInner.orientation = VERTICAL
        threadInner.gravity = Gravity.BOTTOM
        threadScroll.isFillViewport = true
        threadScroll.setPadding(dpi(18f), dpi(16f), dpi(18f), dpi(6f))
        threadScroll.isVerticalScrollBarEnabled = false
        threadScroll.setOnScrollChangeListener { _, _, _, _, _ -> onScroll?.invoke() }
        threadScroll.addView(threadInner, FrameLayout.LayoutParams(-1, -2))
        sheet.addView(threadScroll, lp(-1, 0, 1f))

        input = chatInput(act)
        dockObj = dock(act, input, { act.submitFrom(input) }, { act.onMicClick(false) },
            { act.pickImage() }, { act.clearPendingImage() })
        sheet.addView(dockObj.wrap, lp(-1, -2))
        sheet.addView(homeIndicator(act), lp(-1, dpi(24f)))

        addView(sheet, lp(-1, 0, 1f).apply { topMargin = -dpi(14f) })
    }

    /** Fix: add topInset ONLY ONCE (previously added topInset both in dp and again in px!). */
    fun applyBandHeight(h: Float) {
        if (Math.abs(h - bandHeightDp) < 0.01f && bandApplied) return
        bandHeightDp = h
        bandApplied = true
        val bandLp = band.layoutParams as LinearLayout.LayoutParams
        val desiredBandH = topInset + dpi(h)
        if (bandLp.height != desiredBandH) {
            bandLp.height = desiredBandH
            band.requestLayout()
        }
        val slotLp = bandSlot.layoutParams as FrameLayout.LayoutParams
        // .band-slot is calc(100% - 76px) of the band box, and the band box is band-h + 34px:
        // the slot is band-h - 42 tall, and the figure is exactly the slot's height.
        val desiredSlotH = Math.max(0, dpi(h - 42f))
        if (slotLp.height != desiredSlotH) {
            slotLp.height = desiredSlotH
            bandSlot.requestLayout()
        }
    }

    /** The band runs edge to edge behind the real status bar; its content starts below it. */
    fun applyTopInset(px: Int) {
        if (px == topInset) return
        topInset = px
        band.setPadding(0, topInset, 0, 0)
        bandApplied = false
        applyBandHeight(bandHeightDp)
    }

    fun setPresenceTyping(typing: Boolean) {
        if (typing) {
            presence.text = "بيكتب…"
            presenceDot.background = RRDrawable(C.DOT_TYPING, radii4(dp(3f)))
            presenceDot.startAnimation(android.view.animation.AlphaAnimation(1f, 0.35f).apply {
                duration = 500
                repeatMode = android.view.animation.Animation.REVERSE
                repeatCount = android.view.animation.Animation.INFINITE
            })
        } else {
            presence.text = "متصل دلوقتي"
            presenceDot.background = RRDrawable(C.DOT_ONLINE, radii4(dp(3f)))
            presenceDot.clearAnimation()
            presenceDot.alpha = 1f
        }
    }

    fun setBandShadow(on: Boolean) {
        bandShadow.animate().cancel()
        bandShadow.animate().alpha(if (on) 1f else 0f).setDuration(220).start()
    }

    fun addBubbleView(v: View, scroll: Boolean = true) {
        val count = threadInner.childCount
        val p = LinearLayout.LayoutParams(-1, -2)
        if (count > 0) p.topMargin = dpi(8f)
        threadInner.addView(v, p)
        if (scroll) scrollDown()
    }

    /** Long-press a bubble: نسخ always, حذف only on his own. Text here is already marker-free. */
    private fun bubbleMenu(v: View, text: String, mine: Boolean) {
        val items = if (mine) arrayOf("نسخ", "حذف") else arrayOf("نسخ")
        android.app.AlertDialog.Builder(act)
            .setItems(items) { _, which ->
                if (which == 0) {
                    try {
                        val cm = act.getSystemService(Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("TOMA", text))
                    } catch (t: Throwable) {
                        // nothing to do about the clipboard failing
                    }
                } else {
                    // really remove it: the row from the screen, the turn from the saved thread
                    val row = v.parent as? android.view.ViewGroup
                    (row?.parent as? android.view.ViewGroup)?.removeView(row)
                    act.deleteTurn(text, mine)
                }
            }
            .show()
    }

    fun addBubble(text: String, mine: Boolean, animate: Boolean = true, scroll: Boolean = true, say: Boolean = false) {
        val b = bubble(act, text, mine)
        b.setOnLongClickListener {
            bubbleMenu(b, text, mine)
            true
        }
        // .col — the bubble, and under it the «اسمع» pill the page puts on every reply
        val host: View = if (say && !mine && text.isNotBlank()) {
            val col = LinearLayout(act)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.START
            col.addView(b, LinearLayout.LayoutParams(-2, -2))
            val pill = sayButton(act) { act.speakOrStop(text, it) }
            col.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(5f) })
            col
        } else b
        val row = bubbleRow(act, host, mine)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        if (animate) {
            row.alpha = 0f
            row.translationY = dp(6f)
            row.scaleX = 0.985f
            row.scaleY = 0.985f
            row.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(220).start()
        }
        addBubbleView(row, scroll)
    }

    private var drawVeil: View? = null
    private var drawLabel: TextView? = null
    private var drawPlayer: android.media.MediaPlayer? = null

    fun setDrawProgress(p: Float) {
        drawVeil?.alpha = (1f - p.coerceIn(0f, 1f)) * 0.82f
    }

    fun setDrawLabel(t: String) {
        drawLabel?.text = t
    }

    private fun startPainting(surface: android.view.Surface) {
        stopPainting()
        try {
            val p = android.media.MediaPlayer()
            act.assets.openFd("painting.mp4").use { afd ->
                p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            p.isLooping = true
            p.setVolume(0f, 0f)
            p.setSurface(surface)
            p.prepare()
            p.start()
            drawPlayer = p
            android.util.Log.i("TOMA_DRAW", "painting clip playing, looping=" + p.isLooping)
        } catch (t: Throwable) {
            android.util.Log.w("TOMA_DRAW", "clip failed: " + t.javaClass.simpleName + " " + t.message)
        }
    }

    private fun stopPainting() {
        val p = drawPlayer ?: return
        drawPlayer = null
        try {
            if (p.isPlaying) p.stop()
        } catch (t: Throwable) {
        }
        try {
            p.release()
        } catch (t: Throwable) {
        }
        android.util.Log.i("TOMA_DRAW", "painting clip released")
    }

    /**
     * The studio, direction 1: TOMA at the easel inside the bubble, the painting filling in as
     * the draw progresses, and the same 212dp box the finished picture will occupy.
     */
    fun addDrawingBubble(): View {
        val box = LinearLayout(act)
        box.orientation = VERTICAL
        box.background = bubbleBackground(false)
        box.setPadding(dpi(9f), dpi(9f), dpi(9f), dpi(9f))

        val head = LinearLayout(act)
        head.orientation = HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val lbl = TextView(act).apply {
            text = "برسم..."
            cssText(12.5f, 600, C.INK)
        }
        drawLabel = lbl
        head.addView(lbl, LinearLayout.LayoutParams(-2, -2))
        head.addView(TypingDotsView(act), LinearLayout.LayoutParams(dpi(23f), dpi(5f)).apply { leftMargin = dpi(8f) })
        box.addView(head, LinearLayout.LayoutParams(-2, -2).apply {
            leftMargin = dpi(4f); topMargin = dpi(2f); bottomMargin = dpi(6f)
        })

        val square = FrameLayout(act)
        // TOMA at the easel, painting: a 107-frame loop, baked on the bubble's own white so
        // it reads as part of the bubble. Same 212dp box the finished picture will occupy.
        val art = android.view.TextureView(act)
        art.surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                startPainting(android.view.Surface(st))
            }
            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                stopPainting()
                return true
            }
            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
        }
        square.addView(art, FrameLayout.LayoutParams(-1, -1))

        box.addView(square, LinearLayout.LayoutParams(dpi(212f), dpi(212f)))

        val row = bubbleRow(act, box, false)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        addBubbleView(row)
        return row
    }

    /** Writes the exact bytes we decoded into the gallery, no re-encode. */
    private fun savePicture(bytes: ByteArray): Boolean {
        return try {
            val resolver = act.contentResolver
            val values = android.content.ContentValues()
            values.put(
                android.provider.MediaStore.Images.Media.DISPLAY_NAME,
                "toma-" + System.currentTimeMillis() + ".jpg"
            )
            values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                values.put(
                    android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/TOMA"
                )
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return false
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (t: Throwable) {
            android.util.Log.w("TOMA_IMG", "save failed: " + t.javaClass.simpleName)
            false
        }
    }

    /** The finished picture: TOMA's line first, then the square inside the same bubble. */
    fun addPictureBubble(text: String, bmp: android.graphics.Bitmap, bytes: ByteArray) {
        val box = LinearLayout(act)
        box.orientation = VERTICAL
        box.background = bubbleBackground(false)
        box.setPadding(dpi(9f), dpi(9f), dpi(9f), dpi(9f))

        if (text.isNotEmpty()) {
            val t = TextView(act)
            t.text = text
            t.cssText(13.5f, 400, C.B_IN_TEXT, lineHeight = 1.8f)
            t.textDirection = View.TEXT_DIRECTION_RTL
            t.maxWidth = (resources.displayMetrics.widthPixels * 0.70f).toInt()
            t.setPadding(dpi(4f), dpi(2f), dpi(4f), dpi(7f))
            box.addView(t, LinearLayout.LayoutParams(-2, -2))
        }

        val iv = ImageView(act)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        iv.setImageBitmap(bmp)
        iv.clipToOutline = true
        iv.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) {
                o.setRoundRect(0, 0, v.width, v.height, dp(14f))
            }
        }
        box.addView(iv, LinearLayout.LayoutParams(dpi(212f), dpi(212f)))

        box.setOnLongClickListener {
            android.app.AlertDialog.Builder(act)
                .setItems(arrayOf("نسخ", "حفظ الصورة", "حذف")) { _, which ->
                    if (which == 0) {
                        try {
                            val cm = act.getSystemService(Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            cm.setPrimaryClip(
                                android.content.ClipData.newPlainText("TOMA", text)
                            )
                        } catch (t: Throwable) {
                            // clipboard refused
                        }
                    } else if (which == 1) {
                        val okSave = savePicture(bytes)
                        android.widget.Toast.makeText(
                            act,
                            if (okSave) "الصورة اتحفظت في الاستوديو" else "مقدرتش أحفظ الصورة",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        // a picture turn can be removed like any other turn, file and all
                        (box.parent as? ViewGroup)?.let { row ->
                            (row.parent as? ViewGroup)?.removeView(row)
                        }
                        act.deletePicture(text)
                    }
                }
                .show()
            true
        }

        val row = bubbleRow(act, box, false)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        row.alpha = 0f
        addBubbleView(row)
        row.animate().alpha(1f).setDuration(180).start()
    }

    fun removeRow(v: View?) {
        v ?: return
        (v.parent as? ViewGroup)?.removeView(v)
    }

    /** the drawing bubble is gone: stop decoding frames for a view nobody sees */
    fun stopDrawingClip() = stopPainting()

    /** Shown only when a reply is slow: the searching state, in the same bubble shape. */
    fun addSearchingBubble(): View {
        val b = LinearLayout(act)
        b.orientation = HORIZONTAL
        b.gravity = Gravity.CENTER_VERTICAL
        b.setPadding(dpi(15f), dpi(12f), dpi(15f), dpi(12f))
        b.background = bubbleBackground(false)
        val lbl = TextView(act).apply {
            text = "بيدوّر..."
            cssText(12.5f, 600, C.B_IN_TEXT)
        }
        b.addView(lbl, LinearLayout.LayoutParams(-2, -2))
        b.addView(TypingDotsView(act), LinearLayout.LayoutParams(dpi(23f), dpi(5f)).apply { leftMargin = dpi(8f) })
        val row = bubbleRow(act, b, false)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        addBubbleView(row)
        return row
    }

    /** Source titles under a searched reply. Only ever called when the response says searched. */
    fun addSourcesRow(sources: List<Pair<String, String>>, onOpen: (String) -> Unit) {
        if (sources.isEmpty()) return
        val wrap = LinearLayout(act)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(dpi(36f), dpi(4f), dpi(6f), dpi(2f))
        for ((title, url) in sources.take(4)) {
            // each source is a pill you can see and tap, not a line of quiet text
            val chip = LinearLayout(act)
            chip.orientation = LinearLayout.HORIZONTAL
            chip.gravity = Gravity.CENTER_VERTICAL
            chip.background = RRDrawable(0xE6FFFFFF.toInt(), radii4(dp(14f), dp(14f), dp(14f), dp(14f)), C.B_IN_BORDER, dp(1f), C.B_IN_SHADOW, dp(4f), dp(2f))
            chip.setPadding(dpi(9f), dpi(5f), dpi(11f), dpi(5f))
            val ic = android.widget.ImageView(act)
            ic.setImageResource(R.drawable.ic_globe)
            ic.setColorFilter(C.SAGE)
            chip.addView(ic, LinearLayout.LayoutParams(dpi(12f), dpi(12f)).apply { marginEnd = dpi(6f) })
            val t = TextView(act)
            t.text = title
            t.cssText(10.5f, 600, C.CHIP_TEXT)
            t.maxWidth = (resources.displayMetrics.widthPixels * 0.56f).toInt()
            t.maxLines = 1
            t.ellipsize = android.text.TextUtils.TruncateAt.END
            chip.addView(t, LinearLayout.LayoutParams(-2, -2))
            chip.isClickable = true
            chip.setOnClickListener { onOpen(url) }
            pressScale(chip)
            wrap.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(3f) })
        }
        addBubbleView(wrap)
    }

    fun addTypingRow(): View {
        val b = LinearLayout(act)
        b.orientation = HORIZONTAL
        b.gravity = Gravity.CENTER_VERTICAL
        b.setPadding(dpi(15f), dpi(12f), dpi(15f), dpi(12f))
        b.background = RRDrawable(C.B_IN_BG, radii4(dp(17f), dp(17f), dp(6f), dp(17f)), C.B_IN_BORDER, dp(1f), C.B_IN_SHADOW, dp(8f), dp(2f))
        b.addView(TypingDotsView(act), LinearLayout.LayoutParams(dpi(23f), dpi(5f)))
        val row = bubbleRow(act, b, false)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        row.tag = "typingRow"
        addBubbleView(row)
        return row
    }

    fun removeTypingRow() {
        for (i in threadInner.childCount - 1 downTo 0) {
            val c = threadInner.getChildAt(i)
            if (c.tag == "typingRow") threadInner.removeViewAt(i)
        }
    }

    fun addFailRow(original: String) {
        val box = LinearLayout(act)
        box.orientation = VERTICAL
        box.setPadding(dpi(13f), dpi(9f), dpi(13f), dpi(9f))
        box.background = RRDrawable(C.FAIL_BG, radii4(dp(17f), dp(17f), dp(6f), dp(17f)), C.FAIL_BORDER, dp(1f), C.B_IN_SHADOW, dp(8f), dp(2f))
        val msg = TextView(act).apply {
            text = "الرد مش وصل. جرّب تاني؟"
            cssText(12f, 400, C.FAIL_TEXT, lineHeight = 1.8f)
        }
        box.addView(msg, lp(-2, -2))
        val retry = TextView(act).apply {
            text = "جرّب تاني"
            cssText(11.5f, 700, C.OLIVE)
            setPadding(0, 0, 0, dpi(1f))
            background = RRDrawable(0, radii4(0f), argb(0.45f, 62, 74, 51), dp(1f))
        }
        box.addView(retry, lp(-2, -2).apply { topMargin = dpi(6f) })
        val row = bubbleRow(act, box, false)
        row.layoutParams = LinearLayout.LayoutParams(-1, -2)
        retry.setOnClickListener {
            threadInner.removeView(row)
            // the message is already in the thread: ask again, do not add it twice
            act.sendMessage(original, addBubble = false)
        }
        addBubbleView(row)
    }

    fun addLinksRow(onOpen: (String) -> Unit) {
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.START
        row.addView(linksCard(act, onOpen), LinearLayout.LayoutParams(0, -2, 0.76f))
        row.addView(View(act), LinearLayout.LayoutParams(0, 1, 0.24f))
        addBubbleView(row)
    }

    fun clearThread() {
        threadInner.removeAllViews()
    }

    fun threadChildCount(): Int = threadInner.childCount

    fun scrollDown() {
        threadScroll.post { threadScroll.fullScroll(View.FOCUS_DOWN) }
    }
}

/** No-internet screen. */
class OfflineScreen(private val act: MainActivity) : LinearLayout(act) {

    init {
        orientation = VERTICAL
        background = VGradientDrawable(intArrayOf(C.SHEET1, C.SHEET2, C.SHEET3), floatArrayOf(0f, 0.58f, 1f))

        val art = ImageView(act)
        art.adjustViewBounds = true
        art.scaleType = ImageView.ScaleType.FIT_XY
        try {
            act.assets.open("offline_art.png").use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) art.setImageDrawable(BitmapDrawable(resources, bmp))
            }
        } catch (t: Throwable) {
            // ignore missing or OOM artwork gracefully
        }
        addView(art, lp(-1, -2))

        val sheet = LinearLayout(act)
        sheet.orientation = VERTICAL
        sheet.gravity = Gravity.CENTER_HORIZONTAL
        sheet.setPadding(dpi(26f), dpi(50f), dpi(26f), dpi(26f))

        val line = TextView(act).apply {
            text = "مفيش نت… بس القطة مستنية."
            cssText(17f, 600, C.OFF_LINE, lineHeight = 1.6f)
            gravity = Gravity.CENTER
        }
        sheet.addView(line, lp(-2, -2))

        val pill = TextView(act).apply {
            text = "رجّعني للشات"
            cssText(14f, 700, C.OFF_PILL_TEXT)
            gravity = Gravity.CENTER
            background = RRDrawable(C.OFF_PILL_BG, radii4(dp(24f)), 0, 0f, C.OFF_PILL_SHADOW, dp(18f), dp(8f))
        }
        pill.setOnClickListener { act.backFromOffline() }
        sheet.addView(pill, LinearLayout.LayoutParams(dpi(200f), dpi(48f)).apply { topMargin = dpi(26f) })

        addView(sheet, lp(-1, 0, 1f))
    }
}
