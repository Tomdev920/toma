package com.tomdev920.toma

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import java.util.concurrent.Executors
import kotlin.math.cos

/**
 * One clip, exactly as the page's FIG table describes it.
 *
 * frameW/frameH are the clip's own video frame (the page calls them videoWidth/videoHeight).
 * crop is the figure's alpha box inside that frame — the WebP we ship is cut to it, so the
 * same pixels land in the same place after the crop is put back in frame space.
 * cx, h and bottomGap are the page's numbers, unchanged: figure centre as a fraction of the
 * frame width, figure height as a fraction of the frame height, and the empty frame strip
 * below the figure's feet.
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
    /** The page's FIG table for BUILD 20261223T1310, with each clip's frame and alpha crop. */
    val META: Map<String, ClipMeta> = mapOf(
        // 640x590 — the generated walk loop (81 frames out, 79 back)
        "walk" to ClipMeta(640, 590, 48, 12, 564, 566, 0.5378f, 0.9089f, 0.0237f),
        // 576x1008 — the sleepy clip the page loads inline
        "sleepy" to ClipMeta(576, 1008, 40, 208, 504, 562, 0.4974f, 0.5347f, 0.2431f),
        // 576x1008 — the laptop clip
        "work" to ClipMeta(576, 1008, 80, 222, 444, 548, 0.5234f, 0.5053f, 0.2413f),
        // 1102x1920 — the wave clip the page serves as toma-wave.webm
        "wave" to ClipMeta(1102, 1920, 14, 394, 1064, 1076, 0.4968f, 0.5328f, 0.2388f),
        // 656x608 — thinking and angry are small frames of their own
        "think" to ClipMeta(656, 608, 132, 56, 416, 492, 0.5000f, 0.8026f, 0.1020f),
        "angry" to ClipMeta(656, 608, 124, 30, 404, 522, 0.4985f, 0.8421f, 0.1053f)
    )

    /** The page's STILL_K: a still is drawn at slot height * k, bottom centred in the slot. */
    val STILL_K: Map<String, Float> = mapOf(
        "walk" to 1.0195f,
        "sleepy" to 1.0109f,
        "work" to 1.0200f,
        "wave" to 1.0195f,
        "think" to 1.0169f,
        "laugh" to 1.0198f,
        "angry" to 1.0109f
    )
}

/**
 * Draws the character with the page's own arithmetic, so the figure lands at the same size,
 * the same height and the same distance from the bottom of its slot in every state:
 *
 *   s      = slotH / (frameH * fig.h)        // the page's fitVideo()
 *   left   = slotW/2 - frameW * fig.cx * s
 *   top    = slotH + frameH*fig.bottomGap*s - frameH*s
 *
 * The figure is therefore always exactly slotH tall (213.6px for sleepy and 213.9px for the
 * walk on the page, which is the same rounding the page has), its feet always sit on the
 * slot's bottom edge, and its centre is the page's cx. Nothing is clamped, capped or scaled
 * per state, so switching states can never nudge the character.
 *
 * Stills follow the page's other rule: height = slotH * STILL_K[kind], width from the aspect,
 * bottom centred in the slot.
 */
class CharView(context: Context) : View(context) {

    var kind: String = "sleepy"
        private set
    private var isClip = true
    private var drawable: Drawable? = null
    private var drawableIsClip = false
    private var bob = 0f
    private var bobAnim: ValueAnimator? = null
    private var pop = 1f
    private var popAnim: ValueAnimator? = null
    /** .band-in — the page's 0.3s rise when one clip replaces another in the band */
    private var inP = 1f
    private var inAnim: ValueAnimator? = null
    private val frameBox = RectF()
    /** true only for the chat band: the page's bandIn() runs there and nowhere else */
    var bandInOnSwitch = false
    var freeze = false
    private var logGeom = true
    private fun dp2(px: Float): String = String.format(java.util.Locale.US, "%.1f", px / resources.displayMetrics.density)

    @Volatile
    private var loadGeneration = 0
    private var wantBob = false

    /** When set, the slot is this wide (in dp) and centred in the view — the page's .stage is
     *  252px wide inside a wider hero. -1 means the slot is the view itself. */
    var slotWidthDp: Float = -1f

