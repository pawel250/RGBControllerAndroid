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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

fun Rgb.toComposeColor() = Color(r, g, b)

private val WheelColors = listOf(
    Color.Red, Color.Magenta, Color.Blue, Color.Cyan, Color.Green, Color.Yellow, Color.Red,
)
private val WheelThickness = 32.dp
private val PointerRadius = 20.dp
private val HaloRadius = 26.dp
private val BarThickness = 16.dp
private val HaloColor = Color.Black.copy(alpha = 0.3f)
private const val CENTER_RATIO = 0.4f

/** Koło odcieni; lewa połowa środka pokazuje kanał 1, prawa kanał 2. */
@Composable
fun ColorWheel(
    hue: Float,
    channel1: Rgb,
    channel2: Rgb,
    onHueChange: (Float) -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnHueChange by rememberUpdatedState(onHueChange)
    val currentOnCenterClick by rememberUpdatedState(onCenterClick)
    val description = stringResource(R.string.color_wheel)

    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val halo = HaloRadius.toPx()
                val radius = size.width / 2f - halo
                fun report(position: Offset) {
                    val v = position - center
                    // Odcienie rosną przeciwnie do ruchu wskazówek zegara.
                    currentOnHueChange((-atan2(v.y, v.x) * 180f / PI.toFloat()).mod(360f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val distance = (down.position - center).getDistance()
                    if (distance <= radius * CENTER_RATIO) {
                        down.consume()
                        currentOnCenterClick()
                    } else if (distance in (radius - halo)..(radius + halo)) {
                        down.consume()
                        report(down.position)
                        drag(down.id) {
                            it.consume()
                            report(it.position)
                        }
                    }
                }
            },
    ) {
        val radius = size.minDimension / 2 - HaloRadius.toPx()
        drawCircle(
            Brush.sweepGradient(WheelColors, center),
            radius,
            style = Stroke(WheelThickness.toPx()),
        )

        val centerRadius = radius * CENTER_RATIO
        val arcTopLeft = center - Offset(centerRadius, centerRadius)
        val arcSize = Size(centerRadius * 2, centerRadius * 2)
        drawArc(channel1.toComposeColor(), 90f, 180f, true, arcTopLeft, arcSize)
        drawArc(channel2.toComposeColor(), 270f, 180f, true, arcTopLeft, arcSize)
        drawCircle(Color.Gray, centerRadius, style = Stroke(1.dp.toPx()))

        val angle = -hue * PI.toFloat() / 180f
        drawPointer(
            center + Offset(cos(angle), sin(angle)) * radius,
            ChannelColor.of(hue, 0.5f).rgb.toComposeColor(),
        )
    }
}

/** Pasek od bieli, przez pełny kolor, do czerni. */
@Composable
fun SaturationValueBar(
    color: ChannelColor,
    onBarChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnBarChange by rememberUpdatedState(onBarChange)
    val description = stringResource(R.string.color_bar)

    Canvas(
        modifier
            .height(HaloRadius * 2)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                val inset = HaloRadius.toPx()
                fun report(x: Float) =
                    currentOnBarChange(((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    report(down.position.x)
                    drag(down.id) {
                        it.consume()
                        report(it.position.x)
                    }
                }
            },
    ) {
        val inset = HaloRadius.toPx()
        val length = size.width - 2 * inset
        val thickness = BarThickness.toPx()
        val pure = ChannelColor.of(color.hue, 0.5f).rgb.toComposeColor()
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(Color.White, pure, Color.Black), startX = inset, endX = inset + length,
            ),
            topLeft = Offset(inset, center.y - thickness / 2),
            size = Size(length, thickness),
            cornerRadius = CornerRadius(thickness / 2),
        )
        drawPointer(Offset(inset + length * color.bar, center.y), color.rgb.toComposeColor())
    }
}

private fun DrawScope.drawPointer(position: Offset, color: Color) {
    drawCircle(HaloColor, HaloRadius.toPx(), position)
    drawCircle(color, PointerRadius.toPx(), position)
}
