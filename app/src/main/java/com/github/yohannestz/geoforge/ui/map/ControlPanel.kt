package com.github.yohannestz.geoforge.ui.map

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.yohannestz.geoforge.core.Format
import com.github.yohannestz.geoforge.core.LatLng
import com.github.yohannestz.geoforge.data.routing.TravelMode
import com.github.yohannestz.geoforge.data.search.Place
import com.github.yohannestz.geoforge.mock.LoopMode
import com.github.yohannestz.geoforge.mock.SimStatus
import com.github.yohannestz.geoforge.mock.SimulationPlan
import com.github.yohannestz.geoforge.mock.SimulationState
import com.github.yohannestz.geoforge.ui.components.OutlineCard
import com.github.yohannestz.geoforge.ui.components.PrimaryButton
import com.github.yohannestz.geoforge.ui.components.PulseDot
import com.github.yohannestz.geoforge.ui.components.SegmentedTabs
import com.github.yohannestz.geoforge.ui.components.Stepper
import com.github.yohannestz.geoforge.ui.components.TogglePill
import com.github.yohannestz.geoforge.ui.theme.GeoTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

const val MIN_SPEED_KMH = 1f
const val MAX_SPEED_KMH = 200f

fun stepSpeed(current: Float, up: Boolean): Float {
    // 1 km/h steps up to 10, then snap to the 5 km/h grid.
    val next = if (up) {
        if (current < 10f) current + 1f else (floor(current / 5f) + 1f) * 5f
    } else {
        if (current <= 10f) current - 1f else (ceil(current / 5f) - 1f) * 5f
    }
    return next.coerceIn(MIN_SPEED_KMH, MAX_SPEED_KMH)
}

// region planning

