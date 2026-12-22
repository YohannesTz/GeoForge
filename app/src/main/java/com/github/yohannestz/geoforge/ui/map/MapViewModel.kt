package com.github.yohannestz.geoforge.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.yohannestz.geoforge.GeoForgeApp
import com.github.yohannestz.geoforge.core.LatLng
import com.github.yohannestz.geoforge.core.RoutePath
import com.github.yohannestz.geoforge.data.routing.RouteResult
import com.github.yohannestz.geoforge.data.routing.TravelMode
import com.github.yohannestz.geoforge.data.search.Place
import com.github.yohannestz.geoforge.data.settings.GoogleMapType
import com.github.yohannestz.geoforge.data.settings.OsmStyle
import com.github.yohannestz.geoforge.data.settings.ThemeMode
import com.github.yohannestz.geoforge.map.CameraCommand
import com.github.yohannestz.geoforge.map.CameraPosition
import com.github.yohannestz.geoforge.map.MapStyleSpec
import com.github.yohannestz.geoforge.map.MapStyles
import com.github.yohannestz.geoforge.mock.MockLocationEngine
import com.github.yohannestz.geoforge.mock.SimulationController
import com.github.yohannestz.geoforge.mock.SimulationPlan
import com.github.yohannestz.geoforge.mock.SimulationState
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class PlanMode { POINT, ROUTE }

data class Waypoint(val id: Long, val location: LatLng, val label: String? = null)

data class SetupState(
    val hasLocationPermission: Boolean = true,
    val isMockApp: Boolean = true,
) {
    val ready: Boolean get() = hasLocationPermission && isMockApp
}

