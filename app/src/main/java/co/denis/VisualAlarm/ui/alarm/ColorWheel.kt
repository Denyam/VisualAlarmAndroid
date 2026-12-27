package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * A simple hue/saturation colour wheel.
 *
 * Tapping or dragging anywhere within the wheel selects a colour based on:
 *   - angle from centre  → hue
 *   - distance from centre → saturation (0 at centre, 1 at edge)
 *
 * Brightness (value) is always 1f so the wheel shows fully saturated, bright
 * colours.
 *
 * @param selectedColor Currently selected colour.
 * @param onColorChange Callback with the newly selected colour.
 * @param diameter Diameter of the wheel (in dp).
 */
@Composable
fun ColorWheel(
    selectedColor: Color,
    onColorChange: (Color) -> Unit,
    diameter: Dp = 200.dp
) {
    val hsb = colorToHsb(selectedColor)

    Canvas(
        modifier = Modifier
            .size(diameter)
            .semantics {
                contentDescription = "Colour wheel. Drag to select hue and saturation."
            }
            .pointerInput(key1 = Unit) {
                detectTapGestures(
                    onPress = { offset: Offset ->
                        val color = offsetToColor(offset, size.width.toFloat())
                        onColorChange(color)
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset: Offset ->
                        val color = offsetToColor(offset, size.width.toFloat())
                        onColorChange(color)
                    },
                    onDrag = { change: PointerInputChange, _: Offset ->
                        change.consume()
                        val pos = Offset(change.position.x, change.position.y)
                        val color = offsetToColor(pos, size.width.toFloat())
                        onColorChange(color)
                    }
                )
            }
    ) {
        val radius = size.width / 2f
        val center = Offset(radius, radius)

        // Sweep gradient gives the hue around the circle.
        val sweepBrush = Brush.sweepGradient(
            center = center,
            colors = listOf(
                Color.Red, Color(1f, 1f, 0f), Color.Green, Color(0f, 1f, 1f),
                Color.Blue, Color(1f, 0f, 1f), Color.Red
            )
        )

        // Draw the hue wheel.
        drawCircle(
            brush = sweepBrush,
            radius = radius,
            center = center
        )

        // Draw a cursor dot at the current colour position.
        val cursorPos = hsbToOffset(hsb, radius, center)
        drawCircle(
            color = Color.White,
            radius = 6f,
            center = cursorPos
        )
        drawCircle(
            color = selectedColor,
            radius = 4f,
            center = cursorPos
        )
    }
}

/** Converts an offset within the wheel to a Color. */
private fun offsetToColor(offset: Offset, diameterPx: Float): Color {
    val radius = diameterPx / 2f
    val centerX = diameterPx / 2f
    val centerY = diameterPx / 2f
    val dx = offset.x - centerX
    val dy = offset.y - centerY
    val distance = Math.hypot(dx.toDouble(), dy.toDouble())

    // Angle in degrees, 0° = right (red), increasing counter-clockwise.
    var angle = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (angle < 0f) angle += 360f

    // Saturation = distance from centre, clamped to 0..1.
    val saturation = (distance / radius).toFloat().coerceIn(0f, 1f)

    // Convert HSV → RGB. Hue = angle, Saturation = distance, Value = 1.
    val (r, g, b) = hsvToRgb(angle, saturation, 1f)
    return Color(
        red = r,
        green = g,
        blue = b,
        alpha = 1f
    )
}

/** Converts a Color to HSB (hue 0-360, saturation 0-1, brightness 0-1). */
private fun colorToHsb(color: Color): FloatArray {
    val red = color.red
    val green = color.green
    val blue = color.blue
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val diff = max - min

    var hue = 0f
    if (diff != 0f) {
        hue = when (max) {
            red -> (60f * ((green - blue) / diff) + 360f) % 360f
            green -> (60f * ((blue - red) / diff) + 120f) % 360f
            blue -> (60f * ((red - green) / diff) + 240f) % 360f
            else -> 0f
        }
    }
    val saturation = if (max == 0f) 0f else (diff / max)

    return floatArrayOf(hue, saturation, max)
}

/** Converts HSB to an offset within the wheel. */
private fun hsbToOffset(hsb: FloatArray, radius: Float, center: Offset): Offset {
    val hue = hsb[0]
    val saturation = hsb[1]
    val angle = (hue * kotlin.math.PI / 180f).toFloat()
    val distance = saturation * radius
    return Offset(
        center.x + distance * cos(angle),
        center.y + distance * sin(angle)
    )
}

/** Converts HSV to RGB components (each 0-1). */
private fun hsvToRgb(h: Float, s: Float, v: Float): Triple<Float, Float, Float> {
    val c = v * s
    val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
    val m = v - c

    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }

    return Triple(r + m, g + m, b + m)
}

private fun cos(radians: Float) = kotlin.math.cos(radians.toDouble()).toFloat()
private fun sin(radians: Float) = kotlin.math.sin(radians.toDouble()).toFloat()
private fun maxOf(a: Float, b: Float, c: Float) = kotlin.math.max(kotlin.math.max(a, b), c)
private fun minOf(a: Float, b: Float, c: Float) = kotlin.math.min(kotlin.math.min(a, b), c)