@Composable
fun PlannerPanel(
    ui: MapUiState,
    onModeChange: (PlanMode) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectPlace: (Place) -> Unit,
    onClearPoint: () -> Unit,
    onRemoveWaypoint: (Long) -> Unit,
    onReverse: () -> Unit,
    onClearWaypoints: () -> Unit,
    onTravelMode: (TravelMode) -> Unit,
    onSpeed: (Float) -> Unit,
    onFollowRoads: (Boolean) -> Unit,
    onMyLocation: (MyLocationRole) -> Unit,
    onRetryRoute: () -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.animateContentSize()) {
        Text(
            if (ui.mode == PlanMode.POINT) "Where do you want to be?" else "Plan your route",
            style = MaterialTheme.typography.h5,
        )
        Spacer(Modifier.height(16.dp))
        SegmentedTabs(
            options = PlanMode.entries,
            selected = ui.mode,
            label = { if (it == PlanMode.POINT) "Teleport" else "Route" },
            onSelect = onModeChange,
        )
        Spacer(Modifier.height(12.dp))
        SearchField(
            query = ui.query,
            searching = ui.searching,
            placeholder = when {
                ui.mode == PlanMode.POINT -> "Where to?"
                !ui.hasStart -> "Search for a starting point"
                !ui.hasDestination -> "Search for a destination"
                else -> "Add a stop"
            },
            onQueryChange = onQueryChange,
        )

        if (ui.query.isNotBlank()) {
            SearchResults(ui.results, ui.searching, onSelectPlace)
            return@Column
        }

        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = ui.mode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "planner",
        ) { mode ->
            when (mode) {
                PlanMode.POINT -> PointPlanner(ui.point, ui.pointLabel, onClearPoint)
                PlanMode.ROUTE -> RoutePlanner(
                    ui, onRemoveWaypoint, onReverse, onClearWaypoints, onTravelMode, onSpeed, onFollowRoads,
                    onMyLocation, onRetryRoute,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            text = if (ui.mode == PlanMode.POINT) "Teleport here" else "Start route",
            onClick = onStart,
            enabled = ui.canStart,
            icon = Icons.Rounded.PlayArrow,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    searching: Boolean,
    placeholder: String,
    onQueryChange: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(GeoTheme.colors.fill)
            .padding(start = 16.dp, end = 4.dp),
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (searching) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colors.onSurface)
            } else {
                Icon(Icons.Rounded.Search, null, Modifier.size(22.dp))
            }
        }
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (query.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.subtitle1, color = GeoTheme.colors.muted, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.subtitle1.copy(color = MaterialTheme.colors.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange(""); focus.clearFocus() }) {
                Icon(Icons.Rounded.Close, "Clear search", Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SearchResults(results: List<Place>, searching: Boolean, onSelect: (Place) -> Unit) {
    val focus = LocalFocusManager.current
    Column(Modifier.heightIn(min = 120.dp).padding(top = 8.dp)) {
        if (results.isEmpty() && !searching) {
            Text(
                "Type at least 3 letters, or paste “lat, lng”",
                style = MaterialTheme.typography.body2,
                color = GeoTheme.colors.muted,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
        results.forEachIndexed { i, place ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { focus.clearFocus(); onSelect(place) }
                    .padding(vertical = 12.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(GeoTheme.colors.fill),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Place, null, Modifier.size(20.dp)) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(place.title, style = MaterialTheme.typography.subtitle1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (place.subtitle.isNotBlank()) {
                        Text(
                            place.subtitle,
                            style = MaterialTheme.typography.body2,
                            color = GeoTheme.colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (i < results.lastIndex) Divider(color = GeoTheme.colors.divider, startIndent = 54.dp)
        }
    }
}

@Composable
private fun PointPlanner(point: LatLng?, label: String?, onClear: () -> Unit) {
    if (point == null) {
        Hint("Tap anywhere on the map to drop a pin")
        return
    }
    val clipboard = LocalClipboardManager.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GeoTheme.colors.divider, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colors.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Place, null, Modifier.size(20.dp), tint = MaterialTheme.colors.onPrimary) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label ?: "Dropped pin", style = MaterialTheme.typography.subtitle1, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Coordinates(point)
        }
        IconButton(onClick = { clipboard.setText(AnnotatedString(point.format(6))) }) {
            Icon(Icons.Rounded.ContentCopy, "Copy coordinates", Modifier.size(18.dp), tint = GeoTheme.colors.muted)
        }
        IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Clear pin", Modifier.size(20.dp)) }
    }
}

@Composable
private fun RoutePlanner(
    ui: MapUiState,
    onRemoveWaypoint: (Long) -> Unit,
    onReverse: () -> Unit,
    onClear: () -> Unit,
    onTravelMode: (TravelMode) -> Unit,
    onSpeed: (Float) -> Unit,
    onFollowRoads: (Boolean) -> Unit,
    onMyLocation: (MyLocationRole) -> Unit,
    onRetryRoute: () -> Unit,
) {
    Column {
        if (ui.waypoints.isEmpty()) {
            Hint("Search or tap the map to set a starting point, then a destination")
        } else {
            StopsTimeline(ui, onRemoveWaypoint, onReverse, onClear)
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (ui.fetchingMyLocation) "Finding your location…" else "Use my real location",
                style = MaterialTheme.typography.caption,
                color = GeoTheme.colors.muted,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TogglePill(
                    "As start",
                    Icons.Rounded.MyLocation,
                    ui.myLocationRole == MyLocationRole.START,
                    { onMyLocation(MyLocationRole.START) },
                )
                TogglePill(
                    "As destination",
                    Icons.Rounded.MyLocation,
                    ui.myLocationRole == MyLocationRole.END,
                    { onMyLocation(MyLocationRole.END) },
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Travel as", style = MaterialTheme.typography.subtitle1)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TravelMode.entries.forEach { mode ->
                val selected = ui.travelMode == mode
                val speed = if (selected) ui.speedKmh else mode.defaultSpeedKmh
                val eta = ui.route?.let { Format.duration(it.distanceMeters / (speed / 3.6)) }
                TravelOption(
                    icon = mode.icon(),
                    title = mode.label,
                    subtitle = "${speed.roundToInt()} km/h",
                    trailing = eta,
                    selected = selected,
                    onClick = { onTravelMode(mode) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Speed", style = MaterialTheme.typography.subtitle1)
                Text("Adjustable while moving", style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
            }
            Stepper(
                value = "${ui.speedKmh.roundToInt()} km/h",
                onMinus = { onSpeed(stepSpeed(ui.speedKmh, up = false)) },
                onPlus = { onSpeed(stepSpeed(ui.speedKmh, up = true)) },
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TogglePill("Follow roads", Icons.Rounded.AltRoute, ui.followRoads, { onFollowRoads(!ui.followRoads) })
        }

        Spacer(Modifier.height(14.dp))
        when {
            ui.routeLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    Modifier.weight(1f).height(4.dp).clip(CircleShape),
                    color = GeoTheme.colors.accent,
                    backgroundColor = GeoTheme.colors.fill,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (ui.routeAttempt > 1) "Retrying (${ui.routeAttempt}/3)…" else "Finding route…",
                    style = MaterialTheme.typography.caption,
                    color = GeoTheme.colors.muted,
                )
            }
            ui.route != null && ui.routeFailed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Couldn't reach the routing service · ${Format.distance(ui.route.distanceMeters)} straight line",
                    style = MaterialTheme.typography.caption,
                    color = GeoTheme.colors.muted,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TogglePill("Retry", Icons.Rounded.Refresh, selected = false, onClick = onRetryRoute)
            }
            ui.route != null -> Text(
                "${Format.distance(ui.route.distanceMeters)} · via ${ui.route.source}",
                style = MaterialTheme.typography.caption,
                color = GeoTheme.colors.muted,
            )
        }
    }
}

/** Pickup → stops → destination, joined by a dotted line (dot = start, square = end). */
@Composable
private fun StopsTimeline(
    ui: MapUiState,
    onRemove: (Long) -> Unit,
    onReverse: () -> Unit,
    onClear: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Stops", style = MaterialTheme.typography.subtitle1, modifier = Modifier.weight(1f))
        if (ui.waypoints.size >= 2) {
            IconButton(onClick = onReverse) { Icon(Icons.Rounded.SwapVert, "Reverse route") }
        }
        Text(
            "Clear",
            style = MaterialTheme.typography.subtitle2,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onClear).padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
    Spacer(Modifier.height(4.dp))
    val last = ui.waypoints.lastIndex
    // The last row is the destination once there are two points, or when the real location
    // was picked as the destination on its own.
    fun isEnd(i: Int) = i == last && (last > 0 || ui.myLocationRole == MyLocationRole.END)
    ui.waypoints.forEachIndexed { i, wp ->
        Row(Modifier.height(IntrinsicSize.Min)) {
            // timeline column
            Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxHeight()) {
                    DottedSegment(visible = i > 0, modifier = Modifier.weight(1f))
                    TimelineMarker(
                        kind = when {
                            isEnd(i) -> MarkerKind.END
                            i == 0 -> MarkerKind.START
                            else -> MarkerKind.STOP
                        },
                    )
                    DottedSegment(visible = i < last, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(GeoTheme.colors.fill)
                    .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            isEnd(i) -> "Destination"
                            i == 0 -> "Starting point"
                            else -> "Stop $i"
                        },
                        style = MaterialTheme.typography.caption,
                        color = GeoTheme.colors.muted,
                    )
                    if (wp.label != null) {
                        Text(wp.label, style = MaterialTheme.typography.body2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            wp.location.format(5),
                            style = MaterialTheme.typography.caption,
                            fontFamily = FontFamily.Monospace,
                            color = GeoTheme.colors.muted,
                        )
                    } else {
                        Text(wp.location.format(5), style = MaterialTheme.typography.body2, fontFamily = FontFamily.Monospace)
                    }
                }
                IconButton(onClick = { onRemove(wp.id) }) {
                    Icon(Icons.Rounded.Close, "Remove", Modifier.size(18.dp), tint = GeoTheme.colors.muted)
                }
            }
        }
    }
}

private enum class MarkerKind { START, STOP, END }

@Composable
private fun TimelineMarker(kind: MarkerKind) {
    val ink = MaterialTheme.colors.onSurface
    when (kind) {
        MarkerKind.START -> Box(
            Modifier.size(14.dp).clip(CircleShape).background(ink),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colors.surface)) }
        MarkerKind.STOP -> Box(Modifier.size(10.dp).clip(CircleShape).border(2.dp, ink, CircleShape))
        MarkerKind.END -> Box(
            Modifier.size(14.dp).background(ink),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(5.dp).background(MaterialTheme.colors.surface)) }
    }
}

