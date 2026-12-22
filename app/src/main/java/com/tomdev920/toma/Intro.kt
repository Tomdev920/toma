package com.tomdev920.toma

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout

/**
 * The opening from intro.html, on the same clock: the sleeping clip runs from its first
 * frame, the lamp flickers on and its light spreads over the whole screen, then the name
 * wipes in, the greeting, the chips and the composer rise, and the home screen takes over.
 */
class IntroOverlay(private val act: MainActivity) : FrameLayout(act) {

    private val veil = VeilView(act)
    private val glow = GlowView(act)
    private var anim: ValueAnimator? = null
    private var done: (() -> Unit)? = null
    private var finished = false

    var cyPx = 0f
        set(value) {
            field = value
            veil.cyPx = value
            glow.cyPx = value
        }

    private object T {
        const val ON = 40f
        const val NAME0 = 3520f
        const val NAME1 = 3840f
        const val GREET0 = 3860f
        const val GREET1 = 4160f
        const val CHIPS0 = 4120f
        const val CHIPS1 = 4360f
        const val DOCK0 = 4260f
        const val DOCK1 = 4620f
        const val END = 4820f
    }

    init {
        addView(veil, LayoutParams(-1, -1))
        addView(glow, LayoutParams(dpi(760f), dpi(620f), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        setOnClickListener { skip() }
        isClickable = true
    }

    private fun clamp01(v: Float) = if (v < 0f) 0f else if (v > 1f) 1f else v
    private fun seg(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))
    private fun outCubic(p: Float) = 1f - Math.pow((1f - p).toDouble(), 3.0).toFloat()
    private fun inOutSine(p: Float) = (-(Math.cos(Math.PI * p) - 1.0) / 2.0).toFloat()

    /** the lamp: a flick as the bulb catches, then a slow warm-up */
    private fun lampOn(t: Float): Float {
        val q = seg(t, T.ON, T.ON + 220f)
        if (q <= 0f) return 0f
        var f = 1f
        if (t < T.ON + 50f) f = 0.55f
        else if (t < T.ON + 95f) f = 1f
        else if (t < T.ON + 135f) f = 0.78f
        val base = 0.16f * q * f
        val warm = inOutSine(seg(t, T.ON + 60f, T.ON + 3180f))
        return base + (1f - base) * warm
    }

    fun start(onDone: () -> Unit) {
        done = onDone
        finished = false
        val home = act.homeScreen()
        home.markView.clipBounds = Rect(0, 0, 0, home.markView.height)
        home.copyView.alpha = 0f
        home.chipsView.alpha = 0f
        home.dockView.alpha = 0f

        anim = ValueAnimator.ofFloat(0f, T.END).apply {
            duration = T.END.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { render(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    finish()
                }
            })
            start()
        }
    }

    fun skip() {
        anim?.cancel()
        finish()
    }

    fun cancelQuietly() {
        finished = true
        done = null
        anim?.cancel()
        anim = null
    }

    private fun render(t: Float) {
        if (finished) return
        val L = lampOn(t)
        val home = act.homeScreen()

        glow.alphaValue = 0.42f * L * (1f - seg(t, 3300f, 3900f))
        glow.scaleValue = 0.5f + 1.1f * L
        glow.invalidate()

        veil.rPx = dp(L * 1000f)
        veil.fPx = dp(50f + 190f * L)
        veil.invalidate()

        val pn = seg(t, T.NAME0, T.NAME1)
        home.markView.clipBounds = Rect(0, 0, (home.markView.width * pn).toInt(), home.markView.height)

        val pgreet = outCubic(seg(t, T.GREET0, T.GREET1))
        home.copyView.alpha = pgreet
        home.copyView.translationY = dp(10f * (1f - pgreet))

        val pch = outCubic(seg(t, T.CHIPS0, T.CHIPS1))
        home.chipsView.alpha = pch
        home.chipsView.translationY = dp(8f * (1f - pch))

        val pdk = outCubic(seg(t, T.DOCK0, T.DOCK1))
        home.dockView.alpha = pdk
        home.dockView.translationY = dp(92f * (1f - pdk))
    }

    private fun finish() {
        if (finished) return
        finished = true
        val home = act.homeScreen()
        home.markView.clipBounds = null
        home.copyView.alpha = 1f
        home.copyView.translationY = 0f
        home.chipsView.alpha = 1f
        home.chipsView.translationY = 0f
        home.dockView.alpha = 1f
        home.dockView.translationY = 0f
        val cb = done
        done = null
        cb?.invoke()
    }

    override fun onDetachedFromWindow() {
        cancelQuietly()
        super.onDetachedFromWindow()
    }

    /** the night veil: a vertical gradient with a growing hole punched around the character */
    private class VeilView(ctx: Context) : View(ctx) {
        var cyPx = 0f
        var rPx = 0f
        var fPx = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val mask = Paint(Paint.ANTI_ALIAS_FLAG)
        private val xfer = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        private var cachedBgH = -1f
        private var bgShader: LinearGradient? = null

        init {
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            if (bgShader == null || cachedBgH != h) {
                cachedBgH = h
                bgShader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(0xD10B0C08.toInt(), 0xCF111309.toInt(), 0xDB15170F.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            val layer = canvas.saveLayer(0f, 0f, w, h, null)
            p.shader = bgShader
            canvas.drawRect(0f, 0f, w, h, p)

            val rad = Math.max(1f, rPx + 1f)
            val inner = ((rPx - fPx) / rad).coerceIn(0f, 0.999f)
            mask.xfermode = xfer
            mask.shader = RadialGradient(
                w / 2f, cyPx, rad,
                intArrayOf(0x00000000, 0x00000000, 0xFF000000.toInt()),
                floatArrayOf(0f, inner, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, mask)
            mask.xfermode = null
            canvas.restoreToCount(layer)
        }
    }

    /** the warm bulb glow above the veil */
    private class GlowView(ctx: Context) : View(ctx) {
        var cyPx = 0f
        var alphaValue = 0f
        var scaleValue = 0.5f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var cachedW = -1f
        private var cachedH = -1f
        private var gradShader: RadialGradient? = null

        init {
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val rad = Math.max(w, h) / 2f
            if (rad <= 0f) return
            if (gradShader == null || cachedW != w || cachedH != h) {
                cachedW = w
                cachedH = h
                gradShader = RadialGradient(
                    w / 2f, h / 2f, rad,
                    intArrayOf(
                        0x4DFFFCF4, 0x33F8F7EA, 0x1CE8EDDC, 0x0ADFE7D5, 0x00DFE7D5
                    ),
                    floatArrayOf(0f, 0.24f, 0.44f, 0.62f, 0.80f),
                    Shader.TileMode.CLAMP
                )
            }
            p.shader = gradShader
            p.alpha = (alphaValue.coerceIn(0f, 1f) * 255).toInt()
            canvas.save()
            canvas.scale(scaleValue, scaleValue, w / 2f, h / 2f)
            canvas.drawCircle(w / 2f, h / 2f, rad, p)
            canvas.restore()
        }
    }
}
