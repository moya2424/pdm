package pt.traillink.app.domain

import pt.traillink.app.domain.model.Waypoint

/**
 * Rules that keep a GPS recording clean (see RELATORIO.md, 5.2). They used to live
 * inline in LocationTracker and CreateTrailViewModel; they are shared now by the
 * screen and by the background recording service, with the same thresholds:
 *
 * - fixes less precise than 120 m are discarded (coarse network fixes, stale positions);
 * - a jump of more than 1 km between consecutive fixes is a provider glitch, not a walk;
 * - points closer than 12 m to the previous one are noise and only move the marker.
 */
object RouteFilter {
    const val MAX_ACCURACY_M = 120f
    const val MAX_JUMP_KM = 1.0
    const val MIN_STEP_KM = 0.012

    enum class Decision {
        /** Becomes a new route point. */
        ADD,

        /** Valid position, too close to the last point: update the marker only. */
        MOVE_ONLY,

        /** Glitch: ignore completely. */
        REJECT,
    }

    fun isAccurate(accuracyM: Float): Boolean = accuracyM <= MAX_ACCURACY_M

    fun decide(last: Waypoint?, lat: Double, lng: Double): Decision {
        if (last == null) return Decision.ADD
        val jumpKm = GeoUtils.haversineKm(last.lat, last.lng, lat, lng)
        return when {
            jumpKm > MAX_JUMP_KM -> Decision.REJECT
            jumpKm >= MIN_STEP_KM -> Decision.ADD
            else -> Decision.MOVE_ONLY
        }
    }
}
