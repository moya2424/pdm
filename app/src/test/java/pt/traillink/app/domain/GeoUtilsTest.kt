package pt.traillink.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pt.traillink.app.domain.model.Waypoint

class GeoUtilsTest {

    @Test
    fun `haversine matches the known distance between Lisbon and Porto`() {
        val km = GeoUtils.haversineKm(
            lat1 = 38.7223,
            lng1 = -9.1393,
            lat2 = 41.1579,
            lng2 = -8.6291,
        )
        assertEquals(274.0, km, 3.0)
    }

    @Test
    fun `haversine is zero for the same point`() {
        assertEquals(0.0, GeoUtils.haversineKm(38.7, -9.2, 38.7, -9.2), 0.000_001)
    }

    @Test
    fun `path distance adds consecutive segments and rounds to one decimal`() {
        // 0.01 degrees of latitude is roughly 1.11 km, so two segments are ~2.22 km.
        val points = listOf(
            Waypoint(index = 0, lat = 38.7000, lng = -9.2000),
            Waypoint(index = 1, lat = 38.7100, lng = -9.2000),
            Waypoint(index = 2, lat = 38.7200, lng = -9.2000),
        )

        assertEquals(2.2, GeoUtils.pathDistanceKm(points), 0.05)
    }

    @Test
    fun `path distance is zero when there are fewer than two waypoints`() {
        assertEquals(0.0, GeoUtils.pathDistanceKm(emptyList()), 0.0)
        assertEquals(
            0.0,
            GeoUtils.pathDistanceKm(listOf(Waypoint(0, 38.7, -9.2))),
            0.0,
        )
    }

    @Test
    fun `distance from start uses the first waypoint`() {
        val points = listOf(
            Waypoint(index = 0, lat = 38.7000, lng = -9.2000),
            Waypoint(index = 1, lat = 38.8000, lng = -9.2000),
        )

        val km = GeoUtils.trailDistanceFromStartKm(38.7100, -9.2000, points)

        assertEquals(1.1, km ?: -1.0, 0.05)
    }

    @Test
    fun `distance from start is null without waypoints`() {
        assertNull(GeoUtils.trailDistanceFromStartKm(38.7, -9.2, emptyList()))
    }
}
