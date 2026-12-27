package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import co.denis.VisualAlarm.R
import co.denis.VisualAlarm.util.toHexString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Colour picker dialog composable. Allows picking a colour via a colour wheel
 * with a preview swatch, brightness slider and hex input.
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
    // Parse hex string to Compose Color
    val initialColor = android.graphics.Color.parseColor(currentColor)
    val initialComposeColor = Color(
        red = (initialColor shr 16 and 0xff).toFloat() / 255f,
        green = (initialColor shr 8 and 0xff).toFloat() / 255f,
        blue = (initialColor and 0xff).toFloat() / 255f,
        alpha = 1f
    )

    var selectedColor by remember { mutableStateOf(initialComposeColor) }
    var brightness by remember { mutableStateOf(1f) }

    // Apply brightness to the base colour for the preview and OK callback.
    val brightenedColor = Color(
        red = selectedColor.red * brightness,
        green = selectedColor.green * brightness,
        blue = selectedColor.blue * brightness,
        alpha = selectedColor.alpha
    )

    // The hex field keeps its own text. The colour wheel only updates the colour
    // and preview swatch - it doesn't rewrite this field on every frame of a drag.
    // A fully controlled TextField is recomposed and re-measured each time its
    // value changes, which was the main source of the visible lag.
    var hexValue by remember { mutableStateOf(currentColor) }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    LaunchedEffect(Unit) {
        snapshotFlow {
            brightenedColor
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
                        .background(brightenedColor)
                        .align(Alignment.CenterHorizontally)
                )

                // Colour wheel
                ColorWheel(
                    selectedColor = selectedColor,
                    onColorChange = { color ->
                        // Remove brightness influence: store base colour at full brightness.
                        selectedColor = Color(
                            red = color.red.coerceIn(0f, 1f),
                            green = color.green.coerceIn(0f, 1f),
                            blue = color.blue.coerceIn(0f, 1f),
                            alpha = color.alpha
                        )
                    },
                    diameter = 180.dp
                )

                // Brightness slider
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.blinking_screen_colors_bright),
                        style = MaterialTheme.typography.labelMedium
                    )

                    // Gradient bar from black (brightness 0) to selected colour (brightness 1)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { offset: Offset ->
                                        brightness =
                                            (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset: Offset ->
                                        brightness = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    },
                                    onDrag = { change: PointerInputChange, _ ->
                                        change.consume()
                                        brightness = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    }
                                )
                            }
                    ) {
                        val barWidth = size.width
                        val barHeight = size.height

                        // Draw black-to-colour gradient
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black,
                                    selectedColor
                                )
                            ),
                            size = Size(barWidth, barHeight)
                        )

                        // Draw brightness thumb
                        val thumbX = (brightness * barWidth).coerceIn(0f, barWidth - 14f)
                        val thumbSize = 14f
                        drawCircle(
                            color = Color.White,
                            radius = thumbSize / 2f,
                            center = Offset(thumbX + thumbSize / 2f, barHeight / 2f)
                        )
                    }
                }

                // Hex text field
                androidx.compose.material3.TextField(
                    value = hexValue,
                    onValueChange = { newValue ->
                        hexValue = newValue
                        if (newValue.startsWith("#")) {
                            try {
                                val parsed = android.graphics.Color.parseColor(newValue)
                                selectedColor = Color(
                                    red = (parsed shr 16 and 0xff).toFloat() / 255f,
                                    green = (parsed shr 8 and 0xff).toFloat() / 255f,
                                    blue = (parsed and 0xff).toFloat() / 255f,
                                    alpha = 1f
                                )
                                brightness = 1f
                            } catch (_: Exception) {
                                // Ignore invalid hex input
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            onReset()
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
                            onColorChange(toHexString(brightenedColor))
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
