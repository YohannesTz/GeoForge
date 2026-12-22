package com.github.yohannestz.geoforge.ui.map

import android.util.Log
import com.github.yohannestz.geoforge.data.net.HttpException
import com.github.yohannestz.geoforge.data.settings.RouteResolution
import com.github.yohannestz.geoforge.mock.LoopMode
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

data class Waypoint(
    val id: Long,
    val location: LatLng,
    val label: String? = null,
    val isMyLocation: Boolean = false,
)

/** Where the device's real location sits in the route. It is used at most once. */
enum class MyLocationRole { START, END }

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
    /** Non-null when the real location is in [waypoints]: first item for START, last for END. */
    val myLocationRole: MyLocationRole? = null,
    val fetchingMyLocation: Boolean = false,
    val travelMode: TravelMode = TravelMode.DRIVE,
    val speedKmh: Float = TravelMode.DRIVE.defaultSpeedKmh,
    val followRoads: Boolean = true,
    /** Last loop choice from the Start dialog, offered again next time. */
    val loopMode: LoopMode = LoopMode.STOP,
    val route: RouteResult? = null,
    val routeLoading: Boolean = false,
    /** 1-based try of the current route request; above 1 means it is retrying. */
    val routeAttempt: Int = 0,
    /** Road routing failed after all retries and [route] is the straight-line fallback. */
    val routeFailed: Boolean = false,
    val query: String = "",
    val results: List<Place> = emptyList(),
    val searching: Boolean = false,
    val followPosition: Boolean = true,
    /** Camera locked on the indicator at a fixed zoom, gliding with it. Implies [followPosition]. */
    val navigationView: Boolean = false,
    val locating: Boolean = false,
) {
    val canStart: Boolean
        get() = when (mode) {
            PlanMode.POINT -> point != null
            PlanMode.ROUTE -> waypoints.size >= 2 && !routeLoading
        }

    /** A starting point is set (the real location as END alone doesn't count). */
    val hasStart: Boolean
        get() = waypoints.size >= 2 || (waypoints.size == 1 && myLocationRole != MyLocationRole.END)

    val hasDestination: Boolean
        get() = waypoints.size >= 2 || myLocationRole == MyLocationRole.END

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
    private var myLocationJob: Job? = null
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

    /** The device's real fix, ignoring any position GeoForge (or another app) is mocking. */
    @SuppressLint("MissingPermission")
    private suspend fun realLocation(): LatLng? {
        val ctx = getApplication<Application>()
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        val client = LocationServices.getFusedLocationProviderClient(ctx)
        return runCatching {
            val fix = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                ?.takeUnless { it.isMocked() }
                ?: client.lastLocation.await()?.takeUnless { it.isMocked() }
            fix?.let { LatLng(it.latitude, it.longitude) }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun android.location.Location.isMocked(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 31) isMock else isFromMockProvider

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
        val wasNavigating = _ui.value.navigationView
        _ui.update { it.copy(followPosition = !it.followPosition || wasNavigating, navigationView = false) }
        if (_ui.value.followPosition) simulation.value.position?.let { cameraChannel.trySend(CameraCommand.CenterOn(it)) }
    }

    fun toggleNavigationView() {
        val on = !_ui.value.navigationView
        _ui.update { it.copy(navigationView = on, followPosition = true) }
        val sim = simulation.value
        val pos = sim.position ?: return
        lastFixAt = 0L
        cameraChannel.trySend(
            if (on) CameraCommand.Track(pos, NAV_ENTER_MS) else CameraCommand.CenterOn(pos),
        )
    }

    private var lastFixAt = 0L

    /** Dragging the map ends tracking, so the centred marker never shows a false position. */
    fun onUserGesture() {
        if (_ui.value.navigationView) _ui.update { it.copy(navigationView = false) }
    }

    /** Leave the navigation view when a trip ends, however it was stopped. */
    fun onSimulationEnded() {
        if (!_ui.value.navigationView) return
        _ui.update { it.copy(navigationView = false) }
        cameraChannel.trySend(CameraCommand.CenterOn(camera.center))
    }

    /** Called on each simulation tick by the screen. */
    fun onSimulationPosition(position: LatLng) {
        val ui = _ui.value
        if (ui.navigationView) {
            // Glide for as long as the last gap between fixes, so the camera arrives as the next one does.
            val now = android.os.SystemClock.elapsedRealtime()
            val gap = if (lastFixAt == 0L) NAV_ENTER_MS.toLong() else now - lastFixAt
            lastFixAt = now
            cameraChannel.trySend(
                CameraCommand.Track(position, gap.coerceIn(100L, 2000L).toInt()),
            )
            return
        }
        if (ui.followPosition) cameraChannel.trySend(CameraCommand.CenterOn(position))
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
        val wp = Waypoint(id, location, label)
        _ui.update {
            // New stops go before the real location when it is the destination.
            val list = if (it.myLocationRole == MyLocationRole.END) {
                it.waypoints.dropLast(1) + wp + it.waypoints.last()
            } else {
                it.waypoints + wp
            }
            it.copy(waypoints = list)
        }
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
        _ui.update { s ->
            val removingMe = s.waypoints.any { it.id == id && it.isMyLocation }
            s.copy(
                waypoints = s.waypoints.filterNot { it.id == id },
                myLocationRole = if (removingMe) null else s.myLocationRole,
            )
        }
        scheduleRoute()
    }

    fun reverseWaypoints() {
        _ui.update {
            it.copy(
                waypoints = it.waypoints.reversed(),
                myLocationRole = when (it.myLocationRole) {
                    MyLocationRole.START -> MyLocationRole.END
                    MyLocationRole.END -> MyLocationRole.START
                    null -> null
                },
            )
        }
        scheduleRoute()
    }

    fun clearWaypoints() {
        routeJob?.cancel()
        myLocationJob?.cancel()
        _ui.update {
            it.copy(
                waypoints = emptyList(),
                myLocationRole = null,
                fetchingMyLocation = false,
                route = null,
                routeLoading = false,
            )
        }
    }

    /**
     * Use the real location as the starting point or the destination. It can only be one of
     * them: choosing the other role moves it, choosing the same role again removes it.
     */
    fun toggleMyLocation(role: MyLocationRole) {
        if (simulation.value.isActive) return
        val state = _ui.value
        val existing = state.waypoints.firstOrNull { it.isMyLocation }
        if (state.myLocationRole == role && existing != null) {
            removeWaypoint(existing.id)
            return
        }
        if (existing != null) {
            placeMyLocation(existing, role)
            return
        }
        if (state.waypoints.size >= MAX_WAYPOINTS) {
            messages.trySend("Up to $MAX_WAYPOINTS stops are supported")
            return
        }
        myLocationJob?.cancel()
        myLocationJob = viewModelScope.launch {
            _ui.update { it.copy(fetchingMyLocation = true) }
            val location = realLocation()
            _ui.update { it.copy(fetchingMyLocation = false) }
            if (location == null) {
                messages.send("Couldn't get your real location. Is GPS on?")
                return@launch
            }
            // Another tap may have added it meanwhile.
            if (_ui.value.waypoints.any { it.isMyLocation }) return@launch
            placeMyLocation(Waypoint(nextId++, location, "My location", isMyLocation = true), role)
        }
    }

    private fun placeMyLocation(me: Waypoint, role: MyLocationRole) {
        _ui.update {
            val others = it.waypoints.filterNot { wp -> wp.isMyLocation }
            it.copy(
                waypoints = if (role == MyLocationRole.START) listOf(me) + others else others + me,
                myLocationRole = role,
            )
        }
        scheduleRoute()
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

    fun setLoopMode(mode: LoopMode) = _ui.update { it.copy(loopMode = mode) }

    val routeResolution: StateFlow<RouteResolution> = settingsRepo.settings
        .map { it.routeResolution }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RouteResolution.STANDARD)

    /** The choice used by the next start; also saved for next time. */
    private var pendingResolution: RouteResolution? = null

    fun setRouteResolution(value: RouteResolution) {
        pendingResolution = value
        viewModelScope.launch { settingsRepo.setRouteResolution(value) }
    }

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

    /** Fetch the route again, e.g. after it fell back to straight lines. */
    fun retryRoute() = scheduleRoute()

    /**
     * Runs [block] up to [ROUTE_TRIES] times, waiting a little longer after each failure.
     * Network errors and server hiccups are retried; "no route" answers are not.
     */
    private suspend fun <T> withRetries(block: suspend () -> T): T {
        var attempt = 1
        while (true) {
            _ui.update { it.copy(routeAttempt = attempt) }
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                throw e // the provider answered, but with no usable route
            } catch (e: HttpException) {
                // Client errors (bad key, bad request) won't fix themselves; 429 and 5xx might.
                if (e.code in 400..499 && e.code != 429 || attempt >= ROUTE_TRIES) throw e
                Log.w(TAG, "Route try $attempt failed: HTTP ${e.code} ${e.message}")
                delay(1000L * attempt)
                attempt++
            } catch (e: Exception) {
                Log.w(TAG, "Route try $attempt failed: ${e.javaClass.simpleName}: ${e.message}")
                if (attempt >= ROUTE_TRIES) throw e
                delay(1000L * attempt)
                attempt++
            }
        }
    }

    private suspend fun computeRoute(points: List<LatLng>): RouteResult {
        val state = _ui.value
        val s = settingsRepo.current()
        val routing = container.routing
        var failed = false
        val result = if (!state.followRoads) {
            routing.straight(points)
        } else {
            try {
                if (s.useGoogle) {
                    try {
                        withRetries { routing.google(points, state.travelMode, s.googleApiKey) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        messages.send("Google Routes failed (${e.message}). Using OSRM.")
                        withRetries { routing.osrm(points, state.travelMode) }
                    }
                } else {
                    withRetries { routing.osrm(points, state.travelMode) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
                Log.e(TAG, "Routing failed, using straight lines", e)
                messages.send("Routing failed (${e.message ?: "network error"}). Using straight lines; tap Retry to try again.")
                routing.straight(points)
            }
        }
        _ui.update { it.copy(route = result, routeLoading = false, routeAttempt = 0, routeFailed = failed) }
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
                    SimulationPlan.Route(route.points, _ui.value.speedKmh, _ui.value.loopMode,
                        (pendingResolution ?: routeResolution.value).spacingMeters,
                    ),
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
        private const val ROUTE_TRIES = 3
        private const val NAV_ENTER_MS = 800
    }
}

private const val TAG = "GeoForge/Map"
