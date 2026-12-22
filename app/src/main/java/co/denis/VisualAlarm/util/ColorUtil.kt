package co.denis.VisualAlarm.util

import androidx.compose.ui.graphics.Color

fun colorFromHex(hex: String): Color {
    return try {
        val colorInt = android.graphics.Color.parseColor(hex)
        val red = ((colorInt shr 16) and 0xFF).toFloat() / 255f
        val green = ((colorInt shr 8) and 0xFF).toFloat() / 255f
        val blue = (colorInt and 0xFF).toFloat() / 255f
        Color(red, green, blue, 1f)
    } catch (_: Exception) {
        Color.White
    }
}

fun toHexString(color: Color): String {
    val red = (color.red * 255).toInt()
    val green = (color.green * 255).toInt()
    val blue = (color.blue * 255).toInt()
    return String.format("#%02X%02X%02X", red, green, blue)
}
