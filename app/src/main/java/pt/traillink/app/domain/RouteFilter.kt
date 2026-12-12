package pt.traillink.app.domain

import pt.traillink.app.domain.model.Waypoint

/**
 * Rules that keep a GPS recording clean (see RELATORIO.md, 5.2). They are shared by
 * the screen and by the background recording service:
 *
 * - fixes less precise than 120 m are discarded (coarse network fixes, stale positions);
 * - a jump bigger than what a person can travel since the last point is a provider
 *   glitch: more than 1 km, or more than [MAX_SPEED_KMH] over the elapsed time;
 * - points closer than 12 m to the previous one are noise and only move the marker.
 *
 * A glitch is a single outlier. When [REANCHOR_AFTER] fixes in a row are all
 * "too far", the person really is somewhere else (after a tunnel, a long signal loss,
 * or when the first points were drawn by hand elsewhere): the next fix is accepted
 * and the recording continues from there instead of being stuck forever.
 */
object RouteFilter {
    const val MAX_ACCURACY_M = 120f
    const val MAX_JUMP_KM = 1.0
    const val MIN_STEP_KM = 0.012
    const val MAX_SPEED_KMH = 80.0
    const val REANCHOR_AFTER = 3

    enum class Decision {
        /** Becomes a new route point. */
        ADD,

        /** Valid position, too close to the last point: update the marker only. */
        MOVE_ONLY,

        /** Glitch: ignore completely. */
        REJECT,
    }

    fun isAccurate(accuracyM: Float): Boolean = accuracyM <= MAX_ACCURACY_M

    /**
     * @param elapsedMs time since the last route point was recorded, or null when it
     *   is unknown (the last point was tapped on the map).
     * @param rejectedInARow how many fixes in a row were rejected as jumps just before.
     */
    fun decide(
        last: Waypoint?,
        lat: Double,
        lng: Double,
        elapsedMs: Long? = null,
        rejectedInARow: Int = 0,
    ): Decision {
        if (last == null) return Decision.ADD
        val jumpKm = GeoUtils.haversineKm(last.lat, last.lng, lat, lng)
        val reachableKm = if (elapsedMs != null && elapsedMs > 0) {
            maxOf(MAX_JUMP_KM, MAX_SPEED_KMH * elapsedMs / 3_600_000.0)
        } else {
            MAX_JUMP_KM
        }
        return when {
            jumpKm > reachableKm && rejectedInARow < REANCHOR_AFTER -> Decision.REJECT
            jumpKm >= MIN_STEP_KM -> Decision.ADD
            else -> Decision.MOVE_ONLY
        }
    }
}
