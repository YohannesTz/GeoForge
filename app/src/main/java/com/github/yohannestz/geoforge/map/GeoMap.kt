package com.github.yohannestz.geoforge.map

import android.content.Context
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.yohannestz.geoforge.core.LatLng
import com.github.yohannestz.geoforge.ui.theme.GeoTheme
import kotlinx.coroutines.flow.Flow
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.camera.CameraPosition as MlCameraPosition
import org.maplibre.android.geometry.LatLng as MlLatLng

sealed interface CameraCommand {
    data class CenterOn(val target: LatLng, val zoom: Double? = null) : CameraCommand
    data class Fit(val points: List<LatLng>) : CameraCommand

    /**
     * Tracking: centre on [target] at a fixed zoom, north-up and flat, gliding linearly over
     * [durationMs] (the time between fixes) so consecutive fixes join into one motion.
     */
    data class Track(val target: LatLng, val durationMs: Int) : CameraCommand
}

data class CameraPosition(val center: LatLng, val zoom: Double)

data class MapContent(
    val point: LatLng? = null,
    val waypoints: List<LatLng> = emptyList(),
    /** A lone waypoint is drawn as the destination rather than the start. */
    val loneIsDestination: Boolean = false,
    /**
     * Draw the position marker at the camera's centre instead of at [position], updated every
     * frame, so it stays exactly centred while the camera glides along during tracking.
     */
    val positionAtCameraCenter: Boolean = false,
    val route: List<LatLng> = emptyList(),
    val traveled: List<LatLng> = emptyList(),
    val position: LatLng? = null,
    /** Non-null shows a heading arrow on the position marker. */
    val bearing: Float? = null,
)

private data class MapColors(
    val ink: Int,
    val inner: Int,
    val accent: Int,
    val route: Int,
    val casing: Int,
    val traveled: Int,
)

private fun LatLng.ml() = MlLatLng(latitude, longitude)

/**
 * MapLibre map. Vector (Clean) and raster (Standard, Topo, Google) styles share one renderer;
 * route and markers are GeoJSON layers drawn on top of whichever style is loaded.
 */
