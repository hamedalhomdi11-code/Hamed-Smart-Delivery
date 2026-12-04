package com.hamed.smartdelivery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val DRIVER_SOURCE_ID = "hamed-driver-location"
private const val DRIVER_LAYER_ID = "hamed-driver-direction"

@Composable
fun DriverMap(
    latitude: Double?,
    longitude: Double?,
    bearing: Float?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember(context) {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var centeredOnDriver by remember { mutableStateOf(false) }

    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onDestroy() }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.pointerInteropFilter { event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                mapView.parent?.requestDisallowInterceptTouchEvent(true)
            } else if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                mapView.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
    )

    LaunchedEffect(mapView) {
        mapView.getMapAsync { mapInstance ->
            map = mapInstance
            mapInstance.setStyle(MAP_STYLE_URL) { style ->
                style.addSource(
                    GeoJsonSource(
                        DRIVER_SOURCE_ID,
                        FeatureCollection.fromFeatures(emptyArray())
                    )
                )
                val arrow = SymbolLayer(DRIVER_LAYER_ID, DRIVER_SOURCE_ID)
                arrow.setProperties(
                    PropertyFactory.textField("▲"),
                    PropertyFactory.textSize(30f),
                    PropertyFactory.textColor("#52E5D2"),
                    PropertyFactory.textHaloColor("#07111F"),
                    PropertyFactory.textHaloWidth(2.5f),
                    PropertyFactory.textAllowOverlap(true),
                    PropertyFactory.textIgnorePlacement(true),
                    PropertyFactory.textRotationAlignment("map"),
                    PropertyFactory.textRotate(0f)
                )
                style.addLayer(arrow)
                mapInstance.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                    .target(LatLng(24.7136, 46.6753))
                    .zoom(11.5)
                    .build()
                styleReady = true
            }
        }
    }

    LaunchedEffect(latitude, longitude) {
        if (latitude == null || longitude == null) centeredOnDriver = false
    }

    LaunchedEffect(map, styleReady, latitude, longitude, bearing) {
        val activeMap = map ?: return@LaunchedEffect
        if (!styleReady || latitude == null || longitude == null) return@LaunchedEffect
        val style = activeMap.style ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(DRIVER_SOURCE_ID) ?: return@LaunchedEffect
        source.setGeoJson(Feature.fromGeometry(Point.fromLngLat(longitude, latitude)))
        style.getLayerAs<SymbolLayer>(DRIVER_LAYER_ID)?.setProperties(
            PropertyFactory.textRotate(bearing ?: 0f)
        )
        if (!centeredOnDriver) {
            activeMap.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), 15.0),
                650
            )
            centeredOnDriver = true
        }
    }
}
