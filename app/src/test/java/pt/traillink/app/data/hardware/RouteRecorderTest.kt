package pt.traillink.app.data.hardware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `keeps the points already on the map and ignores fixes after stop`() {
        val recorder = RouteRecorder()
        recorder.begin(listOf(pt.traillink.app.domain.model.Waypoint(0, 38.7875, -9.3905)))
        recorder.stop()
        assertFalse(recorder.onSample(LocationSample(38.7880, -9.3905, 5f)))
        assertEquals(1, recorder.state.value.points.size)
        assertFalse(recorder.state.value.active)
    }
}
