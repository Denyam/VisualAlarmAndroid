package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import co.denis.VisualAlarm.R
import co.denis.VisualAlarm.StoredAlarm
import co.denis.VisualAlarm.Hour
import co.denis.VisualAlarm.Minute
import co.denis.VisualAlarm.util.TimeFormatUtil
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
    val calendar = Calendar.getInstance(context.resources.configuration.locales.get(0))
    val firstDayOfWeek = calendar.firstDayOfWeek
    val days = mutableListOf<DayItem>()
    for (offset in 0..6) {
        val dayOfWeek = ((firstDayOfWeek - 1 + offset) % 7) + 1
        dayMap[dayOfWeek]?.let { days.add(it) }
    }
    return days
}

/**
 * Reusable inline alarm editing content.
 * Can be used in expanded alarm rows, bottom sheets, or dialogs.
 *
 * @param alarm The alarm being edited, or null for adding a new alarm
 * @param onSave Called when user saves: (hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays)
 * @param onCancel Called when user cancels editing
 * @param onDelete Called when user deletes the alarm (only for existing alarms)
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditContent(
    alarm: StoredAlarm?,
    onSave: (Int, Int, Boolean, Int, Set<Int>) -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var showTimePickerDialog by remember { mutableStateOf(false) }

    // Initial values from alarm or defaults
    val currentTime = Calendar.getInstance()
    var selectedHour by rememberSaveable {
        mutableStateOf(alarm?.hour?.value ?: currentTime.get(Calendar.HOUR_OF_DAY))
    }

    var selectedMinute by rememberSaveable {
        mutableStateOf(alarm?.minute?.value ?: currentTime.get(Calendar.MINUTE))
    }

    var repeatDays by rememberSaveable { mutableStateOf<Set<Int>>(alarm?.repeatDays ?: emptySet()) }
    var snoozeEnabled by rememberSaveable { mutableStateOf(alarm?.snoozeEnabled ?: true) }
    var sliderPosition by remember {
        mutableStateOf(
            (alarm?.snoozeDurationMinutes ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES).toFloat()
        )
    }

    fun snoozeDuration() = sliderPosition.roundToInt()

    fun clampedSnoozeDuration(enteredDuration: String) = max(
        1,
        min(
            enteredDuration.toIntOrNull() ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES,
            20)
    )

    fun snoozeString() = snoozeDuration().toString()

    val context = LocalContext.current
    // Use system 12/24 hour format setting
    val is24Hour = TimeFormatUtil.is24HourFormat(context)

    // TimePicker state for the dialog
    val timePickerState = rememberTimePickerState(
        initialHour = selectedHour,
        initialMinute = selectedMinute,
        is24Hour = is24Hour
    )

    // Sync timePickerState with selectedHour/selectedMinute
    DisposableEffect(selectedHour, selectedMinute) {
        timePickerState.hour = selectedHour
        timePickerState.minute = selectedMinute
        onDispose { }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Title
        Text(
            text = if (alarm == null) stringResource(R.string.add_alarm_sheet_title) else stringResource(R.string.edit_alarm_sheet_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        // Time picker button
        Button(
            onClick = { showTimePickerDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.time_label),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = TimeFormatUtil.formatTime(context, selectedHour, selectedMinute),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Repeat days
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stringResource(R.string.repeat_label), style = MaterialTheme.typography.bodyLarge)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 0.dp, end = 16.dp)
            ) {
                items(getOrderedWeekDays(context)) { dayItem ->
                    val isSelected = repeatDays.contains(dayItem.dayOfWeek)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (isSelected) {
                                repeatDays = repeatDays - dayItem.dayOfWeek
                            } else {
                                repeatDays = repeatDays + dayItem.dayOfWeek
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
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stringResource(R.string.snooze_label), style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = snoozeEnabled,
                onCheckedChange = { snoozeEnabled = it }
            )
        }

        // Snooze duration - animated visibility preserves layout space during animation
        AnimatedVisibility(visible = snoozeEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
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
                            sliderPosition = newValue
                        }
                    )
                    androidx.compose.material3.TextField(
                        value = snoozeString(),
                        onValueChange = { newValue ->
                            sliderPosition = clampedSnoozeDuration(newValue).toFloat()
                        },
                        modifier = Modifier.width(60.dp),
                        singleLine = true
                    )
                    Text(text = stringResource(R.string.snooze_duration_minutes_suffix), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Action buttons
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
                // Delete button (only for editing existing alarm)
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

                // Cancel button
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

                // Save button
                Button(
                    onClick = {
                        onSave(
                            selectedHour,
                            selectedMinute,
                            snoozeEnabled,
                            snoozeDuration(),
                            repeatDays
                        )
                        onCancel()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = if (alarm == null) stringResource(R.string.add_button) else stringResource(R.string.save_button), fontSize = 16.sp)
                }
            }
        }
    }

    // Time Picker Dialog
    if (showTimePickerDialog) {
        Dialog(
            onDismissRequest = { showTimePickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier.padding(24.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        stringResource(R.string.select_time_dialog_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TimePicker(
                        state = timePickerState,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showTimePickerDialog = false }
                        ) {
                            Text(stringResource(R.string.cancel_button))
                        }
                        TextButton(
                            onClick = {
                                selectedHour = timePickerState.hour
                                selectedMinute = timePickerState.minute
                                showTimePickerDialog = false
                            }
                        ) {
                            Text(stringResource(R.string.ok_button))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
@Deprecated(
    "Use AlarmEditContent instead. This bottom sheet version is kept for backward compatibility.",
    ReplaceWith("AlarmEditContent(alarm, onSave, onCancel, onDelete)")
)
fun AlarmEditSheetContent(
    alarm: StoredAlarm?,
    onSave: (Int, Int, Boolean, Int, Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var showTimePickerDialog by remember { mutableStateOf(false) }

    // Initial values from alarm or defaults
    val currentTime = Calendar.getInstance()
    var selectedHour by rememberSaveable {
        mutableStateOf(alarm?.hour?.value ?: currentTime.get(Calendar.HOUR_OF_DAY))
    }

    var selectedMinute by rememberSaveable {
        mutableStateOf(alarm?.minute?.value ?: currentTime.get(Calendar.MINUTE))
    }

    var repeatDays by rememberSaveable { mutableStateOf<Set<Int>>(alarm?.repeatDays ?: emptySet()) }
    var snoozeEnabled by rememberSaveable { mutableStateOf(alarm?.snoozeEnabled ?: true) }
    var sliderPosition by remember {
        mutableStateOf(
            (alarm?.snoozeDurationMinutes ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES) .toFloat()
        )
    }

    fun snoozeDuration() = sliderPosition.roundToInt()

    fun clampedSnoozeDuration(enteredDuration: String) = max(
        1,
        min(
            enteredDuration.toIntOrNull() ?: StoredAlarm.DEFAULT_SNOOZE_MINUTES,
            20)
    )

    fun snoozeString() = snoozeDuration().toString()

    val context = LocalContext.current
    // Use system 12/24 hour format setting
    val is24Hour = TimeFormatUtil.is24HourFormat(context)

    // TimePicker state for the dialog
    val timePickerState = rememberTimePickerState(
        initialHour = selectedHour,
        initialMinute = selectedMinute,
        is24Hour = is24Hour
    )

    // Sync timePickerState with selectedHour/selectedMinute
    DisposableEffect(selectedHour, selectedMinute) {
        timePickerState.hour = selectedHour
        timePickerState.minute = selectedMinute
        onDispose { }
    }

    // Use a Column with fixed button section at bottom
    // Wrap in Box with bottom alignment to pin buttons
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Content column - sits above buttons, scrollable if needed
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 88.dp) // Space for buttons (approx 56dp + padding)
                .padding(top = 0.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Title
            Text(
                text = if (alarm == null) stringResource(R.string.add_alarm_sheet_title) else stringResource(R.string.edit_alarm_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )

            // Time picker button
            Button(
                onClick = { showTimePickerDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.time_label),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = TimeFormatUtil.formatTime(context, selectedHour, selectedMinute),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Repeat days
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = stringResource(R.string.repeat_label), style = MaterialTheme.typography.bodyLarge)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 0.dp, end = 16.dp)
                ) {
                    items(getOrderedWeekDays(context)) { dayItem ->
                        val isSelected = repeatDays.contains(dayItem.dayOfWeek)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isSelected) {
                                    repeatDays = repeatDays - dayItem.dayOfWeek
                                } else {
                                    repeatDays = repeatDays + dayItem.dayOfWeek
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
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(R.string.snooze_label), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = snoozeEnabled,
                    onCheckedChange = { snoozeEnabled = it }
                )
            }

            // Snooze duration - animated visibility preserves layout space during animation
            AnimatedVisibility(visible = snoozeEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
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
                                sliderPosition = newValue
                            }
                        )
                        androidx.compose.material3.TextField(
                            value = snoozeString(),
                            onValueChange = { newValue ->
                                sliderPosition = clampedSnoozeDuration(newValue).toFloat()
                            },
                            modifier = Modifier.width(60.dp),
                            singleLine = true
                        )
                        Text(text = stringResource(R.string.snooze_duration_minutes_suffix), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Fixed action buttons at bottom - always visible, never overlap
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Delete button (only for editing existing alarm)
                onDelete?.let { deleteAction ->
                    Button(
                        onClick = {
                            deleteAction()
                            onDismiss()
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

                // Cancel button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text(text = stringResource(R.string.cancel_button), fontSize = 16.sp)
                }

                // Save button
                Button(
                    onClick = {
                        onSave(
                            selectedHour,
                            selectedMinute,
                            snoozeEnabled,
                            snoozeDuration(),
                            repeatDays
                        )
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = if (alarm == null) stringResource(R.string.add_button) else stringResource(R.string.save_button), fontSize = 16.sp)
                }
            }
        }
    }

    // Time Picker Dialog
    if (showTimePickerDialog) {
        Dialog(
            onDismissRequest = { showTimePickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier.padding(24.dp),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        stringResource(R.string.select_time_dialog_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TimePicker(
                        state = timePickerState,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showTimePickerDialog = false }
                        ) {
                            Text(stringResource(R.string.cancel_button))
                        }
                        TextButton(
                            onClick = {
                                selectedHour = timePickerState.hour
                                selectedMinute = timePickerState.minute
                                showTimePickerDialog = false
                            }
                        ) {
                            Text(stringResource(R.string.ok_button))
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
                onSave = { _, _, _, _, _ -> },
                onCancel = { },
                onDelete = null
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
                repeatDays = setOf(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY)
            )
            AlarmEditContent(
                alarm = mockAlarm,
                onSave = { _, _, _, _, _ -> },
                onCancel = { },
                onDelete = { }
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
                repeatDays = emptySet()
            )
            AlarmEditContent(
                alarm = mockAlarm,
                onSave = { _, _, _, _, _ -> },
                onCancel = { },
                onDelete = { }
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
                onSave = { _, _, _, _, _ -> },
                onCancel = { },
                onDelete = null
            )
        }
    }
}
