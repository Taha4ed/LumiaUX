// LumiaUX, 2026-12-13. HyperOS adaptation based on CherryPick Icons 0.3.3 (GPL-3.0).
// Adapted from CherryPick Icons v0.3.3, by immorgue and contributors.
// Original method: ui/AppearanceIcons.kt, extractFlatGlyph.
// License: GNU GPL version 3. See COPYING and NOTICE.md.

package com.cosmod.launcherglass.hyperos

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

internal object GlyphExtraction {
    fun extractFlatGlyph(stock: Bitmap): Bitmap? {
        val pixels = IntArray(stock.width * stock.height)
        stock.getPixels(pixels, 0, stock.width, 0, 0, stock.width, stock.height)
        val buckets = IntArray(4096)
        var count = 0
        for (color in pixels) if (Color.alpha(color) > 200) {
            val key = (Color.red(color) shr 4 shl 8) or (Color.green(color) shr 4 shl 4) or (Color.blue(color) shr 4)
            buckets[key]++
            count++
        }
        val dominant = buckets.indices.maxByOrNull { buckets[it] } ?: return null
        if (count == 0 || buckets[dominant] < count * .25f) return null
        val red = ((dominant shr 8) and 15) * 16 + 8
        val green = ((dominant shr 4) and 15) * 16 + 8
        val blue = (dominant and 15) * 16 + 8
        var foreground = 0
        for (index in pixels.indices) {
            val color = pixels[index]
            val difference = maxOf(kotlin.math.abs(Color.red(color) - red),
                kotlin.math.abs(Color.green(color) - green), kotlin.math.abs(Color.blue(color) - blue))
            val coverage = ((difference - 28) / 110f).coerceIn(0f, 1f)
            val alpha = (Color.alpha(color) * coverage).roundToInt()
            if (alpha >= 192) foreground++
            pixels[index] = alpha shl 24 or 0xffffff
        }
        if (foreground < count / 50 || foreground > count / 2) return null
        return Bitmap.createBitmap(pixels, stock.width, stock.height, Bitmap.Config.ARGB_8888)
    }
}
