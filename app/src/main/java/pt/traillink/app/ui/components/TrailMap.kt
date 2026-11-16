package pt.traillink.app.ui.components

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import pt.traillink.app.domain.model.Waypoint

/**
 * Small Compose wrapper around OSMDroid. OSMDroid is used instead of Google Maps
 * so the assignment can be run without API keys and still show a real map with
 * the recorded route, markers and tap-to-add-waypoints.
 */
@Composable
fun TrailMap(
    waypoints: List<Waypoint>,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onMapTap: ((Double, Double) -> Unit)? = null,
    highlightedPoint: Pair<Double, Double>? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = LocalDensity.current
    val tapHandler by rememberUpdatedState(onMapTap)
    val mapView = remember(context) {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(interactive)
            setBuiltInZoomControls(false)
            setTilesScaledToDpi(true)
            controller.setZoom(13.0)
            controller.setCenter(GeoPoint(39.6945, -8.1262))
        }
    }

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    val borderPadding = with(density) { 54.dp.toPx().toInt() }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { map ->
                map.setMultiTouchControls(interactive)
                val signature = buildString {
                    append(interactive)
                    waypoints.forEach { append("|${it.index}:${it.lat}:${it.lng}:${it.label}") }
                    append("|h=$highlightedPoint|tap=${onMapTap != null}")
                }
                if (map.tag == signature) return@AndroidView
                map.tag = signature
                map.overlays.clear()

                val points = waypoints
                    .filter { it.lat != 0.0 || it.lng != 0.0 }
                    .sortedBy { it.index }
                    .map { GeoPoint(it.lat, it.lng) }

                if (points.isNotEmpty()) {
                    if (points.size > 1) {
                        val line = Polyline().apply {
                            setPoints(points)
                            outlinePaint.color = Color.rgb(42, 96, 66)
                            outlinePaint.strokeWidth = 8f
                            outlinePaint.isAntiAlias = true
                        }
                        map.overlays.add(line)
                    }
                    points.forEachIndexed { index, point ->
                        val waypoint = waypoints.sortedBy { it.index }.getOrNull(index)
                        val marker = Marker(map).apply {
                            position = point
                            title = waypoint?.label?.takeIf { it.isNotBlank() }
                                ?: if (index == 0) "Início" else if (index == points.lastIndex) "Fim" else "Ponto ${index + 1}"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        map.overlays.add(marker)
                    }
                    val all = points.toMutableList()
                    highlightedPoint?.let { (lat, lng) ->
                        val here = GeoPoint(lat, lng)
                        all.add(here)
                        val marker = Marker(map).apply {
                            position = here
                            title = "A tua localização"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        map.overlays.add(marker)
                    }
                    runCatching {
                        if (all.size == 1) {
                            map.controller.setZoom(15.0)
                            map.controller.setCenter(all.first())
                        } else {
                            val box = BoundingBox.fromGeoPoints(all)
                            map.fitBoundingBoxSafely(box, borderPadding, signature)
                        }
                    }
                } else {
                    highlightedPoint?.let { (lat, lng) ->
                        val here = GeoPoint(lat, lng)
                        val marker = Marker(map).apply {
                            position = here
                            title = "A tua localização"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        map.overlays.add(marker)
                        map.controller.setZoom(15.0)
                        map.controller.setCenter(here)
                    }
                }

                if (onMapTap != null) {
                    map.overlays.add(
                        MapEventsOverlay(object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                p?.let { tapHandler?.invoke(it.latitude, it.longitude) }
                                return true
                            }

                            override fun longPressHelper(p: GeoPoint?): Boolean = false
                        }),
                    )
                }
                map.invalidate()
            },
        )
    }
}

/**
 * OSMDroid's zoomToBoundingBox loops forever when the view has not been laid out
 * yet: Projection.getCloserPixel uses the map size as the step of its loop and a
 * freshly attached AndroidView still has width/height 0. Wait for the first
 * layout instead, keeping a reasonable centre/zoom in the meantime.
 */
private fun MapView.fitBoundingBoxSafely(
    box: BoundingBox,
    paddingPx: Int,
    expectedTag: Any?,
) {
    if (width > 0 && height > 0) {
        runCatching { zoomToBoundingBox(box, false, paddingPx) }
        return
    }
    controller.setCenter(box.center)
    controller.setZoom(13.0)
    doOnLayout {
        if (tag == expectedTag && width > 0 && height > 0) {
            runCatching { zoomToBoundingBox(box, false, paddingPx) }
        }
    }
}
