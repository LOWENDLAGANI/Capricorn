// OKLCH tone generator, ported from Openmi-Android's ui/PaletteMaker.kt
// (itself adapted from Orion-Store, GPL-3.0). sRGB -> OKLab -> LCH, then gamut-fitted
// tonal steps so any seed colour can produce a full Material 3 tonal palette.
package com.capricorn.chat.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

internal object Tone {
    private fun linear(c: Double) = if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4)
    private fun gamma(c: Double) = if (c <= .0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - .055

    /** Returns (chroma, hue degrees) for an ARGB colour. */
    fun lch(argb: Int): Pair<Double, Double> {
        val r = linear(((argb shr 16) and 255) / 255.0)
        val g = linear(((argb shr 8) and 255) / 255.0)
        val b = linear((argb and 255) / 255.0)
        val l = cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
        val m = cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
        val s = cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
        val a = 1.9779984951 * l - 2.4285922050 * m + .4505937099 * s
        val bb = .0259040371 * l + .7827717662 * m - .8086757660 * s
        return hypot(a, bb) to (Math.toDegrees(atan2(bb, a)) + 360) % 360
    }

    private fun rgb(lightness: Double, a: Double, b: Double): DoubleArray {
        val l = (lightness + .3963377774 * a + .2158037573 * b).let { it * it * it }
        val m = (lightness - .1055613458 * a - .0638541728 * b).let { it * it * it }
        val s = (lightness - .0894841775 * a - 1.2914855480 * b).let { it * it * it }
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + .2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s,
            -.0041960863 * l - .7034186147 * m + 1.7076147010 * s,
        )
    }

    /** Tonal step [tone] (0..100) at a hue and chroma, gamut-clamped to sRGB. */
    fun at(hue: Double, chroma: Double, tone: Double): Int {
        if (tone <= 0) return 0xFF000000.toInt()
        if (tone >= 100) return 0xFFFFFFFF.toInt()
        val y = if (tone > 8) ((tone + 16) / 116).pow(3) else tone / 903.2962962
        val ca = cos(Math.toRadians(hue))
        val sa = sin(Math.toRadians(hue))

        fun solve(c: Double): DoubleArray {
            var lo = 0.0
            var hi = 1.0
            var out = rgb(.5, c * ca, c * sa)
            repeat(22) {
                val mid = (lo + hi) / 2
                out = rgb(mid, c * ca, c * sa)
                if (.2126 * out[0] + .7152 * out[1] + .0722 * out[2] < y) lo = mid else hi = mid
            }
            return out
        }

        fun fits(p: DoubleArray) = p.all { it in -1e-4..1.0001 }

        var best = solve(chroma)
        if (!fits(best)) {
            best = solve(0.0)
            var lo = 0.0
            var hi = chroma
            repeat(14) {
                val mid = (lo + hi) / 2
                val p = solve(mid)
                if (fits(p)) {
                    best = p
                    lo = mid
                } else {
                    hi = mid
                }
            }
        }
        fun ch(v: Double) = (gamma(v.coerceIn(0.0, 1.0)) * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(best[0]) shl 16) or (ch(best[1]) shl 8) or ch(best[2])
    }

    fun color(hue: Double, chroma: Double, tone: Double) = Color(at(hue, chroma, tone))
}
