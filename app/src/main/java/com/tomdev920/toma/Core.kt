package com.tomdev920.toma

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.widget.TextView

/** 1 CSS px == 1 dp, exactly like the page's 390 CSS px viewport. */
var DENSITY = 3f

fun dp(v: Float): Float = v * DENSITY
fun dpi(v: Float): Int = Math.round(v * DENSITY)

/** Colors taken verbatim from the page's CSS custom properties. */
object C {
    const val BONE1 = 0xFFFCFAF5.toInt()
    const val BONE2 = 0xFFF4F0E7.toInt()
    const val BONE3 = 0xFFEDE7DA.toInt()
    const val BODY_BG = 0xFFE7E1D4.toInt()
    const val INK = 0xFF1C1B17.toInt()
    const val MUTED = 0xFF7C7669.toInt()
    const val FAINT = 0xFFA49D8E.toInt()
    const val DARK = 0xFF2A2C22.toInt()
    const val OLIVE = 0xFF3E4A33.toInt()
    const val SAGE = 0xFF6F8A5B.toInt()
    const val SURFACE = 0xFFFFFFFF.toInt()

    const val BAND1 = 0xFFDFE7D5.toInt()
    const val BAND2 = 0xFFD3DFC3.toInt()
    const val BAND3 = 0xFFC2D1B1.toInt()

    const val SHEET1 = 0xFFFCFAF4.toInt()
    const val SHEET2 = 0xFFF6F2E9.toInt()
    const val SHEET3 = 0xFFF1ECE1.toInt()

    const val STATUS_HOME = 0xFF8E887A.toInt()
    const val BAT_HOME = 0xFFC2BBAB.toInt()
    const val STATUS_CHAT = 0xFF5E6B4F.toInt()
    const val BAT_CHAT = 0xFFA8B79A.toInt()
    const val STATUS_OFF = 0xFF4E6042.toInt()
    const val BAT_OFF = 0xFF8FA37F.toInt()

    const val LINE = 0x1A1C1B17
    const val ICON_STROKE = 0xFF4A463C.toInt()
    const val CHIP_TEXT = 0xFF3B382F.toInt()
    const val CHIP_BG = 0x9EFFFFFF.toInt()
    const val CHIP_BORDER = 0x1F1C1B17
    const val CHIP_ON_TEXT = 0xFFF6F3EA.toInt()

    const val WHO_TITLE = 0xFF22261C.toInt()
    const val WHO_SUB = 0xFF5D6A4E.toInt()
    const val DOT_ONLINE = 0xFF7E9A64.toInt()
    const val DOT_TYPING = 0xFFC9A227.toInt()
    const val BACK_BG = 0xB8FFFFFF.toInt()
    const val BACK_BORDER = 0x121C1B17
    const val BACK_STROKE = 0xFF3B4430.toInt()

    const val B_IN_BG = 0xFFFFFFFF.toInt()
    const val B_IN_TEXT = 0xFF2A2823.toInt()
    const val B_IN_BORDER = 0x121C1B17
    const val B_OUT_BG = 0xFF2E3227.toInt()
    const val B_OUT_TEXT = 0xFFF2EFE4.toInt()
    const val FAIL_BG = 0xFFFBEFE9.toInt()
    const val FAIL_BORDER = 0xFFE6D2C4.toInt()
    const val FAIL_TEXT = 0xFF7A4A32.toInt()
    const val DOT_IDLE = 0xFFB3AC9C.toInt()
    /** .say — the read-aloud pill under a reply */
    const val SAY_TEXT = 0xFF6E6858.toInt()

    const val FIELD_BORDER = 0x0F1C1B17
    const val FIELD_SHADOW = 0x1A3C301C
    const val B_IN_SHADOW = 0x0D3C301C
    const val B_OUT_SHADOW = 0x2E2E3227
    const val SHEET_SHADOW = 0x21424E34
    const val HOME_IND = 0x331C1B17

    const val OFF_LINE = 0xFF3E4A33.toInt()
    const val OFF_PILL_BG = 0xFF3E4A33.toInt()
    const val OFF_PILL_TEXT = 0xFFF6F3EA.toInt()
    const val OFF_PILL_SHADOW = 0x2E3E4A33
}

/** Cairo, the three weights the page embeds. */
object Fonts {
    private var w400: Typeface? = null
    private var w600: Typeface? = null
    private var w800: Typeface? = null

