package pt.traillink.app.data.hardware

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pt.traillink.app.domain.GeoUtils
import pt.traillink.app.domain.RouteFilter
import pt.traillink.app.domain.model.Waypoint

data class RouteRecordingState(
    val active: Boolean = false,
    val points: List<Waypoint> = emptyList(),
    val currentLocation: Pair<Double, Double>? = null,
    val error: String? = null,
    val startedAt: Long = 0L,
    /** Time of the last GPS point added (null while the last point was drawn by hand). */
    val lastPointAt: Long? = null,
    /** Fixes rejected as jumps since the last accepted one (see [RouteFilter.REANCHOR_AFTER]). */
    val rejectedInARow: Int = 0,
) {
    val distanceKm: Double get() = GeoUtils.pathDistanceKm(points)
}

/**
 * Process-wide state of the GPS recording. The foreground service writes to it and
 * the create-trail screen observes it, so the route survives the screen being turned
 * off, the app going to the background or the screen being recreated.
 */
class RouteRecorder {
    private val _state = MutableStateFlow(RouteRecordingState())
    val state: StateFlow<RouteRecordingState> = _state.asStateFlow()

    fun begin(initialPoints: List<Waypoint>, now: Long = System.currentTimeMillis()) {
        _state.value = RouteRecordingState(active = true, points = initialPoints, startedAt = now)
    }

    /** Applies the RouteFilter rules to a new GPS fix. Returns true when a point was added. */
    fun onSample(sample: LocationSample): Boolean {
        if (!RouteFilter.isAccurate(sample.accuracy)) return false
        var added = false
        _state.update { current ->
            if (!current.active) return@update current
            val decision = RouteFilter.decide(
                last = current.points.lastOrNull(),
                lat = sample.lat,
                lng = sample.lng,
                elapsedMs = current.lastPointAt?.let { sample.timeMillis - it },
                rejectedInARow = current.rejectedInARow,
            )
            when (decision) {
                RouteFilter.Decision.REJECT -> current.copy(rejectedInARow = current.rejectedInARow + 1)
                RouteFilter.Decision.MOVE_ONLY -> current.copy(
                    currentLocation = sample.lat to sample.lng,
                    rejectedInARow = 0,
                )
                RouteFilter.Decision.ADD -> {
                    added = true
                    current.copy(
                        currentLocation = sample.lat to sample.lng,
                        points = current.points + Waypoint(current.points.size, sample.lat, sample.lng),
                        lastPointAt = sample.timeMillis,
                        rejectedInARow = 0,
                    )
                }
            }
        }
        return added
    }

    /** Manual edits made on the map while recording (undo, extra tapped point). */
    fun replacePoints(points: List<Waypoint>) {
        // The last point may now be one drawn by hand, with no time of its own.
        _state.update { if (it.active) it.copy(points = points, lastPointAt = null, rejectedInARow = 0) else it }
    }

    fun stop() {
        _state.update { it.copy(active = false) }
    }

    fun fail(message: String) {
        _state.update { it.copy(active = false, error = message) }
    }

    fun consumeError() {
        _state.update { it.copy(error = null) }
    }

    companion object {
        val shared = RouteRecorder()
    }
}
