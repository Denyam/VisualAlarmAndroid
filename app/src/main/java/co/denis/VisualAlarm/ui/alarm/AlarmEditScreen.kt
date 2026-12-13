package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import co.denis.VisualAlarm.R
import co.denis.VisualAlarm.StoredAlarm
import co.denis.VisualAlarm.Hour
import co.denis.VisualAlarm.Minute
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.tooling.preview.Preview
import android.content.res.Configuration
import co.denis.VisualAlarm.ui.theme.VisualAlarmTheme

internal data class DayItem(
    val dayOfWeek: Int,
    val longNameRes: Int,
    val shortNameRes: Int
)

private val dayMap = mapOf(
    Calendar.SUNDAY to DayItem(Calendar.SUNDAY, R.string.day_sun_long, R.string.day_sun_short),
    Calendar.MONDAY to DayItem(Calendar.MONDAY, R.string.day_mon_long, R.string.day_mon_short),
    Calendar.TUESDAY to DayItem(Calendar.TUESDAY, R.string.day_tue_long, R.string.day_tue_short),
    Calendar.WEDNESDAY to DayItem(Calendar.WEDNESDAY, R.string.day_wed_long, R.string.day_wed_short),
    Calendar.THURSDAY to DayItem(Calendar.THURSDAY, R.string.day_thu_long, R.string.day_thu_short),
    Calendar.FRIDAY to DayItem(Calendar.FRIDAY, R.string.day_fri_long, R.string.day_fri_short),
    Calendar.SATURDAY to DayItem(Calendar.SATURDAY, R.string.day_sat_long, R.string.day_sat_short)
)

internal fun getOrderedWeekDays(context: android.content.Context): List<DayItem> {
    val locale = if (context.resources.configuration.locales.size() > 0) context.resources.configuration.locales[0] else java.util.Locale.getDefault()
    val calendar = Calendar.getInstance(locale)
    val firstDayOfWeek = calendar.firstDayOfWeek
    val days = mutableListOf<DayItem>()
    for (offset in 0..6) {
        val dayOfWeek = ((firstDayOfWeek - 1 + offset) % 7) + 1
        dayMap[dayOfWeek]?.let { days.add(it) }
    }
    return days
}