@Composable
private fun DottedSegment(visible: Boolean, modifier: Modifier) {
    Column(
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.width(2.dp),
    ) {
        if (visible) repeat(3) { Box(Modifier.size(2.dp, 3.dp).background(GeoTheme.colors.muted)) }
    }
}

@Composable
internal fun TravelOption(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    OutlineCard(selected = selected, onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) MaterialTheme.colors.primary else GeoTheme.colors.fill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon, null, Modifier.size(22.dp),
                    tint = if (selected) MaterialTheme.colors.onPrimary else MaterialTheme.colors.onSurface,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.subtitle1)
                Text(subtitle, style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
            }
            if (trailing != null) Text(trailing, style = MaterialTheme.typography.subtitle1)
        }
    }
}

// endregion

// region running

@Composable
fun RunningPanel(
    sim: SimulationState,
    onSpeed: (Float) -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
) {
    val plan = sim.plan
    val isRoute = plan is SimulationPlan.Route
    Column(Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PulseDot(
                color = when (sim.status) {
                    SimStatus.PAUSED -> GeoTheme.colors.muted
                    SimStatus.ARRIVED -> GeoTheme.colors.destination
                    else -> GeoTheme.colors.accent
                },
                animate = sim.status == SimStatus.RUNNING,
                size = 8.dp,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                when (sim.status) {
                    SimStatus.STARTING -> "STARTING"
                    SimStatus.PAUSED -> "PAUSED"
                    SimStatus.ARRIVED -> "ARRIVED"
                    else -> "LIVE"
                },
                style = MaterialTheme.typography.overline,
                color = GeoTheme.colors.muted,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        plan is SimulationPlan.Point -> "You're here now"
                        sim.status == SimStatus.ARRIVED -> "You've arrived"
                        sim.status == SimStatus.PAUSED -> "Trip paused"
                        else -> "On the move"
                    },
                    style = MaterialTheme.typography.h5,
                )
                val subtitle = when {
                    plan is SimulationPlan.Point && plan.label != null -> plan.label
                    sim.status == SimStatus.ARRIVED -> "Holding the final position"
                    plan is SimulationPlan.Route && sim.reversing -> "Heading back to the start"
                    plan is SimulationPlan.Route && plan.loopMode != LoopMode.STOP && sim.laps > 0 -> "Lap ${sim.laps + 1}"
                    else -> null
                }
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.body2, color = GeoTheme.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (isRoute && sim.status != SimStatus.ARRIVED) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (sim.speedKmh > 0) Format.duration(sim.remainingMeters / (sim.speedKmh / 3.6)) else "—",
                        style = MaterialTheme.typography.h5,
                    )
                    Text(if (sim.reversing) "to start" else "to destination", style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
                }
            }
        }

        if (isRoute) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = sim.progress,
                color = GeoTheme.colors.accent,
                backgroundColor = GeoTheme.colors.fill,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(14.dp))
                    .background(GeoTheme.colors.fill)
                    .padding(vertical = 12.dp),
            ) {
                Stat(Icons.Rounded.AltRoute, "Traveled", Format.distance(sim.totalMeters - sim.remainingMeters), Modifier.weight(1f))
                VDivider()
                Stat(Icons.Rounded.Flag, "Left", Format.distance(sim.remainingMeters), Modifier.weight(1f))
                VDivider()
                Stat(Icons.Rounded.Speed, "Speed", "${sim.speedKmh.roundToInt()} km/h", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, null, Modifier.size(20.dp), tint = GeoTheme.colors.muted)
                Spacer(Modifier.width(10.dp))
                Text("Change speed", style = MaterialTheme.typography.subtitle2, modifier = Modifier.weight(1f))
                Stepper(
                    value = "${sim.speedKmh.roundToInt()} km/h",
                    onMinus = { onSpeed(stepSpeed(sim.speedKmh, up = false)) },
                    onPlus = { onSpeed(stepSpeed(sim.speedKmh, up = true)) },
                )
            }
        } else {
            sim.position?.let {
                Spacer(Modifier.height(8.dp))
                Coordinates(it)
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isRoute && sim.status != SimStatus.ARRIVED) {
                val paused = sim.status == SimStatus.PAUSED
                PrimaryButton(
                    text = if (paused) "Resume" else "Pause",
                    onClick = onPause,
                    enabled = sim.status != SimStatus.STARTING,
                    icon = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    container = GeoTheme.colors.fill,
                    content = MaterialTheme.colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            PrimaryButton(
                text = if (isRoute) "End trip" else "Stop",
                onClick = onStop,
                icon = Icons.Rounded.Stop,
                container = MaterialTheme.colors.error,
                content = MaterialTheme.colors.onError,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// endregion

// region bits

@Composable
private fun Stat(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Icon(icon, null, Modifier.size(18.dp), tint = GeoTheme.colors.muted)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.subtitle1)
        Text(label, style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
    }
}

@Composable
private fun VDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(GeoTheme.colors.divider))
}

@Composable
private fun Hint(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GeoTheme.colors.divider, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Icon(Icons.Rounded.TouchApp, null, tint = GeoTheme.colors.muted)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.body2, color = GeoTheme.colors.muted)
    }
}

@Composable
private fun Coordinates(point: LatLng) {
    Text(
        point.format(6),
        style = MaterialTheme.typography.caption,
        fontFamily = FontFamily.Monospace,
        color = GeoTheme.colors.muted,
    )
}

private fun TravelMode.icon(): ImageVector = when (this) {
    TravelMode.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk
    TravelMode.CYCLE -> Icons.AutoMirrored.Rounded.DirectionsBike
    TravelMode.DRIVE -> Icons.Rounded.DirectionsCar
}

// endregion
