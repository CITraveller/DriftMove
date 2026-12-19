package com.driftmove.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private val rasterStyle = """
{
  "version": 8,
  "sources": {
    "osm": {
      "type": "raster",
      "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "attribution": "© OpenStreetMap contributors"
    }
  },
  "layers": [{"id": "osm", "type": "raster", "source": "osm"}]
}
""".trimIndent()

private fun drawRoute(style: Style, route: GeoRoute?) {
    val coords = route?.coordinates?.filter { it.size >= 2 } ?: emptyList()
    if (coords.size < 2) return
    val line = LineString.fromLngLats(coords.map { Point.fromLngLat(it[0], it[1]) })
    val existing = style.getSourceAs<GeoJsonSource>("trip-route")
    if (existing != null) existing.setGeoJson(line)
    else {
        style.addSource(GeoJsonSource("trip-route", line))
        style.addLayer(LineLayer("trip-route-line", "trip-route").withProperties(
            PropertyFactory.lineColor("#F26B21"), PropertyFactory.lineWidth(5f)
        ))
    }
}

@Composable
fun DriftMap(modifier: Modifier = Modifier, center: GeoPoint? = null, route: GeoRoute? = null,
    onCenter: ((GeoPoint) -> Unit)? = null) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val centerCallback by rememberUpdatedState(onCenter)
    val currentRoute by rememberUpdatedState(route)
    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).also { it.onCreate(null) }
    }
    DisposableEffect(mapView, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    Box(modifier) {
        AndroidView(factory = {
            mapView.apply {
                getMapAsync { map ->
                    val initial = center ?: GeoPoint(18.5204, 73.8567)
                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(initial.lat, initial.lng), 13.0))
                    val style = if (BuildConfig.MAP_STYLE.isBlank()) Style.Builder().fromJson(rasterStyle)
                        else Style.Builder().fromUri(BuildConfig.MAP_STYLE)
                    map.setStyle(style) { loaded -> drawRoute(loaded, currentRoute) }
                    map.addOnCameraIdleListener {
                        val target = map.cameraPosition.target
                        if (target != null) centerCallback?.invoke(GeoPoint(target.latitude, target.longitude))
                    }
                }
            }
        }, modifier = Modifier.fillMaxSize(), update = { view ->
            view.getMapAsync { map -> map.style?.let { drawRoute(it, currentRoute) } }
        })
        if (onCenter != null) Text("●", Modifier.align(Alignment.Center).background(Color.White, MaterialTheme.shapes.small),
            color = DriftOrange, style = MaterialTheme.typography.headlineMedium)
    }
}

