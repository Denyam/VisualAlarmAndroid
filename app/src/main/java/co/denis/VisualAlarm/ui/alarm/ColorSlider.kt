package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Slider range shared by every RGB slider (hoisted out of the per-frame path). */
private val colorSliderRange = 0f..1f

/**
 * A single RGB channel slider row, extracted into its own composable so that
 * dragging one slider only recomposes that row — not the whole colour picker
 * dialog (and not the fully controlled hex TextField).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ColorSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = colorSliderRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
