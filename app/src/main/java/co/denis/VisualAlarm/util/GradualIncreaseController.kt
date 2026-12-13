package co.denis.VisualAlarm.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Drives a linear 10%→100% ramp over a configured duration with fixed 5s step intervals.
 * Caller provides the [onProgress] callback (0.1f to 1.0f) and optional [onComplete] callback.
 */
class GradualIncreaseController(private val durationSeconds: Int) {

    companion object {
        private const val STEP_INTERVAL_MS = 5000L
        private const val START_VALUE = 0.1f
        private const val END_VALUE = 1.0f
    }

    private val durationMs = durationSeconds * 1000L
    private val steps = max(1, (durationMs / STEP_INTERVAL_MS).toInt())
    private val actualStepDelayMs = durationMs / steps
    private var job: Job? = null

    /** Starts the ramp. [onProgress] called with values from 0.1f to 1.0f every ~5s. */
    fun start(onProgress: (Float) -> Unit, onComplete: () -> Unit = {}) {
        cancel()
        // Immediate initial value
        onProgress(START_VALUE)

        job = CoroutineScope(Dispatchers.IO).launch {
            for (i in 1..steps) {
                val progress = i / steps.toFloat()
                val value = START_VALUE + (END_VALUE - START_VALUE) * progress
                onProgress(value)
                delay(actualStepDelayMs)
            }
            onProgress(END_VALUE)
            onComplete()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
