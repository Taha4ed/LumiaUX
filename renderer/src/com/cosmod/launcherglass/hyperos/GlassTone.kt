// LumiaUX, 2026-12-13. HyperOS adaptation based on CherryPick Icons 0.3.3 (GPL-3.0).
package com.cosmod.launcherglass.hyperos

/** Preserve interior contrast when a flattened launcher tile lacks a monochrome layer. */
internal object GlassTone {
    fun convert(input: IntArray): IntArray {
        val histogram = IntArray(256)
        fun luma(color: Int) = ((color ushr 16 and 255) * 77 +
            (color ushr 8 and 255) * 150 + (color and 255) * 29) shr 8
        for (color in input) if (color ushr 24 > 150) histogram[luma(color)]++
        val peak = histogram.indices.maxByOrNull { histogram[it] } ?: 0
        val total = histogram.sum()
        val isolated = histogram[peak] > total / 5
        return IntArray(input.size) { i ->
            val color = input[i]
            val value = luma(color)
            val contrast = kotlin.math.abs(value - peak)
            val opacity = if (isolated) (contrast * 3).coerceIn(25, 255) else 45 + value * 210 / 255
            val alpha = (color ushr 24) * opacity / 255
            (alpha shl 24) or 0xffffff
        }
    }
}
