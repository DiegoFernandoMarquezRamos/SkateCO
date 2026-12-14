package com.ud4.skateco.ui.components

import android.graphics.Color
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val OPENFREEMAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
private const val SPOTS_SOURCE_ID = "spots-source"
private const val CLUSTER_LAYER_ID = "spots-clusters-layer"
private const val CLUSTER_COUNT_LAYER_ID = "spots-cluster-count-layer"
private const val UNCLUSTERED_LAYER_ID = "spots-unclustered-layer"
private const val PROP_SPOT_ID = "spot_id"

@Composable
fun MapLibreMapView(
    spots: List<Spot>,
    selectedSpotId: String?,
    onSpotClick: (String) -> Unit,
    onCameraBoundsChanged: (BoundingBox) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }

    val mapView = remember {
        MapView(context).apply {
            onCreate(Bundle())
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    mapLibreMap = map
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(40.4168, -3.7038))
                        .zoom(12.0)
                        .build()

                    map.setStyle(Style.Builder().fromUri(OPENFREEMAP_DARK_STYLE_URL)) { style ->
                        configureNativeClustering(style, spots)
                    }

                    map.addOnCameraIdleListener {
                        val visibleBounds = map.projection.visibleRegion.latLngBounds
                        onCameraBoundsChanged(
                            BoundingBox(
                                minLon = visibleBounds.longitudeWest,
                                minLat = visibleBounds.latitudeSouth,
                                maxLon = visibleBounds.longitudeEast,
                                maxLat = visibleBounds.latitudeNorth
                            )
                        )
                    }

                    map.addOnMapClickListener { point ->
                        val screenPoint = map.projection.toScreenLocation(point)
                        val features = map.queryRenderedFeatures(screenPoint, UNCLUSTERED_LAYER_ID)
                        val clickedId = features.firstOrNull()?.getStringProperty(PROP_SPOT_ID)
                        if (clickedId != null) {
                            onSpotClick(clickedId)
                            true
                        } else {
                            false
                        }
                    }
                }
            }
        },
        update = {
            mapLibreMap?.getStyle { style ->
                val source = style.getSourceAs<GeoJsonSource>(SPOTS_SOURCE_ID)
                source?.setGeoJson(buildFeatureCollection(spots, selectedSpotId))
            }
        }
    )
}

private fun configureNativeClustering(style: Style, spots: List<Spot>) {
    if (style.getSource(SPOTS_SOURCE_ID) == null) {
        val options = GeoJsonOptions()
            .withCluster(true)
            .withClusterMaxZoom(14)
            .withClusterRadius(50)

        val source = GeoJsonSource(
            SPOTS_SOURCE_ID,
            buildFeatureCollection(spots, null),
            options
        )
        style.addSource(source)
    }

    if (style.getLayer(CLUSTER_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(CLUSTER_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(Color.parseColor("#CCFF00")),
                PropertyFactory.circleRadius(20f),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor(Color.parseColor("#121214"))
            ).withFilter(Expression.has("point_count"))
        )
    }

    if (style.getLayer(CLUSTER_COUNT_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(CLUSTER_COUNT_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.textField(Expression.toString(Expression.get("point_count"))),
                PropertyFactory.textSize(12f),
                PropertyFactory.textColor(Color.parseColor("#121214")),
                PropertyFactory.textIgnorePlacement(true),
                PropertyFactory.textAllowOverlap(true)
            ).withFilter(Expression.has("point_count"))
        )
    }

    if (style.getLayer(UNCLUSTERED_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(UNCLUSTERED_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(Color.parseColor("#CCFF00")),
                PropertyFactory.circleRadius(9f),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor(Color.WHITE)
            ).withFilter(Expression.not(Expression.has("point_count")))
        )
    }
}

private fun buildFeatureCollection(spots: List<Spot>, selectedSpotId: String?): FeatureCollection {
    val features = spots.map { spot ->
        Feature.fromGeometry(Point.fromLngLat(spot.longitude, spot.latitude)).apply {
            addStringProperty(PROP_SPOT_ID, spot.id)
            addStringProperty("name", spot.name)
            addBooleanProperty("selected", spot.id == selectedSpotId)
        }
    }
    return FeatureCollection.fromFeatures(features)
}
