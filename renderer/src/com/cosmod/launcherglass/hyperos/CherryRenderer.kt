// LumiaUX, 2026-12-13. HyperOS adaptation based on CherryPick Icons 0.3.3 (GPL-3.0).
package com.cosmod.launcherglass.hyperos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import com.cosmod.launcherglass.util.AutoGlyphTone
import com.cosmod.launcherglass.util.AutoIconPalette
import com.cosmod.launcherglass.util.AutoIconStyle
import com.cosmod.launcherglass.util.IconColorTheme
import com.cosmod.launcherglass.util.IconPalette
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Static HyperOS renderer using CherryPick Icons v0.3.3 palette and glyph processing. GPL-3.0. */
object CherryRenderer {
    private const val SIZE = 256
    private var glassPlate: Bitmap? = null
    private val palettes = HashMap<Pair<Boolean, Boolean>, IconPalette>(4)

    @JvmStatic
    @Synchronized
    fun resetPalette() {
        glassPlate?.recycle()
        glassPlate = null
        palettes.clear()
        AutoIconPalette.invalidateWallpaper()
    }

    /** Returns a mutable, transparent-corner ARGB_8888 bitmap owned by the caller. */
    @JvmStatic
    fun render(context: Context, source: Drawable?, label: String, style: Int, dark: Boolean, pkg: String): Bitmap {
        return draw(context, source, label, style, dark, pkg, null)
    }

    @JvmStatic
    fun preview(context: Context, draft: Bundle, dark: Boolean, pkg: String): Bitmap =
        draw(context, null, "", 2, dark, pkg, draft)

    @JvmStatic
    fun previewApp(context: Context, draft: Bundle, dark: Boolean, style: Int,
                   source: Drawable?, label: String, pkg: String): Bitmap =
        draw(context, source, label, style, dark, pkg, draft)

