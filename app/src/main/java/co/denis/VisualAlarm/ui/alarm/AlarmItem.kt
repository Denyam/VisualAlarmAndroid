package co.denis.VisualAlarm.ui.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.denis.VisualAlarm.R
import co.denis.VisualAlarm.StoredAlarm
import co.denis.VisualAlarm.util.TimeFormatUtil
import java.util.Calendar


@Composable
fun AlarmItem(
    alarm: StoredAlarm,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onTimeClick: () -> Unit,
    onExpandClick: () -> Unit,
    expanded: Boolean = false,
    onSave: ((Int, Int, Boolean, Int, Set<Int>) -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val repeatText = getRepeatText(context, alarm.repeatDays)

    val contentModifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainerHighest, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .animateContentSize()

    Column(
        modifier = contentModifier
    ) {
        // Header row - split into clickable zones
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Time display and repeat indicator - clickable area for time picker
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp)
                    .combinedClickable(onClick = onTimeClick),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = TimeFormatUtil.formatTime(context, alarm.hour.value, alarm.minute.value),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start
                )
                if (repeatText.isNotEmpty()) {
                    Text(
                        text = repeatText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Enable/Disable switch
            Switch(
                checked = alarm.enabled,
                onCheckedChange = if (enabled) { newEnabled ->
                    onToggle(alarm.id, newEnabled)
                } else null,
                enabled = enabled,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // Expand/collapse indicator - clickable
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) stringResource(R.string.collapse_content_description) else stringResource(R.string.expand_content_description),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 8.dp, end = 4.dp)
                    .fillMaxHeight()
                    .combinedClickable(onClick = onExpandClick)
            )

            // Empty area for expand/collapse - takes remaining space and is clickable
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .combinedClickable(onClick = onExpandClick)
            ) {}
        }

        // Expanded edit content
        AnimatedVisibility(visible = expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            AlarmEditContent(
                alarm = alarm,
                onSave = { hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays ->
                    onSave?.invoke(hour, minute, snoozeEnabled, snoozeDurationMinutes, repeatDays)
                },
                onCancel = {
                    onCancel?.invoke()
                },
                onDelete = { onDelete(alarm.id) },
                initialHour = alarm.hour.value,
                initialMinute = alarm.minute.value
            )
        }
    }
}

@Composable
fun getRepeatText(context: android.content.Context, repeatDays: Set<Int>): String {
    if (repeatDays.isEmpty()) return ""
    
    val allDays = setOf(
        Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
        Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
    )
    val weekdays = setOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
    val weekends = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
    
    if (repeatDays == allDays) {
        return stringResource(R.string.repeat_daily)
    } else if (repeatDays == weekdays) {
        return stringResource(R.string.repeat_weekdays)
    } else if (repeatDays == weekends) {
        return stringResource(R.string.repeat_weekends)
    } else {
        val dayNames = mutableListOf<String>()
        val dayMap = mapOf(
            Calendar.MONDAY to R.string.day_mon_long,
            Calendar.TUESDAY to R.string.day_tue_long,
            Calendar.WEDNESDAY to R.string.day_wed_long,
            Calendar.THURSDAY to R.string.day_thu_long,
            Calendar.FRIDAY to R.string.day_fri_long,
            Calendar.SATURDAY to R.string.day_sat_long,
            Calendar.SUNDAY to R.string.day_sun_long
        )
        // Order by locale's first day of week
        val calendar = Calendar.getInstance(context.resources.configuration.locales.get(0))
        val firstDayOfWeek = calendar.firstDayOfWeek
        val sortedDays = repeatDays.sortedBy { day ->
            ((day - firstDayOfWeek + 7) % 7)
        }
        for (day in sortedDays) {
            dayMap[day]?.let { dayNames.add(stringResource(it)) }
        }
        return dayNames.joinToString(", ")
    }
}
