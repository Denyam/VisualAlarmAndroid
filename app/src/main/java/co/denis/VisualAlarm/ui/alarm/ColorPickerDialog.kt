package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.debounce
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.denis.VisualAlarm.R
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Colour picker dialog composable. Allows picking a colour via RGB sliders
 * with a preview swatch and hex input.
 *
 * @param title Dialog title.
 * @param currentColor Current hex colour string (e.g. "#FFFFFF").
 * @param onColorChange Callback with the new hex colour string.
 * @param onDismiss Dismiss callback.
 * @param onReset Reset to default ("#FFFFFF") callback.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerDialog(
    title: String,
    currentColor: String,
    onColorChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onReset: () -> Unit
) {
    // Parse hex string to int ARGB
    val initialColor = android.graphics.Color.parseColor(currentColor)
    var red by remember { mutableStateOf((initialColor shr 16 and 0xff).toFloat() / 255f) }
    var green by remember { mutableStateOf((initialColor shr 8 and 0xff).toFloat() / 255f) }
    var blue by remember { mutableStateOf((initialColor and 0xff).toFloat() / 255f) }

    val rgbColor = androidx.compose.ui.graphics.Color(red, green, blue, 1f)

    // The hex field keeps its own text. Sliders only update the colour channels
    // and the preview swatch - they don't rewrite this field on every frame of
    // a drag. A fully controlled TextField is recomposed and re-measured each
    // time its value changes, which was the main source of the visible lag.
    var hexValue by remember { mutableStateOf(currentColor) }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    LaunchedEffect(Unit) {
        snapshotFlow {
            Color(red, green, blue, 1f)
        }
        .debounce(100)
        .collect { color ->
            hexValue = toHexString(color)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .padding(24.dp)
                .background(MaterialTheme.colorScheme.surface)
                .width(320.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )

                // Colour preview swatch
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(rgbColor)
                        .align(Alignment.CenterHorizontally)
                )

                ColorSlider("Red", red) { red = it }
                ColorSlider("Green", green) { green = it }
                ColorSlider("Blue", blue) { blue = it }

                // Hex text field
                androidx.compose.material3.TextField(
                    value = hexValue,
                    onValueChange = { newValue ->
                        hexValue = newValue
                        if (newValue.startsWith("#")) {
                            try {
                                val parsed = android.graphics.Color.parseColor(newValue)
                                red = (parsed shr 16 and 0xff).toFloat() / 255f
                                green = (parsed shr 8 and 0xff).toFloat() / 255f
                                blue = (parsed and 0xff).toFloat() / 255f
                            } catch (_: Exception) {
                                // Ignore invalid hex input
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onReset()
                            onDismiss()
                        }
                    ) {
                        Text(text = stringResource(R.string.blinking_screen_colors_reset))
                    }
                    TextButton(
                        onClick = onDismiss
                    ) {
                        Text(text = stringResource(R.string.cancel_button))
                    }
                    Button(
                        onClick = {
                            onColorChange(toHexString(rgbColor))
                            onDismiss()
                        }
                    ) {
                        Text(text = stringResource(R.string.ok_button))
                    }
                }
            }
        }
    }
}

/**
 * Helper to convert a Compose Color to a hex string like "#RRGGBB".
 */
private fun toHexString(color: androidx.compose.ui.graphics.Color): String {
    val red = (color.red * 255).toInt()
    val green = (color.green * 255).toInt()
    val blue = (color.blue * 255).toInt()
    return String.format("#%02X%02X%02X", red, green, blue)
}
