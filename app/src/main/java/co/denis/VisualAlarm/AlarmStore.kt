package co.denis.VisualAlarm

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.max

/**
 * Persisted alarm metadata stored on disk so alarms survive process death and
 * reboots. [alarms] exposes the current list as a StateFlow for reactive UI.
 */

@JvmInline
value class Hour private constructor(val value: Int) {
    companion object {
        fun create(hour: Int): Hour? = if (hour in 0..23) Hour(hour) else null
        fun require(hour: Int): Hour = create(hour) ?: throw IllegalArgumentException("Invalid hour: $hour")
    }
}

@JvmInline
value class Minute private constructor(val value: Int) {
    companion object {
        fun create(minute: Int): Minute? = if (minute in 0..59) Minute(minute) else null
        fun require(minute: Int): Minute = create(minute) ?: throw IllegalArgumentException("Invalid minute: $minute")
    }
}

data class StoredAlarm(
    val id: String,
    val requestCode: Int,
    val hour: Hour,
    val minute: Minute,
    val enabled: Boolean = true,
    val snoozeEnabled: Boolean = true,
    val snoozeDurationMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val repeatDays: Set<Int> = emptySet(),
    val gradualIncreaseEnabled: Boolean = true,
    val gradualIncreaseDurationSeconds: Int = DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS,
    val brightColor: String = "#FFFFFF",
    val dimColor: String = "#000000"
) {
    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 9
        const val DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS = 60
    }

    /**
     * Calculates the next trigger time for this alarm based on repeat days.
     * Returns the timestamp in milliseconds.
     */
    fun getNextTriggerTime(): Long {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.value)
            set(Calendar.MINUTE, minute.value)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val now = System.currentTimeMillis()
        
        // If no repeat days, this is a one-time alarm
        if (repeatDays.isEmpty()) {
            if (calendar.timeInMillis <= now) {
                calendar.add(Calendar.DAY_OF_MONTH, 1)
            }
            return calendar.timeInMillis
        }

        // For repeating alarms, find the next matching day
        val currentDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        
        // Check if today matches and time hasn't passed
        if (repeatDays.contains(currentDayOfWeek) && calendar.timeInMillis > now) {
            return calendar.timeInMillis
        }

        // Find the next matching day (1-7 days ahead)
        for (daysAhead in 1..7) {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
            val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            if (repeatDays.contains(dayOfWeek)) {
                return calendar.timeInMillis
            }
        }

        // Fallback (shouldn't happen if repeatDays is not empty)
        return calendar.timeInMillis
    }
}

sealed interface LoadAlarmsResult {
    data class Success(val alarms: List<StoredAlarm>) : LoadAlarmsResult
    data class Failure(val error: String, val cause: Exception?, val rawJson: String?) : LoadAlarmsResult
}

class AlarmStore(private val context: Context) {

    private val prefs =
        context.getSharedPreferences(PREFERENCES_FILE, Context.MODE_PRIVATE)

    private val _alarms = MutableStateFlow(emptyList<StoredAlarm>())
    val alarms: StateFlow<List<StoredAlarm>> = _alarms
    private val lock = ReentrantLock()

    private var nextRequestCode: Int = prefs.getInt(KEY_NEXT_REQUEST_CODE, 1)
        set(value) {
            field = value
            prefs.edit().putInt(KEY_NEXT_REQUEST_CODE, value).commit()
        }

    // Actor for serialized async persistence
    private val persistChannel = Channel<List<StoredAlarm>>(Channel.CONFLATED)
    private val persistJob = CoroutineScope(Dispatchers.IO).launch {
        for (alarms in persistChannel) {
            persistToDisk(alarms)
        }
    }

    init {
        _alarms.value = when (val result = loadAllSync()) {
            is LoadAlarmsResult.Success -> result.alarms
            is LoadAlarmsResult.Failure -> emptyList()
        }
    }

    /**
     * Creates and persists a new enabled alarm at the given time.
     * Assigns a unique id and lets [save] assign the requestCode, so the
     * returned instance is ready to be scheduled.
     */
    fun create(hour: Int, minute: Int): StoredAlarm = save(
        StoredAlarm(
            id = UUID.randomUUID().toString(),
            requestCode = 0, // Assigned by save()
            hour = Hour.require(hour),
            minute = Minute.require(minute),
            enabled = true,
            snoozeEnabled = true,
            repeatDays = emptySet(),
            gradualIncreaseEnabled = true,
            gradualIncreaseDurationSeconds = StoredAlarm.DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS,
            brightColor = "#FFFFFF",
            dimColor = "#000000"
        )
    )

    /**
     * Saves (inserts or updates) an alarm and returns the persisted instance.
     * New alarms without a requestCode get one assigned here, so callers that
     * need to schedule or cancel must use the returned value.
     */
    fun save(alarm: StoredAlarm): StoredAlarm {
        lock.lock()
        try {
            val all = _alarms.value.toMutableList()
            val alarmToSave = if (alarm.requestCode == 0) {
                // New alarm without requestCode - assign one
                alarm.copy(requestCode = nextRequestCode).also { nextRequestCode++ }
            } else {
                alarm
            }
            val index = all.indexOfFirst { it.id == alarmToSave.id }
            if (index >= 0) {
                all[index] = alarmToSave
            } else {
                all.add(alarmToSave)
            }
            _alarms.value = all
            persistChannel.trySend(all)
            return alarmToSave
        } finally {
            lock.unlock()
        }
    }

