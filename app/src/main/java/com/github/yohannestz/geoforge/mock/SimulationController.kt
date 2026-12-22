package com.github.yohannestz.geoforge.mock

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.github.yohannestz.geoforge.core.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface SimulationPlan {
    data class Point(val position: LatLng, val label: String?) : SimulationPlan
    data class Route(
        val points: List<LatLng>,
        val speedKmh: Float,
        val loopMode: LoopMode,
        /** Distance between fixes while moving; null sends one per update interval. */
        val spacingMeters: Double? = null,
    ) : SimulationPlan
}

/** What happens at the end of a route. */
enum class LoopMode(val label: String) {
    /** Stay at the destination. */
    STOP("Stop"),

    /** Turn around and drive back, forever (ping-pong). */
    REVERSE("Reverse"),

    /** Jump back to the start and drive it again. */
    RESTART("Restart"),
}

enum class SimStatus { IDLE, STARTING, RUNNING, PAUSED, ARRIVED }

data class SimulationState(
    val status: SimStatus = SimStatus.IDLE,
    val plan: SimulationPlan? = null,
    val position: LatLng? = null,
    val bearing: Float = 0f,
    val traveledMeters: Double = 0.0,
    val totalMeters: Double = 0.0,
    val speedKmh: Float = 0f,
    val laps: Int = 0,
    /** True on a [LoopMode.REVERSE] leg heading back to the start; [traveledMeters] then shrinks. */
    val reversing: Boolean = false,
) {
    val isActive: Boolean get() = status != SimStatus.IDLE

    /** Distance covered on the current leg. */
    private val legMeters: Double get() = if (reversing) totalMeters - traveledMeters else traveledMeters
    val progress: Float get() = if (totalMeters <= 0.0) 0f else (legMeters / totalMeters).toFloat().coerceIn(0f, 1f)
    val remainingMeters: Double get() = (totalMeters - legMeters).coerceAtLeast(0.0)
}

/**
 * Process-wide bridge between the UI and [MockLocationService]. The service publishes
 * [state]; the UI sends commands. Pause and speed changes are read live by the service loop.
 */
object SimulationController {

    private val _state = MutableStateFlow(SimulationState())
    val state: StateFlow<SimulationState> = _state.asStateFlow()

    private val _errors = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _errors.asStateFlow()

    @Volatile internal var pendingPlan: SimulationPlan? = null
    @Volatile internal var paused: Boolean = false
    @Volatile internal var speedKmh: Float = 0f

    fun start(context: Context, plan: SimulationPlan) {
        pendingPlan = plan
        paused = false
        speedKmh = (plan as? SimulationPlan.Route)?.speedKmh ?: 0f
        _state.value = SimulationState(status = SimStatus.STARTING, plan = plan)
        ContextCompat.startForegroundService(
            context,
            Intent(context, MockLocationService::class.java).setAction(MockLocationService.ACTION_START),
        )
    }

    fun stop(context: Context) {
        if (!_state.value.isActive) return
        context.startService(
            Intent(context, MockLocationService::class.java).setAction(MockLocationService.ACTION_STOP),
        )
    }

    fun togglePause() {
        paused = !paused
    }

    fun setSpeed(kmh: Float) {
        speedKmh = kmh
        _state.update { it.copy(speedKmh = kmh) }
    }

    fun consumeError() {
        _errors.value = null
    }

    internal fun publish(state: SimulationState) {
        _state.value = state
    }

    internal fun reportError(message: String) {
        _errors.value = message
    }
}
