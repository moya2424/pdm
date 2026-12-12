package pt.traillink.app.data.hardware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.traillink.app.domain.RouteFilter

class RouteRecorderTest {

    @Test
    fun `filters a noisy track like the one seen on the emulator`() {
        val recorder = RouteRecorder()
        recorder.begin(emptyList())

        assertTrue(recorder.onSample(LocationSample(38.7875, -9.3905, 8f)))
        assertFalse(recorder.onSample(LocationSample(37.422, -122.084, 10f))) // stale far fix
        assertFalse(recorder.onSample(LocationSample(38.7876, -9.3905, 600f))) // coarse network fix
        assertFalse(recorder.onSample(LocationSample(38.78755, -9.3905, 6f))) // 5 m: marker only
        assertTrue(recorder.onSample(LocationSample(38.7878, -9.3905, 6f)))

        val state = recorder.state.value
        assertEquals(2, state.points.size)
        assertEquals(38.7878 to -9.3905, state.currentLocation)
        assertTrue(state.distanceKm < 0.1)
    }

    @Test
    fun `recording does not get stuck after a long signal loss`() {
        val recorder = RouteRecorder()
        recorder.begin(emptyList())
        val start = 1_000_000L
        assertTrue(recorder.onSample(LocationSample(38.7875, -9.3905, 8f, start)))
        // Tunnel: the next fixes arrive ~1.1 km away a few seconds apart.
        assertFalse(recorder.onSample(LocationSample(38.7975, -9.3905, 8f, start + 1_000)))
        assertFalse(recorder.onSample(LocationSample(38.7976, -9.3905, 8f, start + 2_000)))
        assertFalse(recorder.onSample(LocationSample(38.7977, -9.3905, 8f, start + 3_000)))
        assertTrue(recorder.onSample(LocationSample(38.7978, -9.3905, 8f, start + 4_000)))
        assertTrue(recorder.onSample(LocationSample(38.7981, -9.3905, 8f, start + 10_000)))
        assertEquals(3, recorder.state.value.points.size)
    }

    @Test
    fun `points drawn far away by hand do not block the GPS`() {
        val recorder = RouteRecorder()
        recorder.begin(listOf(pt.traillink.app.domain.model.Waypoint(0, 41.15, -8.61))) // Porto
        repeat(RouteFilter.REANCHOR_AFTER) {
            assertFalse(recorder.onSample(LocationSample(38.7875 + it * 0.0001, -9.3905, 8f)))
        }
        assertTrue(recorder.onSample(LocationSample(38.7880, -9.3905, 8f)))
    }

    @Test
    fun `keeps the points already on the map and ignores fixes after stop`() {
        val recorder = RouteRecorder()
        recorder.begin(listOf(pt.traillink.app.domain.model.Waypoint(0, 38.7875, -9.3905)))
        recorder.stop()
        assertFalse(recorder.onSample(LocationSample(38.7880, -9.3905, 5f)))
        assertEquals(1, recorder.state.value.points.size)
        assertFalse(recorder.state.value.active)
    }
}
