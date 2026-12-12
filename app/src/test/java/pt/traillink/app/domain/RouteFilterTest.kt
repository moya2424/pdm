package pt.traillink.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.model.Waypoint

class RouteFilterTest {
    private val sintra = Waypoint(0, 38.7875, -9.3905)

    @Test
    fun `first fix always starts the route`() {
        assertEquals(RouteFilter.Decision.ADD, RouteFilter.decide(null, 38.7875, -9.3905))
    }

    @Test
    fun `teleports over one kilometre are rejected`() {
        // Googleplex, the stale network position that produced the 9112 km route.
        assertEquals(RouteFilter.Decision.REJECT, RouteFilter.decide(sintra, 37.422, -122.084))
        // ~1.1 km north.
        assertEquals(RouteFilter.Decision.REJECT, RouteFilter.decide(sintra, 38.7975, -9.3905))
    }

    @Test
    fun `steps under 12 m only move the marker, longer steps add a point`() {
        // ~5.5 m and ~22 m north.
        assertEquals(RouteFilter.Decision.MOVE_ONLY, RouteFilter.decide(sintra, 38.78755, -9.3905))
        assertEquals(RouteFilter.Decision.ADD, RouteFilter.decide(sintra, 38.7877, -9.3905))
    }

    @Test
    fun `a long jump is accepted when there was time to walk or ride it`() {
        // ~1.1 km north: a glitch 5 s after the last point, plausible after 2 minutes.
        assertEquals(RouteFilter.Decision.REJECT, RouteFilter.decide(sintra, 38.7975, -9.3905, elapsedMs = 5_000))
        assertEquals(RouteFilter.Decision.ADD, RouteFilter.decide(sintra, 38.7975, -9.3905, elapsedMs = 120_000))
        // Still a glitch: 9000 km in an hour.
        assertEquals(RouteFilter.Decision.REJECT, RouteFilter.decide(sintra, 37.422, -122.084, elapsedMs = 3_600_000))
    }

    @Test
    fun `after several far fixes in a row the route continues from the new place`() {
        val far = 38.7975
        repeat(RouteFilter.REANCHOR_AFTER) { rejected ->
            assertEquals(RouteFilter.Decision.REJECT, RouteFilter.decide(sintra, far, -9.3905, rejectedInARow = rejected))
        }
        assertEquals(
            RouteFilter.Decision.ADD,
            RouteFilter.decide(sintra, far, -9.3905, rejectedInARow = RouteFilter.REANCHOR_AFTER),
        )
    }

    @Test
    fun `accuracy limit is 120 m`() {
        assertTrue(RouteFilter.isAccurate(15f))
        assertTrue(RouteFilter.isAccurate(120f))
        assertFalse(RouteFilter.isAccurate(500f))
    }
}
