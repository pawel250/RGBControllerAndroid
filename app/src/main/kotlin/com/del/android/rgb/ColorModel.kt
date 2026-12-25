/*
 * Copyright 2015 Paweł Domagalski
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, see <https://www.gnu.org/licenses/>.
 */
package com.del.android.rgb

import kotlin.math.abs
import kotlin.math.roundToInt

/** Kolor o składowych 0..255. */
data class Rgb(val r: Int, val g: Int, val b: Int)

/**
 * Kolor kanału wraz z położeniem wskaźników.
 *
 * @property hue odcień w stopniach, 0..360
 * @property bar położenie na pasku: 0 = biel, 0.5 = pełny kolor, 1 = czerń
 * @property rgb kolor wysyłany do sterownika; wpisany ręcznie może leżeć poza paskiem
 */
data class ChannelColor(val hue: Float, val bar: Float, val rgb: Rgb) {

    fun withHue(hue: Float) = of(hue, bar)

    fun withBar(bar: Float) = of(hue, bar)

    fun withRgb(rgb: Rgb): ChannelColor {
        val max = maxOf(rgb.r, rgb.g, rgb.b)
        val delta = max - minOf(rgb.r, rgb.g, rgb.b)
        val value = max / 255f
        val saturation = if (max == 0) 0f else delta.toFloat() / max
        val newBar = when {
            max == 0 -> 1f
            saturation < value -> saturation / 2
            else -> 1f - value / 2
        }
        // Szarości nie mają odcienia, więc wskaźnik na kole zostaje na miejscu.
        val newHue = if (delta == 0) hue else hueOf(rgb, max, delta)
        return ChannelColor(newHue, newBar, rgb)
    }

    companion object {
        fun of(hue: Float, bar: Float): ChannelColor {
            val h = hue.mod(360f)
            val b = bar.coerceIn(0f, 1f)
            val saturation = (b * 2).coerceAtMost(1f)
            val value = (2 - b * 2).coerceAtMost(1f)
            return ChannelColor(h, b, hsvToRgb(h, saturation, value))
        }

        private fun hueOf(rgb: Rgb, max: Int, delta: Int): Float {
            val sector = when (max) {
                rgb.r -> (rgb.g - rgb.b).toFloat() / delta
                rgb.g -> (rgb.b - rgb.r).toFloat() / delta + 2
                else -> (rgb.r - rgb.g).toFloat() / delta + 4
            }
            return (sector * 60).mod(360f)
        }

        private fun hsvToRgb(hue: Float, saturation: Float, value: Float): Rgb {
            val chroma = value * saturation
            val x = chroma * (1 - abs((hue / 60).mod(2f) - 1))
            val (r, g, b) = when ((hue / 60).toInt()) {
                0 -> Triple(chroma, x, 0f)
                1 -> Triple(x, chroma, 0f)
                2 -> Triple(0f, chroma, x)
                3 -> Triple(0f, x, chroma)
                4 -> Triple(x, 0f, chroma)
                else -> Triple(chroma, 0f, x)
            }
            val m = value - chroma
            fun scale(c: Float) = ((c + m) * 255).roundToInt().coerceIn(0, 255)
            return Rgb(scale(r), scale(g), scale(b))
        }
    }
}