data class MapUiState(
    val mode: PlanMode = PlanMode.POINT,
    val point: LatLng? = null,
    val pointLabel: String? = null,
    val waypoints: List<Waypoint> = emptyList(),
    val travelMode: TravelMode = TravelMode.DRIVE,
    val speedKmh: Float = TravelMode.DRIVE.defaultSpeedKmh,
    val followRoads: Boolean = true,
    val loop: Boolean = false,
    val route: RouteResult? = null,
    val routeLoading: Boolean = false,
    val query: String = "",
    val results: List<Place> = emptyList(),
    val searching: Boolean = false,
    val followPosition: Boolean = true,
    val locating: Boolean = false,
) {
    val canStart: Boolean
        get() = when (mode) {
            PlanMode.POINT -> point != null
            PlanMode.ROUTE -> waypoints.size >= 2 && !routeLoading
        }

    /** Time at the chosen speed (not the provider's estimate, which assumes real traffic). */
    val etaSeconds: Double?
        get() = route?.let { if (speedKmh > 0) it.distanceMeters / (speedKmh / 3.6) else null }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as GeoForgeApp).container
    private val settingsRepo = container.settings

    private val _ui = MutableStateFlow(MapUiState())
    val ui: StateFlow<MapUiState> = _ui.asStateFlow()

    private val _setup = MutableStateFlow(SetupState())
    val setup: StateFlow<SetupState> = _setup.asStateFlow()

    val simulation: StateFlow<SimulationState> = SimulationController.state

    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow = messages.receiveAsFlow()

    private val cameraChannel = Channel<CameraCommand>(Channel.BUFFERED)
    val cameraCommands = cameraChannel.receiveAsFlow()

    var camera = CameraPosition(LatLng(9.0192, 38.7525), 12.0)
        private set
    private var hasCenteredOnUser = false

    private val darkTheme = MutableStateFlow(false)

    val themeMode: StateFlow<ThemeMode> = settingsRepo.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val askedBackground: StateFlow<Boolean> = settingsRepo.settings
        .map { it.askedBackground }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun markAskedBackground() {
        viewModelScope.launch { settingsRepo.setAskedBackground() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    val tiles: StateFlow<MapStyleSpec?> = combine(settingsRepo.settings, darkTheme) { s, dark ->
        TileKey(s.useGoogle, s.googleApiKey, s.googleMapType, s.osmStyle, dark)
    }
        .distinctUntilChanged()
        .mapLatest { resolveTiles(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private data class TileKey(
        val google: Boolean,
        val key: String,
        val type: GoogleMapType,
        val osmStyle: OsmStyle,
        val dark: Boolean,
    )

    private var nextId = 1L
    private var routeJob: Job? = null
    private var searchJob: Job? = null
    private var reverseJob: Job? = null
    private var cachedPath: Pair<List<LatLng>, RoutePath>? = null

    init {
        viewModelScope.launch {
            SimulationController.errors.collect { error ->
                if (error != null) {
                    messages.send(error)
                    SimulationController.consumeError()
                }
            }
        }
    }

    // region setup & camera

    fun setDarkTheme(dark: Boolean) {
        darkTheme.value = dark
    }

    fun refreshSetup() {
        val ctx = getApplication<Application>()
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        _setup.value = SetupState(granted, MockLocationEngine.isSelectedMockApp(ctx))
        if (granted && !hasCenteredOnUser && !simulation.value.isActive) {
            hasCenteredOnUser = true
            centerOnUser(initial = true)
        }
    }

    fun saveCamera(position: CameraPosition) {
        camera = position
    }

    fun centerOnUser(initial: Boolean = false) {
        simulation.value.position?.let {
            _ui.update { s -> s.copy(followPosition = true) }
            cameraChannel.trySend(CameraCommand.CenterOn(it, 16.0))
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(locating = true) }
            val location = currentLocation()
            _ui.update { it.copy(locating = false) }
            if (location != null) {
                cameraChannel.send(CameraCommand.CenterOn(location, if (initial) 14.0 else 16.0))
            } else if (!initial) {
                messages.send("Couldn't get your location")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): LatLng? {
        val ctx = getApplication<Application>()
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        val client = LocationServices.getFusedLocationProviderClient(ctx)
        return runCatching {
            (client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await() ?: client.lastLocation.await())
                ?.let { LatLng(it.latitude, it.longitude) }
        }.getOrNull()
    }

    fun toggleFollow() {
        _ui.update { it.copy(followPosition = !it.followPosition) }
        if (_ui.value.followPosition) simulation.value.position?.let { cameraChannel.trySend(CameraCommand.CenterOn(it)) }
    }

    /** Called on each simulation tick by the screen. */
    fun onSimulationPosition(position: LatLng) {
        if (_ui.value.followPosition) cameraChannel.trySend(CameraCommand.CenterOn(position))
    }

    fun routePathFor(points: List<LatLng>): RoutePath {
        cachedPath?.takeIf { it.first === points }?.let { return it.second }
        return RoutePath(points).also { cachedPath = points to it }
    }

    // endregion

    // region planning

    fun setMode(mode: PlanMode) = _ui.update { it.copy(mode = mode) }

    fun onMapTap(location: LatLng) {
        if (simulation.value.isActive) return
        when (_ui.value.mode) {
            PlanMode.POINT -> setPoint(location, null)
            PlanMode.ROUTE -> addWaypoint(location, null)
        }
    }

    private fun setPoint(location: LatLng, label: String?) {
        _ui.update { it.copy(point = location, pointLabel = label) }
        reverseJob?.cancel()
        if (label != null) return
        reverseJob = viewModelScope.launch {
            val s = settingsRepo.current()
            val name = runCatching {
                if (s.useGoogle) container.geocoding.reverseGoogle(location, s.googleApiKey)
                else container.geocoding.reverseOsm(location)
            }.getOrNull()
            if (_ui.value.point == location) _ui.update { it.copy(pointLabel = name) }
        }
    }

    fun clearPoint() {
        reverseJob?.cancel()
        _ui.update { it.copy(point = null, pointLabel = null) }
    }

    private fun addWaypoint(location: LatLng, label: String?) {
        if (_ui.value.waypoints.size >= MAX_WAYPOINTS) {
            messages.trySend("Up to $MAX_WAYPOINTS stops are supported")
            return
        }
        val id = nextId++
        _ui.update { it.copy(waypoints = it.waypoints + Waypoint(id, location, label)) }
        scheduleRoute()
        if (label == null) {
            // Name the stop in the background; the row shows coordinates until then.
            viewModelScope.launch {
                val s = settingsRepo.current()
                val name = runCatching {
                    if (s.useGoogle) container.geocoding.reverseGoogle(location, s.googleApiKey)
                    else container.geocoding.reverseOsm(location)
                }.getOrNull() ?: return@launch
                _ui.update { st -> st.copy(waypoints = st.waypoints.map { if (it.id == id) it.copy(label = name) else it }) }
            }
        }
    }

    fun removeWaypoint(id: Long) {
        _ui.update { s -> s.copy(waypoints = s.waypoints.filterNot { it.id == id }) }
        scheduleRoute()
    }

    fun reverseWaypoints() {
        _ui.update { it.copy(waypoints = it.waypoints.reversed()) }
        scheduleRoute()
    }

    fun clearWaypoints() {
        routeJob?.cancel()
        _ui.update { it.copy(waypoints = emptyList(), route = null, routeLoading = false) }
    }

    fun setTravelMode(mode: TravelMode) {
        _ui.update { it.copy(travelMode = mode, speedKmh = mode.defaultSpeedKmh) }
        if (simulation.value.isActive) SimulationController.setSpeed(mode.defaultSpeedKmh) else scheduleRoute()
    }

    fun setSpeed(kmh: Float) {
        _ui.update { it.copy(speedKmh = kmh) }
        if (simulation.value.isActive) SimulationController.setSpeed(kmh)
    }

    fun setFollowRoads(value: Boolean) {
        _ui.update { it.copy(followRoads = value) }
        scheduleRoute()
    }

    fun setLoop(value: Boolean) = _ui.update { it.copy(loop = value) }

    private fun scheduleRoute() {
        routeJob?.cancel()
        val points = _ui.value.waypoints.map { it.location }
        if (points.size < 2) {
            _ui.update { it.copy(route = null, routeLoading = false) }
            return
        }
        _ui.update { it.copy(routeLoading = true) }
        routeJob = viewModelScope.launch {
            delay(350)
            computeRoute(points)
        }
    }

    private suspend fun computeRoute(points: List<LatLng>): RouteResult {
        val state = _ui.value
        val s = settingsRepo.current()
        val routing = container.routing
        val result = if (!state.followRoads) {
            routing.straight(points)
        } else {
            try {
                if (s.useGoogle) {
                    try {
                        routing.google(points, state.travelMode, s.googleApiKey)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        messages.send("Google Routes failed (${e.message}). Using OSRM.")
                        routing.osrm(points, state.travelMode)
                    }
                } else {
                    routing.osrm(points, state.travelMode)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.send("Routing failed (${e.message ?: "network error"}). Using straight lines.")
                routing.straight(points)
            }
        }
        _ui.update { it.copy(route = result, routeLoading = false) }
        if (!simulation.value.isActive) cameraChannel.trySend(CameraCommand.Fit(result.points))
        return result
    }

    // endregion

    // region search

    fun onQueryChange(query: String) {
        _ui.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _ui.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        LatLng.parse(query)?.let { coord ->
            _ui.update { it.copy(results = listOf(Place(coord.format(6), "Coordinates", coord)), searching = false) }
            return
        }
        if (query.trim().length < 3) return
        searchJob = viewModelScope.launch {
            delay(500)
            _ui.update { it.copy(searching = true) }
            val s = settingsRepo.current()
            val results = try {
                if (s.useGoogle) {
                    try {
                        container.geocoding.searchGoogle(query, s.googleApiKey, camera.center)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        messages.send("Google search failed (${e.message}). Using OpenStreetMap.")
                        container.geocoding.searchOsm(query, camera.center)
                    }
                } else {
                    container.geocoding.searchOsm(query, camera.center)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.send("Search failed: ${e.message ?: "network error"}")
                emptyList()
            }
            _ui.update { it.copy(results = results, searching = false) }
        }
    }

    fun selectPlace(place: Place) {
        searchJob?.cancel()
        _ui.update { it.copy(query = "", results = emptyList(), searching = false) }
        cameraChannel.trySend(CameraCommand.CenterOn(place.location, 15.0))
        if (simulation.value.isActive) return
        when (_ui.value.mode) {
            PlanMode.POINT -> setPoint(
                place.location,
                // Raw coordinates get a reverse-geocoded name instead of echoing the numbers.
                if (place.subtitle == "Coordinates") null
                else listOf(place.title, place.subtitle).filter { it.isNotBlank() }.joinToString(", "),
            )
            PlanMode.ROUTE -> addWaypoint(place.location, place.title.takeIf { place.subtitle != "Coordinates" })
        }
    }

    // endregion

    // region simulation

    fun start(context: Context) {
        val state = _ui.value
        when (state.mode) {
            PlanMode.POINT -> {
                val point = state.point ?: return
                SimulationController.start(context, SimulationPlan.Point(point, state.pointLabel))
                _ui.update { it.copy(followPosition = true) }
                cameraChannel.trySend(CameraCommand.CenterOn(point, 16.0))
            }
            PlanMode.ROUTE -> viewModelScope.launch {
                routeJob?.cancel()
                val points = state.waypoints.map { it.location }
                if (points.size < 2) return@launch
                val route = state.route ?: run {
                    _ui.update { it.copy(routeLoading = true) }
                    computeRoute(points)
                }
                SimulationController.start(
                    context,
                    SimulationPlan.Route(route.points, _ui.value.speedKmh, _ui.value.loop),
                )
                _ui.update { it.copy(followPosition = true) }
                cameraChannel.send(CameraCommand.CenterOn(route.points.first(), 16.0))
            }
        }
    }

    fun stop(context: Context) = SimulationController.stop(context)

    fun togglePause() = SimulationController.togglePause()

    // endregion

    private suspend fun resolveTiles(key: TileKey): MapStyleSpec {
        if (key.google) {
            try {
                val session = container.googleTiles.session(key.key, key.type, key.dark)
                val name = "google-${key.type.name.lowercase()}" + if (key.dark && key.type == GoogleMapType.ROADMAP) "-dark" else ""
                return MapStyles.google(session, key.key, name, key.dark)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.send("Google Maps tiles unavailable (${e.message}). Showing OpenStreetMap.")
            }
        }
        return when (key.osmStyle) {
            OsmStyle.CLEAN -> MapStyles.clean(key.dark)
            OsmStyle.STANDARD -> MapStyles.standard(key.dark)
            OsmStyle.TOPO -> MapStyles.topo(key.dark)
        }
    }

    companion object {
        const val MAX_WAYPOINTS = 12
    }
}
