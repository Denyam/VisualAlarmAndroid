package co.denis.VisualAlarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import co.denis.VisualAlarm.ui.theme.VisualAlarmTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import co.denis.VisualAlarm.util.GradualIncreaseController
import co.denis.VisualAlarm.util.colorFromHex

class AlarmActivity : ComponentActivity() {

    // Fired when the ringing service fully stops (STOP tap, safety timeout, ...):
    // finish so the screen can't keep strobing after the alarm is over.
    private val alarmStoppedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AlarmRingingService.ACTION_ALARM_STOPPED) {
                finish()
            }
        }
    }

    // Controls gradual brightness increase for bright frames
    private var gradualIncreaseController: GradualIncreaseController? = null
    private var brightFrameBrightness = 1f
    private var dimFrameBrightness = DIM_SCREEN_BRIGHTNESS

    private var alarm: StoredAlarm? = null

    private val brightnessGrowSequence = arrayOf(
        0.1f, 0.2f, 0.4f, 0.6f, 0.8f, 1f
    )

    private var currentGrowStep = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ContextCompat.registerReceiver(
            this,
            alarmStoppedReceiver,
            IntentFilter(AlarmRingingService.ACTION_ALARM_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Get alarm ID from intent
        val alarmId = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_ID) ?: ""

        // Load alarm to check gradual increase settings
        val alarmStore = (applicationContext as AlarmApplication).alarmStore
        alarm = alarmStore.getAlarmById(alarmId)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }

        // Keep the screen on for the whole alarm so the strobe never times out.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val initialBrightness = if (alarm?.gradualIncreaseEnabled == true) 0.1f else 1f
        brightFrameBrightness = initialBrightness
        setScreenBrightness(initialBrightness)

        alarm?.let {
            if (it.gradualIncreaseEnabled) {
                gradualIncreaseController =
                    GradualIncreaseController(it.gradualIncreaseDurationSeconds)
                gradualIncreaseController?.start(
                    onProgress = ::gradualIncreaseIteration,
                    onComplete = {
                        brightFrameBrightness = brightnessGrowSequence.last()
                        dimFrameBrightness = DIM_SCREEN_FINAL_BRIGHTNESS
                    }
                )
            }
        }

        val brightColor = colorFromHex(alarm?.brightColor ?: "#FFFFFF")
        val dimColor = colorFromHex(alarm?.dimColor ?: "#000000")

        setContent {
            VisualAlarmTheme {
                RingingScreen(
                    alarmId = alarmId,
                    brightColor = brightColor,
                    dimColor = dimColor,
                    onBrightFrame = { bright ->
                        setScreenBrightness(if (bright) brightFrameBrightness else dimFrameBrightness)
                    },
                    onStop = {
                        stopAlarmService()
                        finish()
                    },
                    onSnooze = {
                        val intent = AlarmRingingService.createSnoozeIntent(this@AlarmActivity, alarmId)
                        startService(intent)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Keep the active Intent reference current.
        setIntent(intent)
        // The system may reuse an existing instance instead of creating a new one,
        // so re-arm the ringtone to make sure the alarm is still audible.
        // The service handles the ringtone now, so no need to restart it here.
    }

    override fun onDestroy() {
        // Cancel gradual increase controller
        gradualIncreaseController?.cancel()
        gradualIncreaseController = null
        // Hand brightness control back to the system setting.
        setScreenBrightness(DEFAULT_SCREEN_BRIGHTNESS)
        try {
            unregisterReceiver(alarmStoppedReceiver)
        } catch (e: IllegalArgumentException) {
            // Never registered (activity finished very early) — nothing to do.
        }
        super.onDestroy()
    }

    private fun setScreenBrightness(value: Float) {
        window.attributes = window.attributes.apply { screenBrightness = value }
    }

    private fun stopAlarmService() {
        stopService(Intent(this, AlarmRingingService::class.java))
    }

    private fun gradualIncreaseIteration(value: Float) {
        val sequenceLength = brightnessGrowSequence.size
        currentGrowStep = (sequenceLength * value).toInt()

        brightFrameBrightness = if (currentGrowStep < sequenceLength)
            brightnessGrowSequence[currentGrowStep]
        else
            brightnessGrowSequence.last()

        dimFrameBrightness = if (currentGrowStep > 0)
            brightnessGrowSequence[currentGrowStep - 1]
        else
            DIM_SCREEN_BRIGHTNESS
    }

    companion object {
        /** Follows the system brightness slider instead of a fixed value. */
        private const val DEFAULT_SCREEN_BRIGHTNESS = -1f

        /**
         * Near-off on the "black" strobe frames. Not quite 0 so the display
         * stays technically on (0 can be treated as "don't change" or trigger
         * adaptive-brightness quirks on some devices).
         */
        private const val DIM_SCREEN_BRIGHTNESS = 0.02f
        private const val DIM_SCREEN_FINAL_BRIGHTNESS = 0.6f
    }
}

/**
 * Full-screen alarm UI that strobes between white and black while the alarm
 * rings: every [STROBE_HALF_PERIOD_MS] the background hard-cuts to the opposite
 * color and [onBrightFrame] is invoked so the activity can pump the window
 * brightness in sync (max on white frames, near-off on black frames) for a
 * stronger strobe effect.
 *
 * @param alarmId ID of the alarm that is ringing
 * @param onBrightFrame true on the white/full-brightness frame, false on the
 * black/dim frame.
 * @param onStop invoked when the user taps STOP.
 * @param onSnooze invoked when the user taps SNOOZE.
 */
@Composable
fun RingingScreen(
    alarmId: String,
    brightColor: Color = Color.White,
    dimColor: Color = Color.Black,
    onBrightFrame: (Boolean) -> Unit,
    onStop: () -> Unit,
    onSnooze: () -> Unit
) {
    // Hard cut, no crossfade: a strobe must flip instantly between frames.
    var brightFrame by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        while (true) {
            onBrightFrame(brightFrame)
            delay(STROBE_HALF_PERIOD_MS)
            brightFrame = !brightFrame
        }
    }

    val background = if (brightFrame) brightColor else dimColor
    val contentColor = if (brightFrame) dimColor else brightColor

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.alarm_ringing_title),
            style = MaterialTheme.typography.headlineLarge,
            color = contentColor
        )
        Column(
            modifier = Modifier.padding(top = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(
                    containerColor = contentColor,
                    contentColor = background
                )
            ) {
                Text(text = stringResource(R.string.alarm_stop_button), fontSize = 24.sp)
            }
            Button(
                onClick = onSnooze,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (background == Color.White)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (background == Color.White)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text(text = stringResource(R.string.alarm_snooze_button), fontSize = 24.sp)
            }
        }
    }
}

/**
 * Half-period of both strobes, shared by the screen and the torch:
 * the screen shows white for 2000 ms, black for 2000 ms, and
 * the torch fires at the same cadence (used by [TorchFlasher]).
 */
const val STROBE_HALF_PERIOD_MS = 2000L
