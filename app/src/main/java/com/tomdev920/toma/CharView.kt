package com.tomdev920.toma

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.ImageDecoder
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.cos

/**
 * Where the figure sits inside each 576x1008 clip frame. Copied from the page's FIG table:
 * cx = figure centre as a fraction of frame width, h = figure height as a fraction of frame
 * height, bottomGap = empty frame height below the figure. The clips are stored cropped to
 * the figure's alpha bounding box, so cropX/cropY/cropW/cropH put them back in frame space.
 */
data class ClipMeta(
    val frameW: Int,
    val frameH: Int,
    val cropX: Int,
    val cropY: Int,
    val cropW: Int,
    val cropH: Int,
    val cx: Float,
    val h: Float,
    val bottomGap: Float
)

object Clips {
    val META: Map<String, ClipMeta> = mapOf(
        "sleepy" to ClipMeta(576, 1008, 44, 215, 486, 552, 0.4983f, 0.5407f, 0.2431f),
        "work" to ClipMeta(576, 1008, 84, 224, 434, 540, 0.5234f, 0.5109f, 0.2440f),
        "wave" to ClipMeta(578, 1008, 60, 191, 454, 576, 0.4968f, 0.5417f, 0.2427f)
    )

    /** The stills are cropped tight to the figure, so each needs its own upscale factor. */
    val STILL_K: Map<String, Float> = mapOf(
        "sleepy" to 1.0109f,
        "work" to 1.0200f,
        "wave" to 1.0195f,
        "think" to 1.0169f,
        "laugh" to 1.0198f
    )
}

/**
 * Draws the character (animated clip or still) exactly where the page puts it:
 * clips are fitted with the frame fractions, stills are bottom-centred at slot height * k.
 */
class CharView(context: Context) : View(context) {

    var kind: String = "sleepy"
        private set
    private var isClip = true
    private var drawable: Drawable? = null
    private var bob = 0f
    private var bobAnim: ValueAnimator? = null
    private var pop = 1f
    private var popAnim: ValueAnimator? = null
    var freeze = false

    /** When set, the slot is this wide (in dp) and centred in the view, so the figure can
     *  overflow its stage exactly like the page's unclipped <img> instead of being cut. */
    var slotWidthDp: Float = -1f

    private val tmpRect = RectF()

    init {
        setWillNotDraw(false)
    }

    fun setClip(k: String) {
        if (isClip && kind == k && drawable != null) return
        kind = k
        isClip = true
        load()
    }

    fun setStill(k: String) {
        if (!isClip && kind == k && drawable != null) return
        kind = k
        isClip = false
        load()
    }

    fun isClipState(): Boolean = isClip

    private fun load() {
        (drawable as? AnimatedImageDrawable)?.let { it.stop(); it.callback = null }
        drawable = null
        val path = if (isClip) "clips/$kind.webp" else "stills/$kind.webp"
        try {
            val src = ImageDecoder.createSource(context.assets, path)
            val d = ImageDecoder.decodeDrawable(src)
            if (d is AnimatedImageDrawable) {
                d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                d.callback = this
                if (isClip) {
                    d.start()
                    if (freeze) d.stop()
                }
            }
            drawable = d
        } catch (e: Exception) {
            drawable = null
        }
        invalidate()
    }

    fun startBob() {
        if (bobAnim != null) return
        bobAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 6000
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                bob = (-dp(5f)) * (0.5f - 0.5f * cos(2.0 * Math.PI * t)).toFloat()
                invalidate()
            }
            start()
        }
    }

    fun stopBob() {
        bobAnim?.cancel()
        bobAnim = null
        bob = 0f
    }

    /** .band-slot img.pop — 0.34s, opacity 0->1, translateY 6px->0, scale .94->1. */
    fun popIn() {
        popAnim?.cancel()
        popAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 340
            addUpdateListener {
                pop = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun currentRect(): RectF = tmpRect

    private fun computeRect(w: Float, h: Float, d: Drawable): RectF {
        val slotW = if (slotWidthDp > 0f) dp(slotWidthDp) else w
        val slotLeft = (w - slotW) / 2f
        if (isClip) {
            val m = Clips.META[kind] ?: return RectF(0f, 0f, 0f, 0f)
            val s = h / (m.frameH * m.h)
            val drawW = m.frameW * s
            val frameLeft = slotLeft + slotW / 2f - m.cx * drawW
            val frameTop = h - m.frameH * s * (1f - m.bottomGap)
            return RectF(
                frameLeft + m.cropX * s,
                frameTop + m.cropY * s,
                frameLeft + (m.cropX + m.cropW) * s,
                frameTop + (m.cropY + m.cropH) * s
            )
        }
        val k = Clips.STILL_K[kind] ?: 1f
        val iw = d.intrinsicWidth.toFloat()
        val ih = d.intrinsicHeight.toFloat()
        if (iw <= 0f || ih <= 0f) return RectF(0f, 0f, 0f, 0f)
        val dh = h * k
        val dw = dh * iw / ih
        val cx = slotLeft + slotW / 2f
        return RectF(cx - dw / 2f, h - dh, cx + dw / 2f, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = drawable ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = computeRect(w, h, d)
        tmpRect.set(r)
        if (r.width() <= 0f) return
        val iw = d.intrinsicWidth.toFloat()
        val ih = d.intrinsicHeight.toFloat()
        if (iw <= 0f || ih <= 0f) return

        canvas.save()
        canvas.translate(0f, bob)
        if (pop < 1f) {
            val s = 0.94f + 0.06f * pop
            canvas.scale(s, s, r.centerX(), r.bottom)
            canvas.translate(0f, dp(6f) * (1f - pop))
            d.alpha = (255 * pop).toInt().coerceIn(0, 255)
        } else {
            d.alpha = 255
        }
        canvas.translate(r.left, r.top)
        canvas.scale(r.width() / iw, r.height() / ih)
        d.setBounds(0, 0, iw.toInt(), ih.toInt())
        d.draw(canvas)
        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (drawable as? AnimatedImageDrawable)?.let { if (isClip && !freeze) it.start() }
    }

    override fun onDetachedFromWindow() {
        (drawable as? AnimatedImageDrawable)?.stop()
        super.onDetachedFromWindow()
    }

    fun pause() {
        (drawable as? AnimatedImageDrawable)?.stop()
    }

    fun resume() {
        if (isClip && !freeze) (drawable as? AnimatedImageDrawable)?.start()
    }
}
