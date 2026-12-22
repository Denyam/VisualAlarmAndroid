package co.denis.VisualAlarm

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import co.denis.VisualAlarm.ui.theme.VisualAlarmTheme
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import co.denis.VisualAlarm.ui.alarm.AlarmListScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var permissions: AlarmPermissions
    private val alarmStore: AlarmStore by lazy { (applicationContext as AlarmApplication).alarmStore }

    // Alarm pending to be scheduled via the permission flow (when user sets a new alarm or toggles switch ON)
    private var pendingAlarmToEnable: StoredAlarm? = null

    // Loop guard: settings screens auto-opened since the last explicit user
    // action (launch or SET ALARM tap). Each step gets one automatic attempt;
    // if the user comes back without granting, we stop instead of
    // ping-ponging back to the same screen.
    private val autoLaunchedSettings = mutableSetOf<String>()
    private var awaitingSettingsReturn = false
    private var launchFlowDone = false

    // Tracks if permission flow is running (for UI loading indicator)
    var isPermissionFlowRunning = mutableStateOf(false)
        private set

    private val postNotificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            continuePermissionFlow()
        } else {
            // Don't re-prompt; wait for the next explicit "SET ALARM" tap.
            finishFlowIncomplete(getString(R.string.notification_permission_denied))
        }
    }

    // CAMERA powers the torch strobe but is best-effort: we ask at most once
    // per explicit user action, and a denial never blocks the alarm flow.
    private var cameraPermissionRequested = false

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        continuePermissionFlow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissions = AlarmPermissions(this)
        setContent {
            VisualAlarmTheme {
                AlarmListScreen(
                    alarmStore = alarmStore,
                    onToggleAlarm = { alarmId, enabled -> onToggleAlarm(alarmId, enabled) },
                    onDeleteAlarm = { alarmId -> onDeleteAlarm(alarmId) },
                    onSaveAlarm = { alarm ->
                        onSaveAlarm(alarm)
                    },
                    isPermissionFlowRunning = isPermissionFlowRunning
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!launchFlowDone) {
            // First launch: walk the user through the permission wizard.
            launchFlowDone = true
            isPermissionFlowRunning.value = true
            continuePermissionFlow()
        } else if (awaitingSettingsReturn) {
            awaitingSettingsReturn = false
            isPermissionFlowRunning.value = true
            continuePermissionFlow()
        } else if (permissions.allRequiredPermissionsGranted()) {
            // App resumed with permissions already granted - ensure all enabled alarms are scheduled
            scheduleAllEnabledAlarms()
        }
    }

    private fun continuePermissionFlow() {
        // SCHEDULE_EXACT_ALARM is always required
        if (!permissions.canScheduleExactAlarms()) {
            launchSettings(permissions.exactAlarmSettingsIntent())
            return
        }

        // Check notification path: POST_NOTIFICATIONS + channel + fullScreenIntent
        val hasNotificationPermission = permissions.hasPostNotificationsPermission()
        val channelEnabled = permissions.isAlarmChannelEnabled()
        val hasFullScreenIntent = permissions.canUseFullScreenIntent()
        val notificationPathWorks = hasNotificationPermission && channelEnabled && hasFullScreenIntent

        // If notification path works, skip overlay permission
        if (notificationPathWorks) {
            continueCameraPermissionFlow()
            return
        }

        // Notification path is broken - need overlay permission as fallback
        if (!hasNotificationPermission) {
            postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!channelEnabled) {
            launchSettings(permissions.alarmChannelSettingsIntent())
            return
        }
        if (!hasFullScreenIntent) {
            launchSettings(permissions.fullScreenIntentSettingsIntent())
            return
        }

        // Fallback to overlay permission
        if (!permissions.canDrawOverlays()) {
            launchSettings(permissions.drawOverlaysSettingsIntent())
            return
        }

        continueCameraPermissionFlow()
    }

    private fun continueCameraPermissionFlow() {
        // Best-effort camera
        if (!permissions.hasCameraPermission() && !cameraPermissionRequested) {
            cameraPermissionRequested = true
            cameraLauncher.launch(Manifest.permission.CAMERA)
            return
        }

        // All set - schedule alarm
        schedulePendingAlarm()
        scheduleAllEnabledAlarms()
    }

    /**
     * Schedules all enabled alarms from the store.
     * Used to re-arm alarms after process death or when permissions become granted.
     */
    private fun scheduleAllEnabledAlarms() {
        val alarms = alarmStore.loadAll().filter { it.enabled }
        for (alarm in alarms) {
            tryScheduleAlarm(alarm)
        }
    }

    private fun launchSettings(intent: Intent) {
        val action = intent.action ?: ""
        if (autoLaunchedSettings.contains(action)) {
            // We already opened this exact screen once and it's still missing;
            // stop instead of ping-ponging back to Settings.
            finishFlowIncomplete(getString(R.string.permission_still_needed))
            return
        }
        try {
            autoLaunchedSettings.add(action)
            awaitingSettingsReturn = true
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // OEM skin without this settings screen: skip this step.
            autoLaunchedSettings.remove(action)
            awaitingSettingsReturn = false
            continuePermissionFlow()
        }
    }

    private fun finishFlowIncomplete(message: String) {
        autoLaunchedSettings.clear()
        clearPendingAlarm()
        // If we were trying to enable an alarm, revert it to disabled
        pendingAlarmToEnable?.let { alarm ->
            alarmStore.save(alarm.copy(enabled = false))
        }
        pendingAlarmToEnable = null
        lifecycleScope.launch {
            isPermissionFlowRunning.value = false
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    /**
     * Schedules the alarm in [pendingAlarmToEnable] via [AlarmScheduler] and persists
     * the result so it survives reboots and process death.
     * On failure, reverts the alarm to disabled state.
     */
    private fun schedulePendingAlarm() {
        try {
            val alarm = pendingAlarmToEnable ?: return
            pendingAlarmToEnable = null

            val success = tryScheduleAlarm(alarm)
            if (success) {
                alarmStore.save(alarm)
            } else {
                // Revert to disabled state
                alarmStore.save(alarm.copy(enabled = false))
                Toast.makeText(
                    this,
                    getString(R.string.toast_failed_to_set_alarm),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } finally {
            isPermissionFlowRunning.value = false
        }
    }

    private fun clearPendingAlarm() {
        pendingAlarmToEnable = null
    }

    /**
     * Attempts to schedule an alarm.
     * Returns true if successful.
     */
    private fun tryScheduleAlarm(alarm: StoredAlarm): Boolean =
        AlarmScheduler(this).schedule(alarm)

    /**
     * Unified method to update alarm state (enabled, hour, minute, snooze, repeatDays) by ID.
     * Handles permission flow when enabling, cancels when disabling.
     */
    private fun onAlarmUpdate(
        alarmId: String,
        newEnabled: Boolean? = null,
        newHour: Int? = null,
        newMinute: Int? = null,
        newSnoozeEnabled: Boolean? = null,
        newSnoozeDurationMinutes: Int? = null,
        newRepeatDays: Set<Int>? = null
    ) {
        if (isPermissionFlowRunning.value) { return }

        val existingAlarm = alarmStore.getAlarmById(alarmId)
            ?: return // Alarm not found, nothing to update

        val updatedAlarm = existingAlarm.copy(
            enabled = if (newEnabled != null) newEnabled else existingAlarm.enabled,
            hour = if (newHour != null) Hour.require(newHour) else existingAlarm.hour,
            minute = if (newMinute != null) Minute.require(newMinute) else existingAlarm.minute,
            snoozeEnabled = if (newSnoozeEnabled != null) newSnoozeEnabled else existingAlarm.snoozeEnabled,
            snoozeDurationMinutes = if (newSnoozeDurationMinutes != null) newSnoozeDurationMinutes else existingAlarm.snoozeDurationMinutes,
            repeatDays = if (newRepeatDays != null) newRepeatDays else existingAlarm.repeatDays
        )
        alarmStore.save(updatedAlarm)

        // If alarm was enabled before, cancel old schedule
        if (existingAlarm.enabled) {
            AlarmScheduler(this).cancel(existingAlarm)
        }

        // If now enabled, run permission flow to schedule
        if (updatedAlarm.enabled) {
            pendingAlarmToEnable = updatedAlarm
            autoLaunchedSettings.clear()
            cameraPermissionRequested = false
            isPermissionFlowRunning.value = true
            lifecycleScope.launch { continuePermissionFlow() }
        } else {
            // Just disabled - no permissions needed
            pendingAlarmToEnable = null
            isPermissionFlowRunning.value = false
        }
    }

    private fun onToggleAlarm(alarmId: String, enabled: Boolean) {
        onAlarmUpdate(alarmId, newEnabled = enabled)
    }

    /**
     * Saves an alarm (creates new or updates existing) and runs permission flow if enabling.
     * alarmId is null for new alarms.
     */
    private fun onSaveAlarm(alarm: StoredAlarm) {
        if (isPermissionFlowRunning.value) { return }

        val updatedAlarm = if (alarm.id == "__new__") {
            // New alarm
            alarmStore.create(alarm.hour.value, alarm.minute.value).copy(
                id = alarm.id,
                snoozeEnabled = alarm.snoozeEnabled,
                snoozeDurationMinutes = alarm.snoozeDurationMinutes,
                repeatDays = alarm.repeatDays,
                gradualIncreaseEnabled = alarm.gradualIncreaseEnabled,
                gradualIncreaseDurationSeconds = alarm.gradualIncreaseDurationSeconds,
                brightColor = alarm.brightColor,
                dimColor = alarm.dimColor
            )
        } else {
            // Existing alarm - update fields
            alarmStore.getAlarmById(alarm.id)?.copy(
                hour = alarm.hour,
                minute = alarm.minute,
                snoozeEnabled = alarm.snoozeEnabled,
                snoozeDurationMinutes = alarm.snoozeDurationMinutes,
                repeatDays = alarm.repeatDays,
                gradualIncreaseEnabled = alarm.gradualIncreaseEnabled,
                gradualIncreaseDurationSeconds = alarm.gradualIncreaseDurationSeconds,
                brightColor = alarm.brightColor,
                dimColor = alarm.dimColor
            ) ?: alarm
        }

        alarmStore.save(updatedAlarm)

        // If old alarm was enabled before, cancel old schedule
        alarmStore.getAlarmById(updatedAlarm.id)?.let { existingAlarm ->
            if (existingAlarm.enabled) {
                AlarmScheduler(this).cancel(existingAlarm)
            }
        }

        // If now enabled, run permission flow to schedule
        if (updatedAlarm.enabled) {
            pendingAlarmToEnable = updatedAlarm
            autoLaunchedSettings.clear()
            cameraPermissionRequested = false
            isPermissionFlowRunning.value = true
            lifecycleScope.launch { continuePermissionFlow() }
        } else {
            // Just disabled - no permissions needed
            pendingAlarmToEnable = null
            isPermissionFlowRunning.value = false
        }
    }

    /**
     * Cancels the system alarm (if scheduled) and removes it from the store.
     */
    private fun onDeleteAlarm(alarmId: String) {
        if (isPermissionFlowRunning.value) { return }

        val alarm = alarmStore.getAlarmById(alarmId) ?: return

        // If this alarm is waiting on the permission flow, abandon it.
        if (pendingAlarmToEnable?.id == alarmId) {
            pendingAlarmToEnable = null
            isPermissionFlowRunning.value = false
        }

        if (alarm.enabled) {
            AlarmScheduler(this).cancel(alarm)
        }
        alarmStore.delete(alarmId)
    }

}
