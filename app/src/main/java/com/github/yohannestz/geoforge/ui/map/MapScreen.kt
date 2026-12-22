package com.github.yohannestz.geoforge.ui.map

import com.github.yohannestz.geoforge.data.settings.RouteResolution
import com.github.yohannestz.geoforge.ui.components.SegmentedTabs
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Snackbar
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.CheckCircle
import com.github.yohannestz.geoforge.mock.BackgroundAccess
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.yohannestz.geoforge.data.settings.ThemeMode
import com.github.yohannestz.geoforge.map.MapContent
import com.github.yohannestz.geoforge.map.GeoMap
import com.github.yohannestz.geoforge.mock.LoopMode
import com.github.yohannestz.geoforge.mock.SimulationPlan
import com.github.yohannestz.geoforge.ui.components.PrimaryButton
import com.github.yohannestz.geoforge.ui.components.RoundMapButton
import com.github.yohannestz.geoforge.ui.components.SheetHandle
import com.github.yohannestz.geoforge.ui.components.openDeveloperOptions
import com.github.yohannestz.geoforge.ui.theme.GeoTheme

@Composable
fun MapScreen(onOpenSettings: () -> Unit, dark: Boolean, vm: MapViewModel = viewModel()) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val sim by vm.simulation.collectAsStateWithLifecycle()
    val setup by vm.setup.collectAsStateWithLifecycle()
    val tiles by vm.tiles.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showSetupDialog by rememberSaveable { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(dark) { vm.setDarkTheme(dark) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.refreshSetup() }
    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }
    var askedPermissions by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshSetup()
        if (!askedPermissions && !vm.setup.value.hasLocationPermission) {
            askedPermissions = true
            permissionLauncher.launch(permissions)
        }
    }

    LaunchedEffect(Unit) { vm.messageFlow.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(sim.position) { sim.position?.let(vm::onSimulationPosition) }
    LaunchedEffect(sim.isActive) { if (!sim.isActive) vm.onSimulationEnded() }

    val askedBackground by vm.askedBackground.collectAsStateWithLifecycle()
    var showBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showLoopDialog by rememberSaveable { mutableStateOf(false) }
    val startWithChecks: () -> Unit = {
        when {
            !setup.hasLocationPermission -> permissionLauncher.launch(permissions)
            !setup.isMockApp -> { showSetupDialog = true }
            !askedBackground && (
                !BackgroundAccess.isIgnoringBatteryOptimizations(context) || !BackgroundAccess.canDrawOverlays(context)
                ) -> showBackgroundDialog = true
            else -> vm.start(context)
        }
    }

    val content = remember(ui, sim) {
        val plan = sim.plan
        when {
            sim.isActive && plan is SimulationPlan.Route -> {
                val (ahead, behind) = vm.routePathFor(plan.points).splitAt(sim.traveledMeters)
                // Heading back on a Reverse loop, the part still to drive is the first half.
                val (traveled, remaining) = if (sim.reversing) behind to ahead else ahead to behind
                MapContent(
                    waypoints = listOf(plan.points.first(), plan.points.last()),
                    route = remaining,
                    traveled = traveled,
                    position = sim.position,
                    bearing = sim.bearing,
                    positionAtCameraCenter = ui.navigationView,
                )
            }
            sim.isActive && plan is SimulationPlan.Point -> MapContent(position = sim.position ?: plan.position)
            ui.mode == PlanMode.POINT -> MapContent(point = ui.point)
            else -> MapContent(
                waypoints = ui.waypoints.map { it.location },
                loneIsDestination = ui.myLocationRole == MyLocationRole.END,
                route = ui.route?.points.orEmpty(),
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        GeoMap(
            style = tiles,
            content = content,
            initialCamera = vm.camera,
            cameraCommands = vm.cameraCommands,
            onTap = vm::onMapTap,
            onCameraSaved = vm::saveCamera,
            modifier = Modifier.fillMaxSize(),
            bottomObscuredPx = sheetHeightPx,
            onUserGesture = vm::onUserGesture,
        )

        // Top: menu button + setup banner
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                RoundMapButton(Icons.Rounded.Menu, "Settings", onOpenSettings)
                Spacer(Modifier.weight(1f))
                ThemeSwitcher(themeMode, vm::setThemeMode)
            }
            AnimatedVisibility(visible = !setup.ready) {
                SetupBanner(
                    message = if (!setup.hasLocationPermission) "Location permission is needed" else "Set GeoForge as your mock location app",
                    action = if (!setup.hasLocationPermission) "Allow" else "Set up",
                    onAction = {
                        if (!setup.hasLocationPermission) {
                            permissionLauncher.launch(permissions)
                        } else {
                            showSetupDialog = true
                        }
                    },
                )
            }
        }

        // Bottom: map controls, snackbar, sheet
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding()) {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(12.dp),
                    backgroundColor = MaterialTheme.colors.primary,
                    contentColor = MaterialTheme.colors.onPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    val attribution = tiles?.attribution.orEmpty()
                    if (attribution.isNotEmpty()) {
                        Text(
                            attribution,
                            style = MaterialTheme.typography.caption.copy(fontSize = 10.sp),
                            color = MaterialTheme.colors.onSurface.copy(alpha = 0.75f),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colors.surface.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.End) {
                    AnimatedVisibility(visible = sim.isActive && sim.plan is SimulationPlan.Route) {
                        RoundMapButton(
                            Icons.Rounded.CenterFocusStrong,
                            if (ui.navigationView) "Stop tracking" else "Track position",
                            vm::toggleNavigationView,
                            active = ui.navigationView,
                        )
                    }
                    AnimatedVisibility(visible = sim.isActive) {
                        RoundMapButton(
                            Icons.Rounded.Navigation,
                            if (ui.followPosition) "Stop following" else "Follow position",
                            vm::toggleFollow,
                            active = ui.followPosition && !ui.navigationView,
                        )
                    }
                    RoundMapButton(Icons.Rounded.MyLocation, "My location", { vm.centerOnUser() }) {
                        if (ui.locating) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colors.onSurface)
                        } else {
                            Icon(Icons.Rounded.MyLocation, "My location", Modifier.size(22.dp))
                        }
                    }
                }
            }

            val maxSheet = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colors.surface,
                elevation = 16.dp,
                modifier = Modifier.fillMaxWidth().onSizeChanged { sheetHeightPx = it.height },
            ) {
                Column(Modifier.navigationBarsPadding()) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { SheetHandle() }
                    Column(
                        Modifier
                            .heightIn(max = maxSheet)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
                    ) {
                        AnimatedContent(
                            targetState = sim.isActive,
                            transitionSpec = {
                                (fadeIn() + slideInVertically { it / 6 }) togetherWith (fadeOut() + slideOutVertically { it / 6 })
                            },
                            label = "sheet",
                        ) { active ->
                            if (active) {
                                RunningPanel(
                                    sim = sim,
                                    onSpeed = vm::setSpeed,
                                    onPause = vm::togglePause,
                                    onStop = { vm.stop(context) },
                                )
                            } else {
                                PlannerPanel(
                                    ui = ui,
                                    onModeChange = vm::setMode,
                                    onQueryChange = vm::onQueryChange,
                                    onSelectPlace = vm::selectPlace,
                                    onClearPoint = vm::clearPoint,
                                    onRemoveWaypoint = vm::removeWaypoint,
                                    onReverse = vm::reverseWaypoints,
                                    onClearWaypoints = vm::clearWaypoints,
                                    onTravelMode = vm::setTravelMode,
                                    onSpeed = vm::setSpeed,
                                    onFollowRoads = vm::setFollowRoads,
                                    onMyLocation = vm::toggleMyLocation,
                                    onRetryRoute = vm::retryRoute,
                                    onStart = {
                                        if (ui.mode == PlanMode.ROUTE) showLoopDialog = true else startWithChecks()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLoopDialog) {
        val resolution by vm.routeResolution.collectAsStateWithLifecycle()
        LoopModeDialog(
            initial = ui.loopMode,
            initialResolution = resolution,
            onPlay = { mode, res ->
                showLoopDialog = false
                vm.setLoopMode(mode)
                vm.setRouteResolution(res)
                startWithChecks()
            },
            onDismiss = { showLoopDialog = false },
        )
    }

    if (showBackgroundDialog) {
        BackgroundDialog(
            onDone = {
                showBackgroundDialog = false
                vm.markAskedBackground()
                vm.start(context)
            },
        )
    }

    if (showSetupDialog) {
        MockSetupDialog(
            onOpen = {
                showSetupDialog = false
                openDeveloperOptions(context)
            },
            onDismiss = { showSetupDialog = false },
        )
    }
}

/**
 * One-time prompt before the first simulation: battery optimization exemption (keeps mocking
 * alive in the background) and "Display over other apps" (floating progress window).
 */
@Composable
private fun BackgroundDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    var unrestricted by remember { mutableStateOf(BackgroundAccess.isIgnoringBatteryOptimizations(context)) }
    var canOverlay by remember { mutableStateOf(BackgroundAccess.canDrawOverlays(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        unrestricted = BackgroundAccess.isIgnoringBatteryOptimizations(context)
        canOverlay = BackgroundAccess.canDrawOverlays(context)
    }
    AlertDialog(
        onDismissRequest = onDone,
        shape = RoundedCornerShape(24.dp),
        backgroundColor = MaterialTheme.colors.surface,
        title = { Text("Keep forging in the background", style = MaterialTheme.typography.h6) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Testing a tracking app means GeoForge has to keep running while you use other apps.",
                    style = MaterialTheme.typography.body2,
                )
                PermissionRow(
                    title = "Run in the background",
                    subtitle = "Turns off battery optimization for GeoForge",
                    granted = unrestricted,
                    onClick = { BackgroundAccess.requestIgnoreBatteryOptimizations(context) },
                )
                PermissionRow(
                    title = "Floating progress window",
                    subtitle = "Display over other apps",
                    granted = canOverlay,
                    onClick = { BackgroundAccess.requestOverlay(context) },
                )
            }
        },
        buttons = {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                PrimaryButton("Start", onDone, icon = Icons.Rounded.PlayArrow)
            }
        },
    )
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GeoTheme.colors.fill)
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.subtitle2)
            Text(subtitle, style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
        }
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, "Allowed", tint = GeoTheme.colors.accent)
        } else {
            Text("Allow", style = MaterialTheme.typography.button, color = MaterialTheme.colors.onSurface)
        }
    }
}

