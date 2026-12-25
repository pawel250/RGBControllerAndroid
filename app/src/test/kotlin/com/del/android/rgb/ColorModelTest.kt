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

import org.junit.Assert.assertEquals
import org.junit.Test

class ColorModelTest {
    @Test
    fun `kolory podstawowe na kole`() {
        assertEquals(Rgb(255, 0, 0), ChannelColor.of(0f, 0.5f).rgb)
        assertEquals(Rgb(255, 0, 0), ChannelColor.of(360f, 0.5f).rgb)
        assertEquals(Rgb(0, 255, 0), ChannelColor.of(120f, 0.5f).rgb)
        assertEquals(Rgb(0, 0, 255), ChannelColor.of(240f, 0.5f).rgb)
        assertEquals(Rgb(128, 255, 0), ChannelColor.of(90f, 0.5f).rgb)
    }

    @Test
    fun `konce paska to biel i czern`() {
        assertEquals(Rgb(255, 255, 255), ChannelColor.of(200f, 0f).rgb)
        assertEquals(Rgb(0, 0, 0), ChannelColor.of(200f, 1f).rgb)
    }

    @Test
    fun `polozenie wskaznikow odtwarzane z rgb`() {
        val start = ChannelColor.of(0f, 0.5f)
        for (hue in 0 until 360 step 15) {
            for (bar in listOf(0.2f, 0.5f, 0.7f)) {
                val expected = ChannelColor.of(hue.toFloat(), bar)
                val actual = start.withRgb(expected.rgb)
                assertEquals(expected.rgb, actual.rgb)
                assertEquals(expected.bar, actual.bar, 0.01f)
                val diff = (expected.hue - actual.hue + 180f).mod(360f) - 180f
                assertEquals(0f, diff, 1.5f)
            }
        }
    }

    @Test
    fun `wpisany kolor nie jest zaokraglany a szarosc zachowuje odcien`() {
        val color = ChannelColor.of(200f, 0.5f).withRgb(Rgb(50, 50, 50))
        assertEquals(Rgb(50, 50, 50), color.rgb)
        assertEquals(200f, color.hue, 0f)
        assertEquals(1f, ChannelColor.of(200f, 0.5f).withRgb(Rgb(0, 0, 0)).bar, 0f)
    }
}
