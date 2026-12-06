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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onSaveAlarm: (String?, Int, Int, Boolean, Int, Set<Int>) -> Unit,
    isPermissionFlowRunning: MutableState<Boolean>
) {
    val context = LocalContext.current
    // Observe alarms from StateFlow - triggers recomposition on change.
    val persisted by alarmStore.alarms.collectAsState()

    // Track which alarm is currently expanded (null = none, "new" = adding new alarm)
    val expandedAlarmId = remember { mutableStateOf<String?>(null) }

    // Create a temporary "new alarm" entry for the add flow
    val newAlarmEntry = remember {
        StoredAlarm(
            id = "__new__",
            requestCode = -1,
            hour = Hour.require(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)),
            minute = Minute.require(Calendar.getInstance().get(Calendar.MINUTE)),
            enabled = true,
            snoozeEnabled = true,
            snoozeDurationMinutes = StoredAlarm.DEFAULT_SNOOZE_MINUTES,
            repeatDays = emptySet()
        )
    }

    // Build the list of alarms to display, with the new alarm entry at the top when adding
    val displayAlarms = remember(persisted, expandedAlarmId.value) {
        if (expandedAlarmId.value == "__new__") {
            listOf(newAlarmEntry) + persisted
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
        // Insert new alarm entry at top and expand it
        expandedAlarmId.value = "__new__"
    }

    fun onSaveAlarmInline(hour: Int, minute: Int, snoozeEnabled: Boolean, snoozeDurationMinutes: Int, repeatDays: Set<Int>) {
        val alarmId = expandedAlarmId.value
        onSaveAlarm(if (alarmId == "__new__") null else alarmId, hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays)
        expandedAlarmId.value = null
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
        onAlarmClick = { alarm -> onAlarmClick(alarm) },
        expandedAlarmId = expandedAlarmId,
        onSaveAlarmInline = { hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays ->
            onSaveAlarmInline(hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays)
        },
        onCancelAlarmInline = { onCancelAlarmInline() },
        isPermissionFlowRunning = isPermissionFlowRunning
    )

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
    onAlarmClick: (StoredAlarm) -> Unit,
    expandedAlarmId: MutableState<String?>,
    onSaveAlarmInline: (Int, Int, Boolean, Int, Set<Int>) -> Unit,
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
                        val isNewAlarm = alarm.id == "__new__"
                        val isExpanded = expandedAlarmId.value == alarm.id
                        AlarmItem(
                            alarm = alarm,
                            onToggle = onToggleAlarm,
                            onDelete = onDeleteAlarm,
                            onClick = { onAlarmClick(alarm) },
                            expanded = isExpanded,
                            onExpandChanged = { newExpanded ->
                                if (!newExpanded) {
                                    onCancelAlarmInline()
                                }
                            },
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