    fun of(ctx: Context, weight: Int): Typeface {
        return try {
            when {
                weight >= 700 -> w800 ?: Typeface.createFromAsset(ctx.assets, "fonts/cairo_800.ttf").also { w800 = it }
                weight >= 600 -> w600 ?: Typeface.createFromAsset(ctx.assets, "fonts/cairo_600.ttf").also { w600 = it }
                else -> w400 ?: Typeface.createFromAsset(ctx.assets, "fonts/cairo_400.ttf").also { w400 = it }
            }
        } catch (t: Throwable) {
            if (weight >= 700) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }
}

/** size in CSS px, optional line-height multiplier, optional letter-spacing in px. */
fun TextView.cssText(size: Float, weight: Int, color: Int, lineHeight: Float = 0f, letterSpacingPx: Float = 0f) {
    typeface = Fonts.of(context, weight)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(size))
    setTextColor(color)
    includeFontPadding = false
    if (lineHeight > 0f) {
        val fm = paint.fontMetrics
        val natural = fm.descent - fm.ascent
        val target = dp(size * lineHeight)
        setLineSpacing(target - natural, 1f)
    }
    if (letterSpacingPx != 0f) letterSpacing = letterSpacingPx / size
}

fun argb(a: Float, r: Int, g: Int, b: Int): Int =
    (Math.round(a * 255) shl 24) or (r shl 16) or (g shl 8) or b

fun radii4(tl: Float, tr: Float, br: Float, bl: Float): FloatArray =
    floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)

fun radii4(r: Float): FloatArray = radii4(r, r, r, r)

/**
 * Rounded rectangle with an optional border and CSS-style drop shadow.
 * Uses a cached bitmap for modest sizes (so Paint#setShadowLayer composites on hardware canvas),
 * and automatically falls back to direct vector drawing if allocation is too large or fails with OOM.
 */
