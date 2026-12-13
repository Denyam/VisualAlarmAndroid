package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import co.denis.VisualAlarm.AlarmStore
import co.denis.VisualAlarm.StoredAlarm
import co.denis.VisualAlarm.Hour
import co.denis.VisualAlarm.Minute
import co.denis.VisualAlarm.R
import co.denis.VisualAlarm.ui.theme.onScrim
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(
    alarmStore: AlarmStore,
    onToggleAlarm: (String, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onSaveAlarm: (String?, Int, Int, Boolean, Int, Set<Int>, Boolean, Int) -> Unit,
    isPermissionFlowRunning: MutableState<Boolean>
) {
    val context = LocalContext.current
    // Observe alarms from StateFlow - triggers recomposition on change.
    val persisted by alarmStore.alarms.collectAsState()

    // Track which alarm is currently expanded (null = none, "new" = adding new alarm)
    val expandedAlarmId = remember { mutableStateOf<String?>(null) }

    // Time picker state
    var showTimePickerDialog by remember { mutableStateOf<Boolean>(false) }
    var timePickerTargetAlarmId by remember { mutableStateOf<String?>(null) }
    var selectedHour by rememberSaveable { mutableStateOf<Int>(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by rememberSaveable { mutableStateOf<Int>(Calendar.getInstance().get(Calendar.MINUTE)) }
    val is24Hour = co.denis.VisualAlarm.util.TimeFormatUtil.is24HourFormat(context)
    val timePickerState = rememberTimePickerState(
        initialHour = selectedHour,
        initialMinute = selectedMinute,
        is24Hour = is24Hour
    )
    DisposableEffect(selectedHour, selectedMinute) {
        timePickerState.hour = selectedHour
        timePickerState.minute = selectedMinute
        onDispose { }
    }

    // Create a temporary "new alarm" entry for the add flow
    val newAlarmEntry = remember { mutableStateOf<StoredAlarm>(
        StoredAlarm(
            id = "__new__",
            requestCode = -1,
            hour = Hour.require(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),
            minute = Minute.require(Calendar.getInstance().get(Calendar.MINUTE)),
            enabled = true,
            snoozeEnabled = true,
            snoozeDurationMinutes = StoredAlarm.DEFAULT_SNOOZE_MINUTES,
            repeatDays = emptySet(),
            gradualIncreaseEnabled = false,
            gradualIncreaseDurationSeconds = StoredAlarm.DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS
        )
    ) }

    // Build the list of alarms to display, with the new alarm entry at the top when adding
    val displayAlarms = remember(persisted, expandedAlarmId.value, newAlarmEntry.value) {
        if (expandedAlarmId.value == "__new__") {
            listOf(newAlarmEntry.value) + persisted
        } else {
            persisted
        }
    }

    fun onAlarmClick(alarm: StoredAlarm) {
        // If clicking the same expanded alarm, collapse it
        expandedAlarmId.value = if (expandedAlarmId.value == alarm.id) {
             null
        } else {
            // Expand the clicked alarm (collapses any other)
            alarm.id
        }
    }

    fun onAddAlarm() {
        // Update new alarm entry with current time
        val now = Calendar.getInstance()
        newAlarmEntry.value = newAlarmEntry.value.copy(
            hour = Hour.require(now.get(Calendar.HOUR_OF_DAY)),
            minute = Minute.require(now.get(Calendar.MINUTE))
        )
        // Insert new alarm entry at top, expand it, and show time picker immediately
        expandedAlarmId.value = "__new__"
        // Show time picker immediately for new alarm
        timePickerTargetAlarmId = "__new__"
        selectedHour = newAlarmEntry.value.hour.value
        selectedMinute = newAlarmEntry.value.minute.value
        showTimePickerDialog = true
    }

    fun onTimeClick(alarm: StoredAlarm) {
        // Open time picker for this alarm
        timePickerTargetAlarmId = alarm.id
        selectedHour = alarm.hour.value
        selectedMinute = alarm.minute.value
        showTimePickerDialog = true
    }

    fun onExpandClick(alarm: StoredAlarm) {
        // Toggle expansion for this alarm
        expandedAlarmId.value = if (expandedAlarmId.value == alarm.id) {
            null
        } else {
            alarm.id
        }
    }

    fun onSaveAlarmInline(hour: Int, minute: Int, snoozeEnabled: Boolean, snoozeDurationMinutes: Int, repeatDays: Set<Int>, gradualIncreaseEnabled: Boolean, gradualIncreaseDurationSeconds: Int) {
        val alarmId = expandedAlarmId.value
        onSaveAlarm(if (alarmId == "__new__") null else alarmId, hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays, gradualIncreaseEnabled, gradualIncreaseDurationSeconds)
    }

    fun onCancelAlarmInline() {
        expandedAlarmId.value = null
    }

    fun onDeleteAlarmInline(alarmId: String) {
        onDeleteAlarm(alarmId)
        if (expandedAlarmId.value == alarmId) {
            expandedAlarmId.value = null
        }
    }

    AlarmListContent(
        alarms = displayAlarms,
        persistedAlarms = persisted,
        onToggleAlarm = onToggleAlarm,
        onDeleteAlarm = { id -> onDeleteAlarmInline(id) },
        onAddAlarm = { onAddAlarm() },
        onTimeClick = { alarm -> onTimeClick(alarm) },
        onExpandClick = { alarm -> onExpandClick(alarm) },
        expandedAlarmId = expandedAlarmId,
        onSaveAlarmInline = { hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays, gradualIncreaseEnabled, gradualIncreaseDurationSeconds ->
            onSaveAlarmInline(hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays, gradualIncreaseEnabled, gradualIncreaseDurationSeconds)
        },
        onCancelAlarmInline = { onCancelAlarmInline() },
        isPermissionFlowRunning = isPermissionFlowRunning
    )

    // Time Picker Dialog
    if (showTimePickerDialog) {
        TimePickerDialog(
            onDismiss = { showTimePickerDialog = false },
            onConfirm = { hour, minute ->
                val targetAlarmId = timePickerTargetAlarmId
                if (targetAlarmId != null) {
                    val targetAlarm = displayAlarms.find { it.id == targetAlarmId }
                    if (targetAlarm != null) {
                        val repeatDays = targetAlarm.repeatDays
                        val snoozeEnabled = targetAlarm.snoozeEnabled
                        val snoozeDurationMinutes = targetAlarm.snoozeDurationMinutes
                        val gradualIncreaseEnabled = targetAlarm.gradualIncreaseEnabled
                        val gradualIncreaseDurationSeconds = targetAlarm.gradualIncreaseDurationSeconds
                        onSaveAlarm(
                            if (targetAlarmId == "__new__") null else targetAlarmId,
                            hour,
                            minute,
                            snoozeEnabled,
                            snoozeDurationMinutes,
                            repeatDays,
                            gradualIncreaseEnabled,
                            gradualIncreaseDurationSeconds
                        )
                        if (targetAlarmId == "__new__") {
                            expandedAlarmId.value = null
                        }
                    }
                }
                showTimePickerDialog = false
            },
            initialHour = selectedHour,
            initialMinute = selectedMinute,
            is24Hour = is24Hour
        )
    }

    // Loading overlay during permission flow
    if (isPermissionFlowRunning.value) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
                // Consume all touch input so taps can't fall through to the
                // alarm list / buttons underneath while the flow is running.
                .pointerInput(Unit) { detectTapGestures { } },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.onScrim)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    stringResource(R.string.toast_setting_up_alarm),
                    color = MaterialTheme.colorScheme.onScrim,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
fun AlarmListContent(
    alarms: List<StoredAlarm>,
    persistedAlarms: List<StoredAlarm>,
    onToggleAlarm: (String, Boolean) -> Unit,
    onDeleteAlarm: (String) -> Unit,
    onAddAlarm: () -> Unit,
    onTimeClick: (StoredAlarm) -> Unit,
    onExpandClick: (StoredAlarm) -> Unit,
    expandedAlarmId: MutableState<String?>,
    onSaveAlarmInline: (Int, Int, Boolean, Int, Set<Int>, Boolean, Int) -> Unit,
    onCancelAlarmInline: () -> Unit,
    isPermissionFlowRunning: MutableState<Boolean>
) {
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.alarms_screen_title),
                style = MaterialTheme.typography.headlineLarge
            )

//            Text(
//                text = "For Sophie",
//                style = MaterialTheme.typography.headlineMedium
//            )

            if (persistedAlarms.isEmpty() && expandedAlarmId.value != "__new__") {
                Text(
                    text = stringResource(R.string.empty_alarms_text),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(alarms, key = { it.id }) { alarm ->
                        val isExpanded = expandedAlarmId.value == alarm.id
                        AlarmItem(
                            alarm = alarm,
                            onToggle = onToggleAlarm,
                            onDelete = onDeleteAlarm,
                            onTimeClick = { onTimeClick(alarm) },
                            onExpandClick = { onExpandClick(alarm) },
                            modifier = Modifier.animateItem(),
                            expanded = isExpanded,
                            onSave = if (isExpanded) onSaveAlarmInline else null,
                            onCancel = if (isExpanded) onCancelAlarmInline else null,
                            enabled = !isPermissionFlowRunning.value
                        )
                    }
                }
            }

            // Add a new alarm button (hidden when new alarm is being added)
            if (expandedAlarmId.value != "__new__") {
                Button(
                    onClick = onAddAlarm,
                    enabled = !isPermissionFlowRunning.value,
                    // Keep the button above the system gesture/navigation bar
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    Text(text = stringResource(R.string.add_alarm_button), fontSize = 18.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = is24Hour
    )
    Dialog(
        onDismissRequest = onDismiss,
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
                        onClick = onDismiss
                    ) {
                        Text(stringResource(R.string.cancel_button))
                    }
                    TextButton(
                        onClick = {
                            onConfirm(timePickerState.hour, timePickerState.minute)
                        }
                    ) {
                        Text(stringResource(R.string.ok_button))
                    }
                }
            }
        }
    }
}
