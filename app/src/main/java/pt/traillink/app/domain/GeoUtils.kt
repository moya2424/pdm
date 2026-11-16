package pt.traillink.app.domain

import pt.traillink.app.domain.model.Waypoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return EARTH_RADIUS_KM * 2 * asin(min(1.0, sqrt(a)))
    }

    fun pathDistanceKm(waypoints: List<Waypoint>): Double {
        if (waypoints.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until waypoints.size) {
            val a = waypoints[i - 1]
            val b = waypoints[i]
            total += haversineKm(a.lat, a.lng, b.lat, b.lng)
        }
        return kotlin.math.round(total * 10) / 10.0
    }

    fun trailDistanceFromStartKm(
        lat: Double,
        lng: Double,
        waypoints: List<Waypoint>,
    ): Double? {
        val first = waypoints.firstOrNull() ?: return null
        return haversineKm(lat, lng, first.lat, first.lng)
    }
}
