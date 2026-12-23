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
        "wave" to ClipMeta(578, 1008, 60, 191, 454, 576, 0.4968f, 0.5417f, 0.2427f),
        // think and angry keep the page's 656x608 frame; the crop is the union alpha box of
        // each clip, in frame pixels, so the drawn box is the figure and not the empty frame
        "think" to ClipMeta(656, 608, 129, 53, 422, 498, 0.5183f, 0.8026f, 0.1020f),
        "angry" to ClipMeta(656, 608, 124, 28, 406, 524, 0.4985f, 0.8421f, 0.1053f)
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
 *
 * Crash & memory safety fixes:
 * - Decodes large animated WebP clips (124–181 frames, 3–4 MB compressed) off the main thread
 *   while showing the lightweight still WebP immediately.
 * - Catches Throwable (including OutOfMemoryError) and gracefully falls back to the still image.
 * - Supports API 24–27 via BitmapFactory fallback when ImageDecoder is unavailable.
 * - Properly stops/cancels animators on detach to prevent leaks.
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
    var freeze = false
    private var logGeom = true
    private fun dp2(px: Float): String = String.format(java.util.Locale.US, "%.1f", px / resources.displayMetrics.density)

    @Volatile
    private var loadGeneration = 0
    private var wantBob = false

    /** When set, the slot is this wide (in dp) and centred in the view, so the figure can
     *  overflow its stage exactly like the page's unclipped <img> instead of being cut. */
    var slotWidthDp: Float = -1f

    /** Ceiling on the drawn height, so a tall band does not blow the figure up. -1 = no ceiling. */
    var capHeightDp: Float = -1f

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
        kind = k
        isClip = true
        load()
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

    /**
     * The page lets the figure overflow its stage; on a phone that means the top of the hair
     * lands above the view's edge and gets cut. Fit the drawn rect inside the view with a
     * little air above the hair, scaled about its bottom centre so the feet stay put.
     */
    private fun fitIn(r: RectF, w: Float, h: Float): RectF {
        if (r.width() <= 0f || r.height() <= 0f) return r
        val top = dp(6f)
        val bottom = h
        if (r.top >= top && r.bottom <= bottom + 0.5f) return r
        val f = Math.min(1f, (bottom - top) / r.height())
        if (f >= 1f) return r
        val cx = r.centerX()
        val nh = r.height() * f
        val nw = r.width() * f
        return RectF(cx - nw / 2f, bottom - nh, cx + nw / 2f, bottom)
    }

    /**
     * The character, not the frame, is what has to look the same in every state: the figure's
     * own bounds (the crop box for a clip, the still's own bitmap) are normalised to one height
     * in dp, bottom-centred in the slot, and the width follows the figure's aspect. The frame
     * dimensions and the page's framing numbers no longer scale anything.
     */
    private fun computeRect(w: Float, h: Float, d: Drawable): RectF {
        val slotW = if (slotWidthDp > 0f) dp(slotWidthDp) else w
        val cx = (w - slotW) / 2f + slotW / 2f
        val figH = h - dp(6f)
        if (drawableIsClip) {
            val m = Clips.META[kind] ?: return RectF(0f, 0f, 0f, 0f)
            if (m.cropH <= 0 || m.cropW <= 0) return RectF(0f, 0f, 0f, 0f)
            val figW = figH * m.cropW / m.cropH
            return RectF(cx - figW / 2f, h - figH, cx + figW / 2f, h)
        }
        val iw = d.intrinsicWidth.toFloat()
        val ih = d.intrinsicHeight.toFloat()
        if (iw <= 0f || ih <= 0f) return RectF(0f, 0f, 0f, 0f)
        val figW = figH * iw / ih
        return RectF(cx - figW / 2f, h - figH, cx + figW / 2f, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = drawable ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // keep the whole figure inside the slot, hair and creeper included
        // drawn exactly as before: the view's own size, no extra scaling
        val r = fitIn(computeRect(w, h, d), w, h)
        tmpRect.set(r)
        if (logGeom) {
            logGeom = false
            Log.i(TAG, "geom kind=" + kind + " clip=" + drawableIsClip +
                " view=" + dp2(w) + "x" + dp2(h) + "dp figure=" + dp2(r.width()) + "x" + dp2(r.height()) + "dp")
        }
        if (r.width() <= 0f || r.height() <= 0f) return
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
        // one uniform scale: a clip is never stretched to fill its rect, whatever the numbers say
        val sx = r.width() / iw
        val sy = r.height() / ih
        val sc = Math.min(sx, sy)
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
        drawable = null
    }
}
