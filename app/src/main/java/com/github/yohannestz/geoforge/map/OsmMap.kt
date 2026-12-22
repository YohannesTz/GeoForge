package com.github.yohannestz.geoforge.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import androidx.compose.material.MaterialTheme
import com.github.yohannestz.geoforge.ui.theme.GeoTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.yohannestz.geoforge.core.LatLng
import kotlinx.coroutines.flow.Flow
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

sealed interface CameraCommand {
    data class CenterOn(val target: LatLng, val zoom: Double? = null) : CameraCommand
    data class Fit(val points: List<LatLng>) : CameraCommand
}

data class CameraPosition(val center: LatLng, val zoom: Double)

data class MapContent(
    val point: LatLng? = null,
    val waypoints: List<LatLng> = emptyList(),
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
    val loading: Int,
)

@Composable
fun OsmMap(
    tileSource: ITileSource,
    tileFilter: ColorFilter?,
    content: MapContent,
    initialCamera: CameraPosition,
    cameraCommands: Flow<CameraCommand>,
    onTap: (LatLng) -> Unit,
    onCameraSaved: (CameraPosition) -> Unit,
    modifier: Modifier = Modifier,
    /** Height in px of UI covering the bottom of the map; the camera centre is lifted above it. */
    bottomObscuredPx: Int = 0,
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
        loading = m2.background.toArgb(),
    )
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnCameraSaved by rememberUpdatedState(onCameraSaved)

    val mapView = remember { createMapView(context, initialCamera) }
    val renderer = remember {
        MapRenderer(mapView, MarkerIcons(context)) { currentOnTap(it) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val c = mapView.mapCenter
            currentOnCameraSaved(CameraPosition(LatLng(c.latitude, c.longitude), mapView.zoomLevelDouble))
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(cameraCommands) {
        cameraCommands.collect { command ->
            when (command) {
                is CameraCommand.CenterOn -> {
                    val target = GeoPoint(command.target.latitude, command.target.longitude)
                    if (command.zoom != null) {
                        mapView.controller.animateTo(target, command.zoom, 600L)
                    } else {
                        mapView.controller.animateTo(target)
                    }
                }
                is CameraCommand.Fit -> if (command.points.size >= 2) {
                    val box = BoundingBox.fromGeoPointsSafe(command.points.map { GeoPoint(it.latitude, it.longitude) })
                    val pad = (64 * context.resources.displayMetrics.density).toInt()
                    mapView.post { mapView.zoomToBoundingBox(box.increaseByScale(1.6f), true, pad) }
                }
            }
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = {
            if (it.mapCenterOffsetY != -bottomObscuredPx / 2) it.setMapCenterOffset(0, -bottomObscuredPx / 2)
            renderer.render(tileSource, tileFilter, colors, content)
        },
    )
}

@SuppressLint("ClickableViewAccessibility")
private fun createMapView(context: Context, camera: CameraPosition) = MapView(context).apply {
    setMultiTouchControls(true)
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    isTilesScaledToDpi = true
    isHorizontalMapRepetitionEnabled = true
    isVerticalMapRepetitionEnabled = false
    setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
    minZoomLevel = 3.0
    maxZoomLevel = 20.5
    controller.setZoom(camera.zoom)
    controller.setCenter(GeoPoint(camera.center.latitude, camera.center.longitude))
}

/** Owns the persistent overlays and re-syncs them with [MapContent] on every update. */
private class MapRenderer(
    private val mapView: MapView,
    private val icons: MarkerIcons,
    onTap: (LatLng) -> Unit,
) {
    private var tileSource: ITileSource? = null
    private var tileFilter: ColorFilter? = null
    private val density = mapView.resources.displayMetrics.density

    private val events = MapEventsOverlay(object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
            onTap(LatLng(p.latitude, p.longitude))
            return true
        }

        override fun longPressHelper(p: GeoPoint): Boolean = false
    })

    private fun line(widthDp: Float) = Polyline(mapView).apply {
        infoWindow = null
        outlinePaint.strokeWidth = widthDp * density
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        outlinePaint.isAntiAlias = true
    }

    private val casing = line(9f)
    private val routeLine = line(5f)
    private val traveledLine = line(5f)
    private val pointMarker = marker(Marker.ANCHOR_BOTTOM)
    private val positionMarker = marker(Marker.ANCHOR_CENTER)
    private val waypointMarkers = mutableListOf<Marker>()

    private fun marker(anchorV: Float) = Marker(mapView).apply {
        setAnchor(Marker.ANCHOR_CENTER, anchorV)
        infoWindow = null
        setOnMarkerClickListener { _, _ -> true }
    }

    fun render(source: ITileSource, filter: ColorFilter?, colors: MapColors, content: MapContent) {
        if (source !== tileSource) {
            mapView.setTileSource(source)
            tileSource = source
        }
        if (filter !== tileFilter) {
            mapView.overlayManager.tilesOverlay.setColorFilter(filter)
            tileFilter = filter
        }
        // Colour filters also tint the "loading" placeholder, so keep it transparent and let
        // the view background (unfiltered) show through while tiles download.
        mapView.setBackgroundColor(colors.loading)
        mapView.overlayManager.tilesOverlay.apply {
            setLoadingBackgroundColor(Color.TRANSPARENT)
            setLoadingLineColor(Color.TRANSPARENT)
        }

        val overlays = mapView.overlays
        overlays.clear()

        if (content.route.size >= 2) {
            val routePoints = content.route.map { GeoPoint(it.latitude, it.longitude) }
            casing.setPoints(routePoints)
            casing.outlinePaint.color = colors.casing
            routeLine.setPoints(routePoints)
            routeLine.outlinePaint.color = colors.route
            overlays.add(casing)
            overlays.add(routeLine)
        }
        if (content.traveled.size >= 2) {
            traveledLine.setPoints(content.traveled.map { GeoPoint(it.latitude, it.longitude) })
            traveledLine.outlinePaint.color = colors.traveled
            overlays.add(traveledLine)
        }

        while (waypointMarkers.size < content.waypoints.size) waypointMarkers += marker(Marker.ANCHOR_CENTER)
        content.waypoints.forEachIndexed { i, p ->
            val last = content.waypoints.lastIndex
            waypointMarkers[i].apply {
                position = GeoPoint(p.latitude, p.longitude)
                icon = when {
                    i == 0 -> icons.start(colors.ink, colors.inner)
                    i == last -> icons.destination(colors.ink, colors.inner)
                    else -> icons.badge(colors.ink, i.toString())
                }
            }
            overlays.add(waypointMarkers[i])
        }

        content.point?.let {
            pointMarker.position = GeoPoint(it.latitude, it.longitude)
            pointMarker.icon = icons.pin(colors.ink)
            overlays.add(pointMarker)
        }

        content.position?.let {
            positionMarker.position = GeoPoint(it.latitude, it.longitude)
            positionMarker.icon = icons.position(colors.accent, content.bearing)
            overlays.add(positionMarker)
        }

        overlays.add(events) // last = topmost, receives taps first
        mapView.invalidate()
    }
}