@Composable
fun GeoMap(
    /** Null until the style is resolved; nothing is loaded meanwhile. */
    style: MapStyleSpec?,
    content: MapContent,
    initialCamera: CameraPosition,
    cameraCommands: Flow<CameraCommand>,
    onTap: (LatLng) -> Unit,
    onCameraSaved: (CameraPosition) -> Unit,
    modifier: Modifier = Modifier,
    /** Height in px of UI covering the bottom of the map; the camera centre is lifted above it. */
    bottomObscuredPx: Int = 0,
    /** The user started dragging or pinching the map. */
    onUserGesture: () -> Unit = {},
) {
    val context = LocalContext.current
    val m2 = MaterialTheme.colors
    val ext = GeoTheme.colors
    val colors = MapColors(
        ink = m2.onSurface.toArgb(),
        inner = m2.surface.toArgb(),
        accent = ext.accent.toArgb(),
        route = ext.mapRoute.toArgb(),
        casing = ext.mapCasing.toArgb(),
        traveled = ext.muted.toArgb(),
    )
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnCameraSaved by rememberUpdatedState(onCameraSaved)
    val bottomPx by rememberUpdatedState(bottomObscuredPx)
    val currentOnUserGesture by rememberUpdatedState(onUserGesture)

    val mapView = remember { createMapView(context, initialCamera) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val renderer = remember { MapRenderer(MarkerIcons(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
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
        mapView.getMapAsync { m ->
            m.uiSettings.apply {
                isLogoEnabled = false
                isAttributionEnabled = false
                isCompassEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
            }
            // Track the camera live so searches can be biased to the visible area.
            m.addOnCameraIdleListener {
                m.cameraPosition.target?.let {
                    currentOnCameraSaved(CameraPosition(LatLng(it.latitude, it.longitude), m.cameraPosition.zoom))
                }
            }
            m.addOnCameraMoveListener { renderer.onCameraMove() }
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) currentOnUserGesture()
            }
            m.addOnMapClickListener { p ->
                currentOnTap(LatLng(p.latitude, p.longitude))
                true
            }
            // A style that fails (e.g. network hiccup on first launch) is retried once the map idles.
            mapView.addOnDidFailLoadingMapListener { mapView.postDelayed({ renderer.retry() }, 1500) }
            renderer.attach(m)
            map = m
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            map?.cameraPosition?.let { cam ->
                cam.target?.let { currentOnCameraSaved(CameraPosition(LatLng(it.latitude, it.longitude), cam.zoom)) }
            }
            val state = lifecycleOwner.lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(map, cameraCommands) {
        val m = map ?: return@LaunchedEffect
        cameraCommands.collect { command ->
            val bottom = bottomPx.toDouble()
            when (command) {
                is CameraCommand.CenterOn -> {
                    // Always north-up and flat, which also leaves the navigation view.
                    val cam = MlCameraPosition.Builder()
                        .target(command.target.ml())
                        .zoom(command.zoom ?: m.cameraPosition.zoom.coerceAtMost(16.0))
                        .bearing(0.0)
                        .tilt(0.0)
                        .padding(0.0, 0.0, 0.0, bottom)
                        .build()
                    m.animateCamera(CameraUpdateFactory.newCameraPosition(cam), if (command.zoom != null) 700 else 450)
                }
                is CameraCommand.Track -> {
                    val cam = MlCameraPosition.Builder()
                        .target(command.target.ml())
                        .zoom(TRACK_ZOOM)
                        .bearing(0.0)
                        .tilt(0.0)
                        .padding(0.0, 0.0, 0.0, bottom)
                        .build()
                    // Linear easing so consecutive fixes join into one continuous glide.
                    m.easeCamera(CameraUpdateFactory.newCameraPosition(cam), command.durationMs, false)
                }
                is CameraCommand.Fit -> if (command.points.size >= 2) {
                    val bounds = LatLngBounds.Builder().includes(command.points.map { it.ml() }).build()
                    val d = context.resources.displayMetrics.density
                    val side = (64 * d).toInt()
                    val top = (110 * d).toInt()
                    val fitted = m.getCameraForLatLngBounds(bounds, intArrayOf(side, top, side, bottomPx + side))
                    val target = fitted?.target
                    if (fitted != null && target != null) {
                        val cam = MlCameraPosition.Builder()
                            .target(target)
                            .zoom(fitted.zoom)
                            .padding(0.0, 0.0, 0.0, bottom)
                            .build()
                        m.animateCamera(CameraUpdateFactory.newCameraPosition(cam), 700)
                    }
                }
            }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { renderer.render(style, colors, content) },
    )
}

private fun createMapView(context: Context, camera: CameraPosition): MapView {
    val options = MapLibreMapOptions.createFromAttributes(context)
        .camera(MlCameraPosition.Builder().target(camera.center.ml()).zoom(camera.zoom).build())
        .minZoomPreference(2.0)
        .maxZoomPreference(20.0)
        .logoEnabled(false)
        .attributionEnabled(false)
        .compassEnabled(false)
    return MapView(context, options).apply { onCreate(null) }
}

/** Owns the overlay sources/layers and re-syncs them with [MapContent] on every update. */
private class MapRenderer(private val icons: MarkerIcons) {
    private var map: MapLibreMap? = null
    private var styleId: String? = null
    private var loaded: Style? = null

    private var pendingStyle: MapStyleSpec? = null
    private var colors: MapColors? = null
    private var content: MapContent = MapContent()

    fun attach(m: MapLibreMap) {
        map = m
        pendingStyle?.let { applyStyle(it) }
    }

    fun render(spec: MapStyleSpec?, colors: MapColors, content: MapContent) {
        this.colors = colors
        this.content = content
        if (spec != null) pendingStyle = spec
        if (spec != null && map != null && spec.id != styleId) applyStyle(spec) else sync()
    }

    fun retry() {
        val spec = pendingStyle ?: return
        styleId = null
        if (map != null) applyStyle(spec)
    }

    private fun applyStyle(spec: MapStyleSpec) {
        val m = map ?: return
        styleId = spec.id
        loaded = null
        val builder = spec.uri?.let { Style.Builder().fromUri(it) } ?: Style.Builder().fromJson(spec.json ?: return)
        m.setStyle(builder) { style ->
            if (styleId != spec.id) return@setStyle
            install(style)
            loaded = style
            sync()
        }
    }

    private fun install(style: Style) {
        style.addSource(GeoJsonSource(SRC_ROUTE))
        style.addSource(GeoJsonSource(SRC_TRAVELED))
        style.addSource(GeoJsonSource(SRC_MARKERS))
        style.addSource(GeoJsonSource(SRC_POSITION))
        fun line(id: String, source: String, width: Float) = LineLayer(id, source).withProperties(
            PropertyFactory.lineWidth(width),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
        style.addLayer(line(LAYER_CASING, SRC_ROUTE, 9f))
        style.addLayer(line(LAYER_ROUTE, SRC_ROUTE, 5f))
        style.addLayer(line(LAYER_TRAVELED, SRC_TRAVELED, 5f))
        style.addLayer(
            SymbolLayer(LAYER_MARKERS, SRC_MARKERS).withProperties(
                PropertyFactory.iconImage(Expression.get(PROP_ICON)),
                PropertyFactory.iconAnchor(Expression.get(PROP_ANCHOR)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.symbolSortKey(Expression.get(PROP_Z)),
            ),
        )
        // Its own source and layer: it changes every tick (or every frame while tracking).
        style.addLayer(
            SymbolLayer(LAYER_POSITION, SRC_POSITION).withProperties(
                PropertyFactory.iconImage(Expression.get(PROP_ICON)),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }

    /** Keeps the tracked position marker on the camera centre during every animation frame. */
    fun onCameraMove() {
        if (content.positionAtCameraCenter) syncPosition()
    }

    private fun syncPosition() {
        val style = loaded ?: return
        val c = colors ?: return
        val content = content
        val at = if (content.positionAtCameraCenter) {
            map?.cameraPosition?.target?.let { LatLng(it.latitude, it.longitude) } ?: content.position
        } else {
            content.position
        }
        val features = if (content.position == null || at == null) {
            emptyList()
        } else {
            val icon = icons.position(c.accent, content.bearing)
            if (style.getImage(icon.name) == null) style.addImage(icon.name, icon.bitmap)
            listOf(
                Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply {
                    addStringProperty(PROP_ICON, icon.name)
                },
            )
        }
        style.getSourceAs<GeoJsonSource>(SRC_POSITION)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    private fun sync() {
        val style = loaded ?: return
        val c = colors ?: return
        val content = content

        style.getLayer(LAYER_CASING)?.setProperties(PropertyFactory.lineColor(c.casing))
        style.getLayer(LAYER_ROUTE)?.setProperties(PropertyFactory.lineColor(c.route))
        style.getLayer(LAYER_TRAVELED)?.setProperties(PropertyFactory.lineColor(c.traveled))

        style.getSourceAs<GeoJsonSource>(SRC_ROUTE)?.setGeoJson(lineCollection(content.route))
        style.getSourceAs<GeoJsonSource>(SRC_TRAVELED)?.setGeoJson(lineCollection(content.traveled))

        val features = ArrayList<Feature>()
        fun add(at: LatLng, icon: MarkerIcon, anchor: String, z: Int) {
            if (style.getImage(icon.name) == null) style.addImage(icon.name, icon.bitmap)
            features += Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply {
                addStringProperty(PROP_ICON, icon.name)
                addStringProperty(PROP_ANCHOR, anchor)
                addNumberProperty(PROP_Z, z)
            }
        }
        val last = content.waypoints.lastIndex
        content.waypoints.forEachIndexed { i, p ->
            val icon = when {
                i == last && (last > 0 || content.loneIsDestination) -> icons.destination(c.ink, c.inner)
                i == 0 -> icons.start(c.ink, c.inner)
                else -> icons.badge(c.ink, i.toString())
            }
            add(p, icon, Property.ICON_ANCHOR_CENTER, i)
        }
        content.point?.let { add(it, icons.pin(c.ink), Property.ICON_ANCHOR_BOTTOM, 100) }
        style.getSourceAs<GeoJsonSource>(SRC_MARKERS)?.setGeoJson(FeatureCollection.fromFeatures(features))
        syncPosition()
    }

    private fun lineCollection(points: List<LatLng>): FeatureCollection =
        if (points.size < 2) {
            FeatureCollection.fromFeatures(emptyList())
        } else {
            FeatureCollection.fromFeature(
                Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) })),
            )
        }

    private companion object {
        const val SRC_ROUTE = "gf-route"
        const val SRC_TRAVELED = "gf-traveled"
        const val SRC_MARKERS = "gf-markers"
        const val SRC_POSITION = "gf-position"
        const val LAYER_POSITION = "gf-position"
        const val LAYER_CASING = "gf-route-casing"
        const val LAYER_ROUTE = "gf-route-line"
        const val LAYER_TRAVELED = "gf-traveled-line"
        const val LAYER_MARKERS = "gf-markers"
        const val PROP_ICON = "icon"
        const val PROP_ANCHOR = "anchor"
        const val PROP_Z = "z"
    }
}

private const val TRACK_ZOOM = 17.0
