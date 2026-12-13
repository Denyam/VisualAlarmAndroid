package co.denis.VisualAlarm.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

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