/** Top-right theme control: round button showing the current mode, menu to pick another. */
@Composable
private fun ThemeSwitcher(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundMapButton(current.icon(), "Theme: ${current.label()}", { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(MaterialTheme.colors.surface),
        ) {
            ThemeMode.entries.forEach { mode ->
                DropdownMenuItem(onClick = { onSelect(mode); open = false }) {
                    Icon(mode.icon(), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(mode.label(), style = MaterialTheme.typography.subtitle2, modifier = Modifier.width(96.dp))
                    if (mode == current) {
                        Icon(Icons.Rounded.Check, "Selected", Modifier.size(18.dp), tint = GeoTheme.colors.accent)
                    } else {
                        Spacer(Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun ThemeMode.icon() = when (this) {
    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
    ThemeMode.LIGHT -> Icons.Rounded.LightMode
    ThemeMode.DARK -> Icons.Rounded.DarkMode
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

@Composable
private fun SetupBanner(message: String, action: String, onAction: () -> Unit) {
    Surface(
        color = MaterialTheme.colors.surface,
        shape = RoundedCornerShape(16.dp),
        elevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, null, tint = GeoTheme.colors.destination)
            Spacer(Modifier.width(12.dp))
            Text(message, style = MaterialTheme.typography.subtitle2, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction) {
                Text(action, style = MaterialTheme.typography.button, color = MaterialTheme.colors.onSurface)
            }
        }
    }
}

@Composable
fun MockSetupDialog(onOpen: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Enable mock locations", style = MaterialTheme.typography.h6) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Android only accepts fake locations from the app chosen in Developer options.", style = MaterialTheme.typography.body2)
                Step(1, "Settings → About phone → tap Build number 7 times.")
                Step(2, "Developer options → Select mock location app.")
                Step(3, "Choose GeoForge, then come back.")
                Spacer(Modifier.height(4.dp))
                PrimaryButton("Open Developer options", onOpen)
            }
        },
        buttons = {
            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                TextButton(onClick = onDismiss) {
                    Text("Later", color = GeoTheme.colors.muted)
                }
            }
        },
    )
}

@Composable
private fun Step(n: Int, text: String) {
    Row {
        Text("$n", style = MaterialTheme.typography.subtitle2, color = GeoTheme.colors.accent, modifier = Modifier.width(20.dp))
        Text(text, style = MaterialTheme.typography.body2)
    }
}

/** Asked on "Start route": what to do at the destination, and how dense the fixes are. */
@Composable
private fun LoopModeDialog(
    initial: LoopMode,
    initialResolution: RouteResolution,
    onPlay: (LoopMode, RouteResolution) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    var resolution by rememberSaveable { mutableStateOf(initialResolution) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        backgroundColor = MaterialTheme.colors.surface,
        title = { Text("Start route", style = MaterialTheme.typography.h6) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("At the destination", style = MaterialTheme.typography.subtitle1, color = MaterialTheme.colors.onSurface)
                LoopMode.entries.forEach { mode ->
                    TravelOption(
                        icon = when (mode) {
                            LoopMode.STOP -> Icons.Rounded.Flag
                            LoopMode.REVERSE -> Icons.Rounded.SwapHoriz
                            LoopMode.RESTART -> Icons.Rounded.Replay
                        },
                        title = mode.label,
                        subtitle = when (mode) {
                            LoopMode.STOP -> "Stay at the destination"
                            LoopMode.REVERSE -> "Drive back to the start, and repeat"
                            LoopMode.RESTART -> "Jump back to the start, and repeat"
                        },
                        trailing = null,
                        selected = selected == mode,
                        onClick = { selected = mode },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Resolution", style = MaterialTheme.typography.subtitle1, color = MaterialTheme.colors.onSurface)
                SegmentedTabs(
                    options = RouteResolution.entries,
                    selected = resolution,
                    label = { it.label },
                    onSelect = { resolution = it },
                )
                Text(resolution.hint, style = MaterialTheme.typography.caption, color = GeoTheme.colors.muted)
            }
        },
        buttons = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                PrimaryButton(
                    "Cancel",
                    onDismiss,
                    modifier = Modifier.weight(1f),
                    container = GeoTheme.colors.fill,
                    content = MaterialTheme.colors.onSurface,
                )
                PrimaryButton("Start", { onPlay(selected, resolution) }, modifier = Modifier.weight(1f), icon = Icons.Rounded.PlayArrow)
            }
        },
    )
}
