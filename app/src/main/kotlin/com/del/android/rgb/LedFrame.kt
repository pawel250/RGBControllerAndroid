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

/**
 * Ramka sterująca, zgodna z USART1_IRQHandler w firmware STM32:
 * START, R1, G1, B1, R2, G2, B2, flagi, STOP.
 */
object LedFrame {
    const val START = 1
    const val STOP = 3
    const val FLAG_POWER_ON = 0b01
    const val FLAG_AUTO_COLOR = 0b10

    fun build(channel1: Rgb, channel2: Rgb, powerOn: Boolean, autoColor: Boolean): ByteArray {
        val flags = (if (powerOn) FLAG_POWER_ON else 0) or (if (autoColor) FLAG_AUTO_COLOR else 0)
        return byteArrayOf(
            START.toByte(),
            channel1.r.toByte(), channel1.g.toByte(), channel1.b.toByte(),
            channel2.r.toByte(), channel2.g.toByte(), channel2.b.toByte(),
            flags.toByte(),
            STOP.toByte(),
        )
    }
}