    fun delete(id: String) {
        lock.lock()
        try {
            val filtered = _alarms.value.filterNot { it.id == id }
            _alarms.value = filtered
            persistChannel.trySend(filtered)
        } finally {
            lock.unlock()
        }
    }

    fun clear() {
        lock.lock()
        try {
            _alarms.value = emptyList()
            persistChannel.trySend(emptyList())
        } finally {
            lock.unlock()
        }
    }

    /** Synchronous load for initialisation or non-reactive callers. */
    fun loadAll(): List<StoredAlarm> = _alarms.value

    /** Retrieve a single alarm by its ID. */
    fun getAlarmById(id: String): StoredAlarm? = _alarms.value.firstOrNull { it.id == id }

    /** Load alarms from disk, returning a Result to surface parse errors. */
    fun loadAllSync(): LoadAlarmsResult {
        val jsonString = prefs.getString(KEY_ALARMS_JSON, null) ?: return LoadAlarmsResult.Success(emptyList())
        return try {
            val array = JSONArray(jsonString)
            val alarms = mutableListOf<StoredAlarm>()
            var maxRequestCode = 0
            for (idx in 0 until array.length()) {
                val obj = array.getJSONObject(idx)
                // Safe extraction with validation - skip invalid entries
                val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val requestCode = obj.optInt("requestCode", 0)
                val hour = Hour.create(obj.optInt("hour", -1))
                val minute = Minute.create(obj.optInt("minute", -1))
                val enabled = obj.optBoolean("enabled", true)
                val snoozeEnabled = obj.optBoolean("snoozeEnabled", true)
                val snoozeDurationMinutes = obj.optInt(
                    "snoozeDurationMinutes", StoredAlarm.DEFAULT_SNOOZE_MINUTES
                )

                if (hour != null && minute != null) {
                    val repeatDaysJson = obj.optJSONArray("repeatDays")
                    val repeatDays = if (repeatDaysJson != null) {
                        val set = mutableSetOf<Int>()
                        for (i in 0 until repeatDaysJson.length()) {
                            set.add(repeatDaysJson.getInt(i))
                        }
                        set
                    } else {
                        emptySet<Int>()
                    }

                    // New fields with defaults for backward compatibility
                    val gradualIncreaseEnabled = obj.optBoolean("gradualIncreaseEnabled", false)
                    val gradualIncreaseDurationSeconds = obj.optInt(
                        "gradualIncreaseDurationSeconds",
                        StoredAlarm.DEFAULT_GRADUAL_INCREASE_DURATION_SECONDS
                    )
                    val brightColor = obj.optString("brightColor", "#FFFFFF")
                    val dimColor = obj.optString("dimColor", "#000000")

                    if (requestCode == 0) {
                        // Migration: old alarm without requestCode, assign new one
                        alarms.add(StoredAlarm(
                            id, nextRequestCode, hour, minute, enabled,
                            snoozeEnabled, snoozeDurationMinutes, repeatDays,
                            gradualIncreaseEnabled, gradualIncreaseDurationSeconds,
                            brightColor, dimColor
                        ))
                        nextRequestCode++
                    } else {
                        alarms.add(StoredAlarm(
                            id, requestCode, hour, minute, enabled,
                            snoozeEnabled, snoozeDurationMinutes, repeatDays,
                            gradualIncreaseEnabled, gradualIncreaseDurationSeconds,
                            brightColor, dimColor
                        ))
                        maxRequestCode = max(maxRequestCode, requestCode)
                    }
                } else {
                    Log.w("AlarmStore", "Skipping invalid alarm at index $idx: hour=${obj.optInt("hour", -1)}, minute=${obj.optInt("minute", -1)}")
                }
            }
            // Ensure nextRequestCode is greater than any existing
            nextRequestCode = max(nextRequestCode, maxRequestCode + 1)
            LoadAlarmsResult.Success(alarms)
        } catch (e: JSONException) {
            Log.e("AlarmStore", "Failed to parse alarms JSON: $jsonString", e)
            LoadAlarmsResult.Failure("JSON parse error", e, jsonString)
        }
    }

    // Runs on Dispatchers.IO, sequentially, in send order
    private suspend fun persistToDisk(alarms: List<StoredAlarm>) {
        val array = JSONArray()
        alarms.forEach { alarm ->
            val obj = JSONObject().apply {
                put("id", alarm.id)
                put("requestCode", alarm.requestCode)
                put("hour", alarm.hour.value)
                put("minute", alarm.minute.value)
                put("enabled", alarm.enabled)
                put("snoozeEnabled", alarm.snoozeEnabled)
                put("snoozeDurationMinutes", alarm.snoozeDurationMinutes)
                put("repeatDays", JSONArray(alarm.repeatDays.toList()))
                put("gradualIncreaseEnabled", alarm.gradualIncreaseEnabled)
                put("gradualIncreaseDurationSeconds", alarm.gradualIncreaseDurationSeconds)
                put("brightColor", alarm.brightColor)
                put("dimColor", alarm.dimColor)
            }
            array.put(obj)
        }
        val success = prefs.edit().putString(KEY_ALARMS_JSON, array.toString()).commit()
        if (!success) {
            Log.e("AlarmStore", "Failed to persist alarms")
        }
    }

    /** Call when the store is no longer needed to release resources. */
    fun shutdown() {
        persistJob.cancel()
        persistChannel.close()
    }
}

private const val PREFERENCES_FILE = "visual_alarm_store"
private const val KEY_ALARMS_JSON = "alarms_json"
private const val KEY_NEXT_REQUEST_CODE = "next_request_code"