    private val tmpRect = RectF()
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        private const val TAG = "TOMA_CHAR"
        private val decodeExecutor = Executors.newSingleThreadExecutor()
    }

    init {
        setWillNotDraw(false)
    }

    fun setClip(k: String) {
        logGeom = true
        if (isClip && kind == k && drawable != null) return
        val switched = isClip && kind != k
        kind = k
        isClip = true
        load()
        if (switched && bandInOnSwitch) bandIn()
    }

    /** @keyframes bandIn{from{transform:translateY(12px) scale(.972)}to{transform:none}} */
    fun bandIn() {
        inAnim?.cancel()
        inP = 0f
        inAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300
            interpolator = android.view.animation.PathInterpolator(0.2f, 0.85f, 0.3f, 1f)
            addUpdateListener {
                inP = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        invalidate()
    }

    fun setStill(k: String) {
        logGeom = true
        if (!isClip && kind == k && drawable != null) return
        kind = k
        isClip = false
        load()
    }

    fun isClipState(): Boolean = isClip

    private fun stopCurrentAnimated() {
        if (Build.VERSION.SDK_INT >= 28) {
            (drawable as? AnimatedImageDrawable)?.let {
                try {
                    it.stop()
                    it.callback = null
                } catch (t: Throwable) {
                    // ignore
                }
            }
        }
    }

    private fun decodeStill(k: String): Drawable? {
        val path = "stills/$k.webp"
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(context.assets, path)
                ImageDecoder.decodeDrawable(src)
            } else {
                context.assets.open(path).use { input ->
                    val bmp = BitmapFactory.decodeStream(input)
                    if (bmp != null) BitmapDrawable(resources, bmp) else null
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "still decode failed for $path: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    private fun load() {
        val targetKind = kind
        val targetIsClip = isClip
        val gen = ++loadGeneration

        stopCurrentAnimated()

        // Always show the lightweight still immediately so there is no blank frame or ANR.
        val still = decodeStill(targetKind)
        Log.i(TAG, "load kind=" + targetKind + " clip=" + targetIsClip + " still=" + (still != null))
        if (still != null) {
            drawable = still
            drawableIsClip = false
            invalidate()
        } else {
            drawable = null
            drawableIsClip = false
            invalidate()
        }

        if (!targetIsClip || Build.VERSION.SDK_INT < 28) {
            return
        }

        val clipPath = "clips/$targetKind.webp"
        decodeExecutor.execute {
            val decoded = try {
                val src = ImageDecoder.createSource(context.assets, clipPath)
                ImageDecoder.decodeDrawable(src)
            } catch (t: Throwable) {
                Log.w(TAG, "clip decode failed for $clipPath: ${t.javaClass.simpleName}: ${t.message}")
                null
            }

            Log.i(TAG, "clip decoded for " + clipPath + " = " + (decoded != null) +
                " animated=" + (decoded is AnimatedImageDrawable))
            if (decoded == null) return@execute

            mainHandler.post {
                if (gen != loadGeneration) {
                    if (decoded is AnimatedImageDrawable) {
                        try {
                            decoded.stop()
                            decoded.callback = null
                        } catch (_: Throwable) {}
                    }
                    return@post
                }
                stopCurrentAnimated()
                if (decoded is AnimatedImageDrawable) {
                    try {
                        decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        decoded.callback = this
                        if (isAttachedToWindow && !freeze) {
                            decoded.start()
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "animated clip start failed: ${t.javaClass.simpleName}")
                        return@post
                    }
                }
                drawable = decoded
                drawableIsClip = true
                logGeom = true
                Log.i(TAG, "clip shown for " + clipPath + " size=" + decoded.intrinsicWidth + "x" + decoded.intrinsicHeight)
                invalidate()
            }
        }
    }

    fun startBob() {
        wantBob = true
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
        wantBob = false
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

    /** The page's fitVideo(), in canvas coordinates: the frame is fitted so the figure is
     *  exactly the slot height, its feet on the slot's bottom edge, its centre on cx. */
    private fun computeRect(w: Float, h: Float, d: Drawable): RectF {
        val slotW = if (slotWidthDp > 0f) dp(slotWidthDp) else w
        val slotLeft = (w - slotW) / 2f
        if (drawableIsClip) {
            val m = Clips.META[kind] ?: return RectF(0f, 0f, 0f, 0f)
            if (m.frameW <= 0 || m.frameH <= 0 || m.h <= 0f) return RectF(0f, 0f, 0f, 0f)
            val s = h / (m.frameH * m.h)
            val frameLeft = slotLeft + slotW / 2f - m.frameW * m.cx * s
            val frameTop = h + m.frameH * m.bottomGap * s - m.frameH * s
            frameBox.set(frameLeft, frameTop, frameLeft + m.frameW * s, frameTop + m.frameH * s)
            return RectF(
                frameLeft + m.cropX * s,
                frameTop + m.cropY * s,
                frameLeft + (m.cropX + m.cropW) * s,
                frameTop + (m.cropY + m.cropH) * s
            )
        }
        val iw = d.intrinsicWidth.toFloat()
        val ih = d.intrinsicHeight.toFloat()
        if (iw <= 0f || ih <= 0f) return RectF(0f, 0f, 0f, 0f)
        val figH = h * (Clips.STILL_K[kind] ?: 1f)
        val figW = figH * iw / ih
        val cx = slotLeft + slotW / 2f
        return RectF(cx - figW / 2f, h - figH, cx + figW / 2f, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = drawable ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = computeRect(w, h, d)
        tmpRect.set(r)
        if (logGeom) {
            logGeom = false
            Log.i(TAG, "geom kind=" + kind + " clip=" + drawableIsClip +
                " view=" + dp2(w) + "x" + dp2(h) + "dp figure=" + dp2(r.width()) + "x" + dp2(r.height()) + "dp" +
                " top=" + dp2(r.top) + " bottom=" + dp2(r.bottom) + " cx=" + dp2(r.centerX()))
        }
        if (r.width() <= 0f || r.height() <= 0f) return
        val iw = d.intrinsicWidth.toFloat()
        val ih = d.intrinsicHeight.toFloat()
        if (iw <= 0f || ih <= 0f) return

        canvas.save()
        if (inP < 1f) {
            val k = 0.972f + 0.028f * inP
            canvas.translate(0f, dp(12f) * (1f - inP))
            canvas.scale(k, k, frameBox.centerX(), frameBox.centerY())
        }
        canvas.translate(0f, bob)
        if (pop < 1f) {
            val s = 0.94f + 0.06f * pop
            canvas.scale(s, s, r.centerX(), r.bottom)
            canvas.translate(0f, dp(6f) * (1f - pop))
            d.alpha = (255 * pop).toInt().coerceIn(0, 255)
        } else {
            d.alpha = 255
        }
        // the crop is drawn into its own frame-space box: one uniform scale, never stretched
        val sc = Math.min(r.width() / iw, r.height() / ih)
        val dw = iw * sc
        val dh = ih * sc
        canvas.translate(r.left + (r.width() - dw) / 2f, r.top + (r.height() - dh) / 2f)
        canvas.scale(sc, sc)
        d.setBounds(0, 0, iw.toInt(), ih.toInt())
        d.draw(canvas)
        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        resume()
        if (wantBob && bobAnim == null) startBob()
    }

    override fun onDetachedFromWindow() {
        pause()
        bobAnim?.cancel()
        bobAnim = null
        popAnim?.cancel()
        popAnim = null
        super.onDetachedFromWindow()
    }

    fun pause() {
        if (Build.VERSION.SDK_INT >= 28) {
            (drawable as? AnimatedImageDrawable)?.let {
                try {
                    it.stop()
                } catch (_: Throwable) {}
            }
        }
    }

    fun resume() {
        if (Build.VERSION.SDK_INT >= 28 && drawableIsClip && !freeze) {
            (drawable as? AnimatedImageDrawable)?.let {
                try {
                    it.start()
                } catch (_: Throwable) {}
            }
        }
    }

    fun release() {
        loadGeneration++
        stopCurrentAnimated()
        bobAnim?.cancel()
        bobAnim = null
        popAnim?.cancel()
        popAnim = null
        inAnim?.cancel()
        inAnim = null
        drawable = null
    }
}