/**
 * Shared alarm editing fields content (repeat days, snooze toggle, snooze duration).
 * This is the reusable core used by [AlarmEditContent].
 *
 * @param alarm The alarm being edited, or null for adding a new alarm
 * @param repeatDays Current repeat days selection, updated on change
 * @param onRepeatDaysChange Callback when repeat days change
 * @param snoozeEnabled Current snooze enabled state, updated on change
 * @param onSnoozeEnabledChange Callback when snooze enabled changes
 * @param sliderPosition Current snooze duration slider position (1-20), updated on change
 * @param onSliderPositionChange Callback when slider position changes
 * @param horizontalPadding Horizontal padding for the content
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditFieldsContent(
    alarm: StoredAlarm?,
    repeatDays: Set<Int>,
    onRepeatDaysChange: (Set<Int>) -> Unit,
    snoozeEnabled: Boolean,
    onSnoozeEnabledChange: (Boolean) -> Unit,
    sliderPosition: Float,
    onSliderPositionChange: (Float) -> Unit,
    gradualIncreaseEnabled: Boolean,
    onGradualIncreaseEnabledChange: (Boolean) -> Unit,
    gradualIncreaseDuration: Float,
    onGradualIncreaseDurationChange: (Float) -> Unit,
    horizontalPadding: Dp = 16.dp
) {
    val context = LocalContext.current

    var snoozeStringIsEmpty by rememberSaveable { mutableStateOf(false) }

    fun snoozeDuration() = sliderPosition.roundToInt()

    fun clampedSnoozeDuration(enteredDuration: String) = max(
        1,
        min(
            enteredDuration.toIntOrNull() ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES,
            20)
    )

    fun snoozeString() = if (snoozeStringIsEmpty) "" else snoozeDuration().toString()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Repeat days
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stringResource(R.string.repeat_label), style = MaterialTheme.typography.bodyLarge)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 0.dp, end = horizontalPadding)
            ) {
                items(getOrderedWeekDays(context)) { dayItem ->
                    val isSelected = repeatDays.contains(dayItem.dayOfWeek)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (isSelected) {
                                onRepeatDaysChange(repeatDays - dayItem.dayOfWeek)
                            } else {
                                onRepeatDaysChange(repeatDays + dayItem.dayOfWeek)
                            }
                        },
                        label = { Text(text = stringResource(dayItem.shortNameRes), style = MaterialTheme.typography.labelLarge) },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    )
                }
            }
        }

        // Snooze toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stringResource(R.string.snooze_label), style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = snoozeEnabled,
                onCheckedChange = onSnoozeEnabledChange
            )
        }

        // Snooze duration - animated visibility preserves layout space during animation
        AnimatedVisibility(visible = snoozeEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = stringResource(R.string.snooze_duration_label), style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Slider(
                        modifier = Modifier.weight(1f),
                        value = sliderPosition,
                        valueRange = 1f..20f,
                        onValueChange = { newValue ->
                            snoozeStringIsEmpty = false
                            onSliderPositionChange(newValue)
                        }
                    )
                    androidx.compose.material3.TextField(
                        value = snoozeString(),
                        onValueChange = { newValue ->
                            snoozeStringIsEmpty = newValue.isEmpty()
                            if (newValue.isNotEmpty()) {
                                onSliderPositionChange(clampedSnoozeDuration(newValue).toFloat())
                            }
                        },
                        modifier = Modifier.width(60.dp),
                        singleLine = true
                    )
                    Text(text = stringResource(R.string.snooze_duration_minutes_suffix), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Gradual increase toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stringResource(R.string.gradual_increase_label), style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = gradualIncreaseEnabled,
                onCheckedChange = onGradualIncreaseEnabledChange
            )
        }

        // Gradual increase duration - animated visibility preserves layout space during animation
        AnimatedVisibility(visible = gradualIncreaseEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = stringResource(R.string.gradual_increase_duration_label), style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Slider(
                        modifier = Modifier.weight(1f),
                        value = gradualIncreaseDuration,
                        valueRange = 15f..300f,
                        steps = 19,
                        onValueChange = { newValue ->
                            onGradualIncreaseDurationChange(newValue)
                        }
                    )
                    androidx.compose.material3.TextField(
                        value = gradualIncreaseDuration.roundToInt().toString(),
                        onValueChange = { newValue ->
                            if (newValue.isNotEmpty()) {
                                val clamped = newValue.toIntOrNull()?.coerceIn(15, 300) ?: 60
                                onGradualIncreaseDurationChange(clamped.toFloat())
                            }
                        },
                        modifier = Modifier.width(60.dp),
                        singleLine = true
                    )
                    Text(text = stringResource(R.string.gradual_increase_duration_seconds_suffix), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Reusable inline alarm editing content.
 * Can be used in expanded alarm rows, bottom sheets, or dialogs.
 *
 * @param alarm The alarm being edited, or null for adding a new alarm
 * @param onSave Called when any value changes: (hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays, gradualIncreaseEnabled, gradualIncreaseDurationSeconds)
 * @param onCancel Called when user cancels editing (only for new alarms)
 * @param onDelete Called when user deletes the alarm (only for existing alarms)
 * @param initialHour Initial hour value (used when time picker is handled externally)
 * @param initialMinute Initial minute value (used when time picker is handled externally)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContent(
    alarm: StoredAlarm?,
    onSave: (Int, Int, Boolean, Int, Set<Int>, Boolean, Int) -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)? = null,
    initialHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    initialMinute: Int = Calendar.getInstance().get(Calendar.MINUTE)
) {
    // Initial values from alarm or defaults
    var repeatDays by rememberSaveable { mutableStateOf<Set<Int>>(alarm?.repeatDays ?: emptySet()) }
    var snoozeEnabled by rememberSaveable { mutableStateOf(alarm?.snoozeEnabled ?: true) }
    var sliderPosition by remember {
        mutableStateOf(
            (alarm?.snoozeDurationMinutes ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES).toFloat()
        )
    }
    var gradualIncreaseEnabled by rememberSaveable { mutableStateOf(alarm?.gradualIncreaseEnabled ?: false) }
    var gradualIncreaseDuration by remember {
        mutableStateOf(
            (alarm?.gradualIncreaseDurationSeconds ?: StoredAlarm.DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS).toFloat()
        )
    }

    val isNewAlarm = alarm == null || alarm.id == "__new__"

    // Auto-save helper: calls onSave with current values
    fun autoSave() {
        onSave(
            initialHour,
            initialMinute,
            snoozeEnabled,
            sliderPosition.roundToInt(),
            repeatDays,
            gradualIncreaseEnabled,
            gradualIncreaseDuration.roundToInt()
        )
    }

    // Debounced auto-save for slider/text field changes
    // Only saves after user stops interacting for 300ms
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    LaunchedEffect(sliderPosition) {
        snapshotFlow { sliderPosition }
            .debounce(300)
            .distinctUntilChanged()
            .collect { autoSave() }
    }
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    LaunchedEffect(gradualIncreaseDuration) {
        snapshotFlow { gradualIncreaseDuration }
            .debounce(300)
            .distinctUntilChanged()
            .collect { autoSave() }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        AlarmEditFieldsContent(
            alarm = alarm,
            repeatDays = repeatDays,
            onRepeatDaysChange = { newDays ->
                repeatDays = newDays
                autoSave()
            },
            snoozeEnabled = snoozeEnabled,
            onSnoozeEnabledChange = { newValue ->
                snoozeEnabled = newValue
                autoSave()
            },
            sliderPosition = sliderPosition,
            onSliderPositionChange = { newPosition ->
                sliderPosition = newPosition
                // autoSave() is called by debounced flow after 300ms of inactivity
            },
            gradualIncreaseEnabled = gradualIncreaseEnabled,
            onGradualIncreaseEnabledChange = { newValue ->
                gradualIncreaseEnabled = newValue
                autoSave()
            },
            gradualIncreaseDuration = gradualIncreaseDuration,
            onGradualIncreaseDurationChange = { newValue ->
                gradualIncreaseDuration = newValue
                // autoSave() is called by debounced flow after 300ms of inactivity
            },
            horizontalPadding = 16.dp
        )

        // Action buttons - only Cancel for new alarms, only Delete for existing alarms
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isNewAlarm) {
                    // Cancel button for new alarms
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(text = stringResource(R.string.cancel_button), fontSize = 16.sp)
                    }
                } else {
                    // Delete button for existing alarms
                    onDelete?.let { deleteAction ->
                        Button(
                            onClick = {
                                deleteAction()
                                onCancel()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Text(text = stringResource(R.string.delete_button), fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

@Preview(
    name = "Add Alarm Inline",
    showBackground = true,
    showSystemUi = true,
    widthDp = 360,
    heightDp = 600
)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContentAddPreview() {
    VisualAlarmTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            AlarmEditContent(
                alarm = null,
                onSave = { _, _, _, _, _, _, _ -> },
                onCancel = { },
                onDelete = null,
                initialHour = 7,
                initialMinute = 30
            )
        }
    }
}

@Preview(
    name = "Edit Alarm Inline",
    showBackground = true,
    showSystemUi = true,
    widthDp = 360,
    heightDp = 600
)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContentEditPreview() {
    VisualAlarmTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            val mockAlarm = StoredAlarm(
                id = "alarm-1",
                requestCode = 123,
                hour = Hour.require(7),
                minute = Minute.require(30),
                enabled = true,
                snoozeEnabled = true,
                snoozeDurationMinutes = 10,
                repeatDays = setOf(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY),
                gradualIncreaseEnabled = true,
                gradualIncreaseDurationSeconds = 60
            )
            AlarmEditContent(
                alarm = mockAlarm,
                onSave = { _, _, _, _, _, _, _ -> },
                onCancel = { },
                onDelete = { },
                initialHour = 7,
                initialMinute = 30
            )
        }
    }
}

@Preview(
    name = "Edit Alarm Inline - Snooze Disabled",
    showBackground = true,
    showSystemUi = true,
    widthDp = 360,
    heightDp = 600
)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContentSnoozeDisabledPreview() {
    VisualAlarmTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            val mockAlarm = StoredAlarm(
                id = "alarm-2",
                requestCode = 456,
                hour = Hour.require(22),
                minute = Minute.require(0),
                enabled = true,
                snoozeEnabled = false,
                snoozeDurationMinutes = 9,
                repeatDays = emptySet(),
                gradualIncreaseEnabled = false,
                gradualIncreaseDurationSeconds = 60
            )
            AlarmEditContent(
                alarm = mockAlarm,
                onSave = { _, _, _, _, _, _, _ -> },
                onCancel = { },
                onDelete = { },
                initialHour = 22,
                initialMinute = 0
            )
        }
    }
}

@Preview(
    name = "Add Alarm Inline - Dark Theme",
    showBackground = true,
    showSystemUi = true,
    widthDp = 360,
    heightDp = 600,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContentAddDarkPreview() {
    VisualAlarmTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            AlarmEditContent(
                alarm = null,
                onSave = { _, _, _, _, _, _, _ -> },
                onCancel = { },
                onDelete = null,
                initialHour = 7,
                initialMinute = 30
            )
        }
    }
}
