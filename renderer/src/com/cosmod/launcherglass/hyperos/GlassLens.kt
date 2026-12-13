// LumiaUX, 2026-12-13. HyperOS adaptation based on CherryPick Icons 0.3.3 (GPL-3.0).
// GPL-3.0. Adapted from CherryPick Icons 0.3.3 CpuLiquidGlass.kt.
// Edge refraction and directional illumination based on AndroidLiquidGlass,
// Copyright 2025 Kyant, Apache-2.0. Modified for static 256 px theme plates.
package com.cosmod.launcherglass.hyperos

import kotlin.math.*

internal object GlassLens {
    private const val SIZE = 256

    fun contentBounds(image: IntArray): IntArray {
        var left = SIZE
        var right = 0
        var top = SIZE
        var bottom = 0
        for (i in image.indices) {
            if (image[i] ushr 24 < 32) continue
            val x = i % SIZE
            val y = i / SIZE
            left = min(left, x)
            right = max(right, x + 1)
            top = min(top, y)
            bottom = max(bottom, y + 1)
        }
        if (left >= right || top >= bottom) return intArrayOf(0, 0, SIZE, SIZE)
        return intArrayOf(max(0, left - 1), max(0, top - 1), min(SIZE, right + 1), min(SIZE, bottom + 1))
    }

    fun pixels(tint: Int, dark: Boolean, opacity: Int = 32, reflect: Int = 70,
               edgeLight: Int = 0, edgeShadow: Int = 0, solid: Boolean = false, radius: Int = 65,
               angle: Int = 0, width: Int = 11, margin: Int = 0, frost: Boolean = false, relief: Int = 0): IntArray {
        val r = radius.coerceIn(24, 121).toFloat()
        val a = Math.toRadians(angle.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        val scale = 121f / (121f - margin.coerceIn(0, 22))
        val output = IntArray(SIZE * SIZE)
        for (i in output.indices) {
            val x = (i % SIZE - 127.5f) * scale
            val y = (i / SIZE - 127.5f) * scale
            val qx = abs(x) - (121f - r)
            val qy = abs(y) - (121f - r)
            val dx = max(qx, 0f)
            val dy = max(qy, 0f)
            val length = sqrt(dx * dx + dy * dy)
            val depth = r - length - min(max(qx, qy), 0f)
            if (depth <= -.5f) continue
            val u = (x*c + y*s) / 121f
            val v = (y*c - x*s) / 121f
            val strength = reflect / 100f
            if (relief > 0) {
                // Directional specular rim, inner occlusion and a broad transmitted highlight.
                val nx = if (length > 0f) sign(x)*dx/length else if (qx>qy) sign(x) else 0f
                val ny = if (length > 0f) sign(y)*dy/length else if (qy>=qx) sign(y) else 0f
                val dot = -(nx*(.54f*c-.842f*s) + ny*(.54f*s+.842f*c))
                val t = max(0f,depth)
                val weight = relief*.01f
                val span = 9f + width*.47f
                val glint = (.07f+.93f*max(dot,0f).pow(3))*(.7f+.3f*cos(4f*u-2f*v))
                val rimLight = exp(-t/2.4f)*(.24f+.82f*glint+.36f*max(-dot,0f))
                val focus = (t-4f)/span
                val caustic = exp(-focus*focus)*(.08f+.37f*max(-dot,0f).pow(2)+.16f*glint)
                val sheen = (.5f-.48f*v).coerceIn(0f,1f).pow(4)*.15f
                val light = (weight * (edgeLight*.01f*(rimLight+caustic)+strength*sheen)).coerceIn(0f,.98f)
                val shade = weight*edgeShadow*.01f*(.25f+.53f*max(dot,0f))*exp(-((t-10f)/12f).pow(2))
                val body = if (solid) 1f else opacity*.01f
                val alpha = light+(1-light)*(shade+(1-shade)*body)
                fun channelAt(bit:Int):Int {
                    val pigment = ((tint ushr bit) and 255)/255f
                    val base = if (dark) .08f+.2f*pigment else .64f+.34f*pigment
                    return (255f*(light+(1-light)*(1-shade)*body*base)/max(.001f,alpha)).roundToInt().coerceIn(0,255)
                }
                val a8 = (255f*alpha*(depth+.5f).coerceIn(0f,1f)).roundToInt()
                output[i]=(a8 shl 24) or (channelAt(16) shl 16) or (channelAt(8) shl 8) or channelAt(0)
                continue
            }
            if (frost) {
                // Broad opposing softboxes. No baked-in background or texture.
                val t = max(depth, 0f) / width.coerceIn(2, 64)
                val soft = exp(-2.25f*t*t)
                val lip = exp(-max(depth, 0f) / 3.2f)
                val beam = (.22f + .66f*v*v + .20f*v + .12f*u*v).coerceIn(.14f, 1f)
                val light = (edgeLight / 100f * (soft * (.17f + strength * .81f * beam)
                    + lip * .20f)).coerceIn(0f, 1f)
                val shade = edgeShadow / 100f * soft * (.5f - .4f*v)
                val body = if (solid) 1f else opacity / 100f
                val alpha = light + (1f-light)*(shade + (1f-shade)*body)
                fun rgb(shift: Int): Int {
                    val base = ((tint ushr shift) and 255) / 255f
                    val fill = if (dark) .09f + .20f * base else .69f + .28f * base
                    return (255f*(light + (1f-light)*(1f-shade)*body*fill)/alpha.coerceAtLeast(.001f))
                        .roundToInt().coerceIn(0,255)
                }
                val a8 = (255f * alpha * (depth+.5f).coerceIn(0f,1f)).roundToInt()
                output[i] = (a8 shl 24) or (rgb(16) shl 16) or (rgb(8) shl 8) or rgb(0)
                continue
            }
            val arc = v + .41f + .27f * u - .18f * u * u
            // Reflections fade into a uniform glass tint before reaching the contour.
            val fade = ((depth - 12f) / 32f).coerceIn(0f, 1f)
            val gloss = strength * fade * fade * (3f - 2f * fade) *
                (.56f * exp(-180f * arc * arc) + .19f * exp(-9f * (arc + .29f).pow(2)))
            // Composite the top-left highlight and bottom-right shade over the glass.
            val direction = if (length > 0f) (sign(x) * dx * (c-s) + sign(y) * dy * (c+s)) * .7071f / length else 0f
            val rim = (1f - depth / width.coerceIn(2, 64)).coerceIn(0f, 1f)
            val white = edgeLight / 100f * max(0f, -direction) * rim * rim
            val black = edgeShadow / 100f * max(0f, direction) * rim * rim
            val coverage = opacity * 2.55f
            val baseAlpha = (coverage + (255f - coverage) * gloss) * (1f - white - black)
            val opticalAlpha = baseAlpha + 255f * (white + black)
            val backing = if (solid) 255f - opticalAlpha else 0f
            val totalAlpha = opticalAlpha + backing
            fun channel(shiftBits: Int): Int {
                val base = (tint ushr shiftBits) and 255
                val value = if (dark) base * .56f + 25f else 156f + base * .28f + 16f
                val glass = value + (255f - value) * gloss
                val neutral = if (dark) 44f else 211f
                return ((glass * baseAlpha + 255f * 255f * white + neutral * backing) / totalAlpha.coerceAtLeast(1f))
                    .roundToInt().coerceIn(0, 255)
            }
            val alpha = (totalAlpha *
                (depth + .5f).coerceIn(0f, 1f)).roundToInt()
            output[i] = (alpha shl 24) or (channel(16) shl 16) or
                (channel(8) shl 8) or channel(0)
        }
        return output
    }
}
