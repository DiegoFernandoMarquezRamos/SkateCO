package com.ud4.skateco.ui.components

import android.graphics.Color
import android.graphics.RectF
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.ui.viewmodel.CenterRequest
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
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
private const val CLUSTER_HALO_LAYER_ID = "spots-cluster-halo-layer"
private const val CLUSTER_LAYER_ID = "spots-clusters-layer"
private const val CLUSTER_COUNT_LAYER_ID = "spots-cluster-count-layer"
private const val UNCLUSTERED_HALO_LAYER_ID = "spots-unclustered-halo-layer"
private const val UNCLUSTERED_LAYER_ID = "spots-unclustered-layer"
private const val PROP_SPOT_ID = "spot_id"
private const val PROP_SELECTED = "selected"
private const val TAP_HITBOX_PX = 24f
private const val WIDE_ZOOM_THRESHOLD = 4.5
private const val WIDE_LON_SPAN_THRESHOLD = 120.0
private const val MAX_CLUSTER_EXPANSION_ZOOM = 15.0
private const val MY_LOCATION_ZOOM = 15.0

private val WORLD_BOUNDING_BOX = BoundingBox(
    minLon = -180.0,
    minLat = -85.0,
    maxLon = 180.0,
    maxLat = 85.0
)

@Composable
fun MapLibreMapView(
    spots: List<Spot>,
    selectedSpotId: String?,
    onSpotClick: (String) -> Unit,
    onCameraBoundsChanged: (BoundingBox) -> Unit,
    modifier: Modifier = Modifier,
    centerRequest: CenterRequest? = null,
    onCenterRequestConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var isStyleLoaded by remember { mutableStateOf(false) }

    val latestSpots by rememberUpdatedState(spots)
    val latestSelectedSpotId by rememberUpdatedState(selectedSpotId)
    val latestOnSpotClick by rememberUpdatedState(onSpotClick)
    val latestOnCameraBoundsChanged by rememberUpdatedState(onCameraBoundsChanged)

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

    // Actualización reactiva sin race condition con la carga del estilo OpenFreeMap Dark
    LaunchedEffect(spots, selectedSpotId, isStyleLoaded) {
        if (!isStyleLoaded) return@LaunchedEffect
        mapLibreMap?.getStyle { style ->
            val source = style.getSourceAs<GeoJsonSource>(SPOTS_SOURCE_ID)
            source?.setGeoJson(buildFeatureCollection(spots, selectedSpotId))
        }
    }

    // Centrado en la ubicación real del usuario (botón "Mi Ubicación")
    LaunchedEffect(centerRequest, mapLibreMap) {
        val request = centerRequest ?: return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(request.latitude, request.longitude),
                MY_LOCATION_ZOOM
            ),
            600
        )
        onCenterRequestConsumed()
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
                        configureNativeClustering(style, latestSpots, latestSelectedSpotId)
                        isStyleLoaded = true
                        emitNormalizedCameraBounds(map, latestOnCameraBoundsChanged)
                    }

                    map.addOnCameraIdleListener {
                        emitNormalizedCameraBounds(map, latestOnCameraBoundsChanged)
                    }

                    map.addOnMapClickListener { point ->
                        handleMapTap(
                            map = map,
                            tapLatLng = point,
                            onSpotClick = latestOnSpotClick
                        )
                    }
                }
            }
        }
    )
}

internal fun normalizeCameraBounds(
    zoom: Double,
    west: Double,
    south: Double,
    east: Double,
    north: Double
): BoundingBox {
    val crossesAntimeridian = west > east
    val lonSpan = east - west
    return if (zoom <= WIDE_ZOOM_THRESHOLD || crossesAntimeridian || lonSpan >= WIDE_LON_SPAN_THRESHOLD) {
        WORLD_BOUNDING_BOX
    } else {
        BoundingBox(
            minLon = west,
            minLat = south,
            maxLon = east,
            maxLat = north
        )
    }
}

private fun emitNormalizedCameraBounds(
    map: MapLibreMap,
    onCameraBoundsChanged: (BoundingBox) -> Unit
) {
    val visibleBounds = map.projection.visibleRegion.latLngBounds
    onCameraBoundsChanged(
        normalizeCameraBounds(
            zoom = map.cameraPosition.zoom,
            west = visibleBounds.longitudeWest,
            south = visibleBounds.latitudeSouth,
            east = visibleBounds.longitudeEast,
            north = visibleBounds.latitudeNorth
        )
    )
}