class RRDrawable(
    private val fill: Int,
    private val radii: FloatArray,
    private val borderColor: Int = 0,
    private val borderW: Float = 0f,
    private val shadowColor: Int = 0,
    private val shadowBlur: Float = 0f,
    private val shadowDy: Float = 0f,
    private val shaderFor: ((Int, Int) -> Shader?)? = null
) : Drawable() {

    private var cache: Bitmap? = null
    private var pad = 0f
    private var fallbackMode = false
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackPath = Path()
    private val fallbackRect = RectF()
    private val fallbackMatrix = Matrix()

    override fun onBoundsChange(bounds: Rect) {
        cache?.let { if (!it.isRecycled) it.recycle() }
        cache = null
        fallbackMode = false
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return

        val estimatedPad = if (shadowBlur > 0f) shadowBlur * 1.7f + Math.abs(shadowDy) else 0f
        val estPixels = (w.toLong() + (estimatedPad * 2f).toLong()) * (h.toLong() + (estimatedPad * 2f).toLong())
        // Skip caching bitmaps larger than ~1.5M pixels (~6MB) to avoid OOM on tall sheets/bubbles
        if (fallbackMode || estPixels > 1_500_000L) {
            drawDirect(canvas, b)
            return
        }

        var bmp = cache
        if (bmp == null || bmp.isRecycled) {
            bmp = render(w, h)
            if (bmp == null) {
                fallbackMode = true
                drawDirect(canvas, b)
                return
            }
            cache = bmp
        }
        canvas.drawBitmap(bmp, b.left - pad, b.top - pad, null)
    }

    private fun drawDirect(canvas: Canvas, b: Rect) {
        val w = b.width()
        val h = b.height()
        fallbackRect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        fallbackPath.reset()
        fallbackPath.addRoundRect(fallbackRect, radii, Path.Direction.CW)
        fallbackPaint.reset()
        fallbackPaint.isAntiAlias = true
        fallbackPaint.color = fill
        val shader = shaderFor?.invoke(w, h)
        if (shader != null) {
            fallbackMatrix.setTranslate(fallbackRect.left, fallbackRect.top)
            shader.setLocalMatrix(fallbackMatrix)
            fallbackPaint.shader = shader
        }
        canvas.drawPath(fallbackPath, fallbackPaint)
        if (borderColor != 0 && borderW > 0f) {
            fallbackPaint.shader = null
            fallbackPaint.style = Paint.Style.STROKE
            fallbackPaint.strokeWidth = borderW
            fallbackPaint.color = borderColor
            val i = borderW / 2f
            fallbackRect.inset(i, i)
            fallbackPath.reset()
            fallbackPath.addRoundRect(fallbackRect, radii, Path.Direction.CW)
            canvas.drawPath(fallbackPath, fallbackPaint)
        }
    }

    private fun render(w: Int, h: Int): Bitmap? {
        return try {
            val radius = if (shadowBlur > 0f) (((shadowBlur / 2f) - 0.5f) / 0.57735f).coerceAtLeast(0.1f) else 0f
            pad = if (shadowBlur > 0f) shadowBlur * 1.7f + Math.abs(shadowDy) else 0f
            val bw = Math.max(1, (w + pad * 2f).toInt())
            val bh = Math.max(1, (h + pad * 2f).toInt())
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (shadowColor != 0 && radius > 0f) p.setShadowLayer(radius, 0f, shadowDy, shadowColor)
            p.color = fill
            val r = RectF(pad, pad, pad + w, pad + h)
            val path = Path()
            path.addRoundRect(r, radii, Path.Direction.CW)
            val shader = shaderFor?.invoke(w, h)
            if (shader != null) {
                val m = Matrix()
                m.setTranslate(r.left, r.top)
                shader.setLocalMatrix(m)
                p.shader = shader
            }
            c.drawPath(path, p)
            if (borderColor != 0 && borderW > 0f) {
                p.clearShadowLayer()
                p.shader = null
                p.style = Paint.Style.STROKE
                p.strokeWidth = borderW
                p.color = borderColor
                val i = borderW / 2f
                val r2 = RectF(r.left + i, r.top + i, r.right - i, r.bottom - i)
                val p2 = Path()
                p2.addRoundRect(r2, radii, Path.Direction.CW)
                c.drawPath(p2, p)
            }
            bmp
        } catch (t: Throwable) {
            null
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Vertical linear gradient (the page's `linear-gradient(180deg, ...)`) as a background. */
class VGradientDrawable(
    private val colors: IntArray,
    private val stops: FloatArray?,
    private val radii: FloatArray? = null
) : Drawable() {
    private var shader: Shader? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onBoundsChange(bounds: Rect) {
        val h = bounds.height().toFloat()
        if (bounds.width() <= 0 || h <= 0f) {
            shader = null
            return
        }
        shader = LinearGradient(
            0f, 0f, 0f, h,
            colors, stops, Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val s = shader ?: return
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        paint.shader = s
        if (radii == null) {
            canvas.drawRect(b, paint)
        } else {
            path.reset()
            path.addRoundRect(RectF(b), radii, Path.Direction.CW)
            canvas.drawPath(path, paint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** The page's `radial-gradient(140% 80% at 50% 30%, ...)` phone background. */
class AppBgDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: Shader? = null

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) {
            shader = null
            return
        }
        val g = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(C.BONE1, C.BONE2, C.BONE3),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        val m = Matrix()
        m.setTranslate(w * 0.5f, h * 0.30f)
        m.preScale(w * 1.4f, h * 0.8f)
        g.setLocalMatrix(m)
        shader = g
    }

    override fun draw(canvas: Canvas) {
        val s = shader ?: run {
            paint.shader = null
            paint.color = C.BONE2
            canvas.drawRect(bounds, paint)
            return
        }
        paint.shader = s
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** The 380x380 white glow behind the character on the home screen. */
class GlowDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: Shader? = null

    override fun onBoundsChange(bounds: Rect) {
        val r = Math.min(bounds.width(), bounds.height()) / 2f
        if (r <= 0f) {
            shader = null
            return
        }
        shader = RadialGradient(
            bounds.exactCenterX(), bounds.exactCenterY(), r,
            intArrayOf(
                argb(0.95f, 255, 255, 255),
                argb(0.62f, 255, 255, 255),
                argb(0f, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.42f, 0.68f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val s = shader ?: return
        paint.shader = s
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** .shadow / .band-shadow: radial ellipse fading to nothing. */
class EllipseGlowDrawable(
    private val r: Int,
    private val g: Int,
    private val b: Int,
    private val a0: Float,
    private val a1: Float,
    private val s1: Float
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shader: Shader? = null

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) {
            shader = null
            return
        }
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val radius = Math.max(w, h) / 2f
        if (radius <= 0f) {
            shader = null
            return
        }
        val grad = RadialGradient(
            cx, cy, radius,
            intArrayOf(argb(a0, r, g, b), argb(a1, r, g, b), argb(0f, r, g, b)),
            floatArrayOf(0f, s1, 1f),
            Shader.TileMode.CLAMP
        )
        val m = Matrix()
        m.setTranslate(cx, cy)
        m.preScale(w / 2f / radius, h / 2f / radius)
        grad.setLocalMatrix(m)
        shader = grad
    }

    override fun draw(canvas: Canvas) {
        val s = shader ?: return
        paint.shader = s
        canvas.drawRect(bounds, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
