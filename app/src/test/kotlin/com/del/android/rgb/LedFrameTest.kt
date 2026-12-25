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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LedFrameTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `uklad ramki zgodny z firmware`() {
        assertArrayEquals(
            bytes(1, 255, 128, 0, 10, 20, 30, 0b11, 3),
            LedFrame.build(Rgb(255, 128, 0), Rgb(10, 20, 30), powerOn = true, autoColor = true),
        )
    }

    @Test
    fun `flagi sa niezalezne`() {
        val c = Rgb(0, 0, 0)
        assertEquals(0, LedFrame.build(c, c, powerOn = false, autoColor = false)[7].toInt())
        assertEquals(1, LedFrame.build(c, c, powerOn = true, autoColor = false)[7].toInt())
        assertEquals(2, LedFrame.build(c, c, powerOn = false, autoColor = true)[7].toInt())
    }
}