    private fun draw(context: Context, source: Drawable?, label: String, style: Int,
                     dark: Boolean, pkg: String, draft: Bundle?): Bitmap {
        val flux = style != 0
        val glass = style == 2
        val palette = palette(context, flux, dark)
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val prefs = context.getSharedPreferences("material", Context.MODE_PRIVATE)
        fun setting(key: String, default: Int) = draft?.getInt(key, default) ?: prefs.getInt(key, default)
        val hue = setting("hue", 210).toFloat()
        val reflect = setting("reflect", 70)
        val tinted = draft?.getBoolean("tint") ?: prefs.getBoolean("tint", false)
        val satin = glass && (draft?.getBoolean("satin") ?: prefs.getBoolean("satin",false))
        val ink = when {
            !glass -> palette.foreground
            tinted -> Color.HSVToColor(floatArrayOf(hue, if (dark) .38f else .8f, if (dark) 1f else .38f))
            dark -> Color.WHITE
            else -> 0xff202633.toInt()
        }
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        var samplePlate: Bitmap? = null
        if (glass) {
            if (draft != null || glassPlate == null) {
                val plate = Bitmap.createBitmap(
                GlassLens.pixels(if (tinted) Color.HSVToColor(floatArrayOf(hue, .6f, .85f)) else if (satin) 0xffcdb197.toInt() else palette.background,
                    dark, setting("opacity", 32), if (setting("relief",0)==0 && (draft?.getBoolean("cherry") ?: prefs.getBoolean("cherry",false))) 0 else reflect,
                    setting("edgeLight", 30), setting("edgeShadow", 15),
                    draft?.getBoolean("solid") ?: prefs.getBoolean("solid", true),
                    setting("radius", 65), setting("angle", 0), setting("width", 11), setting("margin", 0),
                    draft?.getBoolean("frost") ?: prefs.getBoolean("frost", false), setting("relief",0), satin),
                SIZE, SIZE, Bitmap.Config.ARGB_8888
                )
                if (draft == null) glassPlate = plate else samplePlate = plate
            }
            // Keep the glyph transparent until the two native layers are exported.
        } else {
            drawPlate(canvas, paint, palette, flux, dark)
        }
        val mark = if (glass) SystemMarks.create(pkg) else null
        val glyph = mark?.let { Glyph(it, true) } ?: source?.let { extractGlyph(it, glass) }
        if (glyph == null) {
            drawInitial(canvas, paint, label, ink)
        } else try {
            val bounds = GlassLens.contentBounds(pixels(glyph.bitmap))
            val src = Rect(bounds[0], bounds[1], bounds[2], bounds[3])
            val scale = (if (glass) setting("size", 180).toFloat() * (121 - setting("margin", 0)) / 121f else 180f) / maxOf(src.width(), src.height())
            val x = src.width() * scale / 2
            val y = src.height() * scale / 2
            val dst = RectF(128f - x, 128f - y, 128f + x, 128f + y)
            if (glass) paint.alpha = (setting("inkAlpha", 100) * 2.55f).roundToInt()
            if (glyph.mask) {
                paint.colorFilter = if (glass) android.graphics.PorterDuffColorFilter(
                    ink, android.graphics.PorterDuff.Mode.SRC_IN
                ) else palette.filter
                canvas.drawBitmap(glyph.bitmap, src, dst, paint)
            } else if (glass) {
                paint.colorFilter = android.graphics.PorterDuffColorFilter(ink, android.graphics.PorterDuff.Mode.SRC_IN)
                val toned = GlassTone.convert(pixels(glyph.bitmap))
                val relief = Bitmap.createBitmap(toned, SIZE, SIZE, Bitmap.Config.ARGB_8888)
                try {
                    canvas.drawBitmap(relief, src, dst, paint)
                } finally {
                    relief.recycle()
                }
            } else {
                val pixels = pixels(glyph.bitmap)
                val relief = AutoGlyphTone.apply(pixels, SIZE, SIZE, palette.foreground, dark,
                    if (flux) palette.background else null, translucent = flux)
                val colored = Bitmap.createBitmap(relief, SIZE, SIZE, Bitmap.Config.ARGB_8888)
                try {
                    canvas.drawBitmap(colored, src, dst, paint)
                } finally {
                    colored.recycle()
                }
            }
        } finally {
            glyph.bitmap.recycle()
        }
        if (glass) {
            // Restrict edge glints and inner shading to the glyph silhouette.
            paint.reset()
            paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
            paint.shader = LinearGradient(66f, 30f, 170f, 225f,
                intArrayOf(0, 0x08ffffff, 0x00ffffff, 0x32ffffff, 0),
                floatArrayOf(0f,.35f,.56f,.76f,1f), Shader.TileMode.CLAMP)
            paint.alpha = (reflect * 2.55f).roundToInt()
            canvas.drawPaint(paint)
            if (satin) {
                val rgba = pixels(result)
                GlassLens.emboss(rgba, setting("angle",0), reflect, setting("edgeShadow",34))
                result.setPixels(rgba,0,SIZE,0,0,SIZE,SIZE)
            }
            samplePlate?.let {
                paint.reset()
                paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OVER)
                canvas.drawBitmap(it, 0f, 0f, paint)
                it.recycle()
            }
        }
        return result
    }

    @JvmStatic
    fun plate(): Bitmap = checkNotNull(glassPlate)

    @JvmStatic
    fun initial(context: Context, label: String, style: Int, dark: Boolean): Bitmap =
        render(context, null, label, style, dark, "")

    @Synchronized
    private fun palette(context: Context, flux: Boolean, dark: Boolean): IconPalette =
        palettes.getOrPut(flux to dark) {
            val settings = Bundle().apply {
                putInt(AutoIconStyle.LOOK, if (flux) AutoIconStyle.TINTED else AutoIconStyle.DEFAULT)
                val theme = if (dark) IconColorTheme.DARK else IconColorTheme.LIGHT
                putInt(AutoIconStyle.THEME, theme)
                putInt(AutoIconStyle.DEFAULT_THEME, theme)
            }
            runCatching { AutoIconPalette.resolve(context, settings, dark) }.getOrNull() ?: IconPalette(
                custom = true,
                background = if (dark) 0xff30384c.toInt() else 0xffdbe4fa.toInt(),
                foreground = if (dark) 0xffd8e3ff.toInt() else 0xff182b4b.toInt(),
                autoDark = dark,
            )
        }

    private fun drawPlate(canvas: Canvas, paint: Paint, palette: IconPalette, flux: Boolean, dark: Boolean) {
        val rect = RectF(9f, 9f, 247f, 247f)
        val radius = if (flux) 66f else 58f
        if (!flux) {
            paint.color = palette.background
            canvas.drawRoundRect(rect, radius, radius, paint)
            return
        }
        paint.shader = LinearGradient(30f, 15f, 220f, 246f,
            intArrayOf(mix(palette.background, Color.WHITE, if (dark) .21f else .42f), palette.background,
                mix(palette.background, Color.BLACK, if (dark) .36f else .19f)),
            floatArrayOf(0f, .54f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, radius, radius, paint)
        val edge = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.shader = LinearGradient(26f, 16f, 209f, 230f,
            intArrayOf(0xc8ffffff.toInt(), 0x34ffffff, 0x4c000000),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(edge, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
    }

    private data class Glyph(val bitmap: Bitmap, val mask: Boolean)

    private fun extractGlyph(drawable: Drawable, glass: Boolean): Glyph? {
        if (drawable is AdaptiveIconDrawable) {
            if (Build.VERSION.SDK_INT >= 33) {
                drawable.monochrome?.let { mono ->
                    val bitmap = rasterize(mono, 4)
                    if (usableMask(bitmap, 248)) return Glyph(bitmap, true)
                    bitmap.recycle()
                }
            }
            drawable.foreground?.let { foreground ->
                val bitmap = rasterize(foreground, 4)
                if (usableMask(bitmap, 248)) return Glyph(bitmap, true)
                bitmap.recycle()
            }
        }
        val stock = rasterize(drawable, 4)
        GlyphExtraction.extractFlatGlyph(stock)?.let { mask ->
            if (usableMask(mask, 248)) {
                stock.recycle()
                return Glyph(mask, true)
            }
            mask.recycle()
        }
        if (!pixels(stock).any { Color.alpha(it) > 100 }) {
            stock.recycle()
            return null
        }
        return Glyph(stock, !glass && usableMask(stock, 248))
    }

    private fun usableMask(bitmap: Bitmap, side: Int): Boolean {
        val data = pixels(bitmap)
        val bounds = GlassLens.contentBounds(data)
        val area = (bounds[2] - bounds[0]) * (bounds[3] - bounds[1])
        val opaque = data.count { Color.alpha(it) >= 192 }
        if (opaque !in (side * side / 60)..(area * 7 / 10)) return false
        // A single tint would erase internal details on a multicolored foreground.
        val first = data.first { Color.alpha(it) >= 192 }
        val different = data.count { value ->
            Color.alpha(value) >= 192 && (kotlin.math.abs(Color.red(value) - Color.red(first)) +
                kotlin.math.abs(Color.green(value) - Color.green(first)) +
                kotlin.math.abs(Color.blue(value) - Color.blue(first))) > 100
        }
        return different < opaque / 12
    }

    private fun rasterize(drawable: Drawable, inset: Int): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val available = SIZE - inset * 2
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: available
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: available
        val scale = min(available.toFloat() / width, available.toFloat() / height)
        val w = (width * scale).roundToInt().coerceAtLeast(1)
        val h = (height * scale).roundToInt().coerceAtLeast(1)
        val left = (SIZE - w) / 2
        val top = (SIZE - h) / 2
        val target = Rect(left, top, left + w, top + h)
        val bitmap = (drawable as? BitmapDrawable)?.bitmap
        if (bitmap != null && Build.VERSION.SDK_INT >= 26 && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)?.let { readable ->
                try {
                    canvas.drawBitmap(readable, null, target, Paint(Paint.FILTER_BITMAP_FLAG))
                } finally {
                    readable.recycle()
                }
            }
            return out
        }
        synchronized(drawable) {
            val previous = Rect(drawable.bounds)
            try {
                drawable.bounds = target
                drawable.draw(canvas)
            } finally {
                drawable.bounds = previous
            }
        }
        return out
    }

    private fun pixels(bitmap: Bitmap): IntArray = IntArray(SIZE * SIZE).also {
        bitmap.getPixels(it, 0, SIZE, 0, 0, SIZE, SIZE)
    }

    private fun drawInitial(canvas: Canvas, paint: Paint, label: String, color: Int) {
        val trimmed = label.trim().ifEmpty { "?" }
        val initial = trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).uppercase(Locale.ROOT)
        paint.color = color
        paint.textSize = 148f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        canvas.drawText(initial, SIZE / 2f, SIZE / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    private fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(a: Int, b: Int) = (a + (b - a) * amount).roundToInt()
        return Color.rgb(channel(Color.red(from), Color.red(to)), channel(Color.green(from), Color.green(to)),
            channel(Color.blue(from), Color.blue(to)))
    }
}