private fun handleMapTap(
    map: MapLibreMap,
    tapLatLng: LatLng,
    onSpotClick: (String) -> Unit
): Boolean {
    val screenPoint = map.projection.toScreenLocation(tapLatLng)
    val hitbox = RectF(
        screenPoint.x - TAP_HITBOX_PX,
        screenPoint.y - TAP_HITBOX_PX,
        screenPoint.x + TAP_HITBOX_PX,
        screenPoint.y + TAP_HITBOX_PX
    )

    val unclusteredFeatures = map.queryRenderedFeatures(hitbox, UNCLUSTERED_LAYER_ID)
    val clickedSpotId = unclusteredFeatures.firstOrNull()?.getStringProperty(PROP_SPOT_ID)
    if (clickedSpotId != null) {
        onSpotClick(clickedSpotId)
        return true
    }

    val clusterFeatures = map.queryRenderedFeatures(hitbox, CLUSTER_LAYER_ID)
    val clusterFeature = clusterFeatures.firstOrNull() ?: return false
    val clusterPoint = clusterFeature.geometry() as? Point ?: return false

    val currentZoom = map.cameraPosition.zoom
    val expansionZoom = runCatching {
        map.style
            ?.getSourceAs<GeoJsonSource>(SPOTS_SOURCE_ID)
            ?.getClusterExpansionZoom(clusterFeature)
            ?.toDouble()
    }.getOrNull()

    val targetZoom = minOf(
        MAX_CLUSTER_EXPANSION_ZOOM,
        maxOf(currentZoom + 2.0, expansionZoom ?: (currentZoom + 3.0))
    )

    map.animateCamera(
        CameraUpdateFactory.newLatLngZoom(
            LatLng(clusterPoint.latitude(), clusterPoint.longitude()),
            targetZoom
        ),
        450
    )
    return true
}

private fun configureNativeClustering(
    style: Style,
    spots: List<Spot>,
    selectedSpotId: String?
) {
    val greenCore = Color.parseColor("#22C55E")
    val urethaneLime = Color.parseColor("#CCFF00")

    if (style.getSource(SPOTS_SOURCE_ID) == null) {
        val options = GeoJsonOptions()
            .withCluster(true)
            .withClusterMaxZoom(13)
            .withClusterRadius(60)

        val source = GeoJsonSource(
            SPOTS_SOURCE_ID,
            buildFeatureCollection(spots, selectedSpotId),
            options
        )
        style.addSource(source)
    }

    // 1. Halo exterior verde para clusters (crece al alejar el mapa)
    if (style.getLayer(CLUSTER_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(CLUSTER_HALO_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(greenCore),
                PropertyFactory.circleOpacity(0.30f),
                PropertyFactory.circleBlur(0.35f),
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(
                            2,
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal(38f),
                                Expression.stop(10, 44f),
                                Expression.stop(50, 50f)
                            )
                        ),
                        Expression.stop(
                            12,
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal(26f),
                                Expression.stop(10, 31f),
                                Expression.stop(50, 36f)
                            )
                        )
                    )
                )
            ).withFilter(Expression.has("point_count"))
        )
    }

    // 2. Núcleo verde prominente con borde lima para clusters
    if (style.getLayer(CLUSTER_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(CLUSTER_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(greenCore),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor(urethaneLime),
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(
                            2,
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal(28f),
                                Expression.stop(10, 33f),
                                Expression.stop(50, 38f)
                            )
                        ),
                        Expression.stop(
                            12,
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal(20f),
                                Expression.stop(10, 25f),
                                Expression.stop(50, 30f)
                            )
                        )
                    )
                )
            ).withFilter(Expression.has("point_count"))
        )
    }

    // 3. Conteo del cluster con fuentes Noto Sans compatibles con OpenFreeMap Dark
    if (style.getLayer(CLUSTER_COUNT_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(CLUSTER_COUNT_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.textField(Expression.get("point_count_abbreviated")),
                PropertyFactory.textFont(arrayOf("Noto Sans Bold", "Noto Sans Regular")),
                PropertyFactory.textSize(14f),
                PropertyFactory.textColor(Color.WHITE),
                PropertyFactory.textIgnorePlacement(true),
                PropertyFactory.textAllowOverlap(true)
            ).withFilter(Expression.has("point_count"))
        )
    }

    // 4. Halo verde para spots aislados (crece al alejar para que 1 solo spot sea visible a zoom mundo)
    if (style.getLayer(UNCLUSTERED_HALO_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(UNCLUSTERED_HALO_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(greenCore),
                PropertyFactory.circleOpacity(0.30f),
                PropertyFactory.circleBlur(0.30f),
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(2, 28f),
                        Expression.stop(6, 18f),
                        Expression.stop(10, 0f)
                    )
                )
            ).withFilter(Expression.not(Expression.has("point_count")))
        )
    }

    // 5. Pin individual (resaltado y visible incluso a zoom lejano)
    if (style.getLayer(UNCLUSTERED_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(UNCLUSTERED_LAYER_ID, SPOTS_SOURCE_ID).withProperties(
                PropertyFactory.circleColor(urethaneLime),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor(Color.WHITE),
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(2, 15f),
                        Expression.stop(
                            12,
                            Expression.switchCase(
                                Expression.eq(Expression.get(PROP_SELECTED), Expression.literal(true)),
                                Expression.literal(13f),
                                Expression.literal(10f)
                            )
                        )
                    )
                )
            ).withFilter(Expression.not(Expression.has("point_count")))
        )
    }
}

private fun buildFeatureCollection(spots: List<Spot>, selectedSpotId: String?): FeatureCollection {
    val features = spots.map { spot ->
        Feature.fromGeometry(Point.fromLngLat(spot.longitude, spot.latitude)).apply {
            addStringProperty(PROP_SPOT_ID, spot.id)
            addStringProperty("name", spot.name)
            addBooleanProperty(PROP_SELECTED, spot.id == selectedSpotId)
        }
    }
    return FeatureCollection.fromFeatures(features)
}
