package com.github.yohannestz.geoforge.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.yohannestz.geoforge.BuildConfig
import com.github.yohannestz.geoforge.data.settings.AppSettings
import com.github.yohannestz.geoforge.data.settings.GoogleMapType
import com.github.yohannestz.geoforge.data.settings.MapProvider
import com.github.yohannestz.geoforge.data.settings.OsmStyle
import com.github.yohannestz.geoforge.data.settings.ThemeMode
import com.github.yohannestz.geoforge.ui.components.PrimaryButton
import com.github.yohannestz.geoforge.ui.components.SegmentedTabs
import com.github.yohannestz.geoforge.ui.components.openDeveloperOptions
import com.github.yohannestz.geoforge.ui.theme.GeoTheme
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val keyTest by vm.keyTest.collectAsStateWithLifecycle()
    val isMockApp by vm.isMockApp.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    Surface(color = MaterialTheme.colors.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        ) {
            Box(Modifier.padding(start = 8.dp, top = 8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            }
            Text("Settings", style = MaterialTheme.typography.h4, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 20.dp))
            val s = settings ?: return@Column
            Column(verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                AppearanceSection(s, vm)
                MapSection(s, keyTest, vm)
                SimulationSection(s, vm)
                MockSection(isMockApp)
                AboutSection()
            }
        }
    }
}

@Composable
private fun AppearanceSection(s: AppSettings, vm: SettingsViewModel) {
    Section("Appearance") {
        Padded {
            Label("Theme")
            SegmentedTabs(
                options = ThemeMode.entries,
                selected = s.themeMode,
                label = {
                    when (it) {
                        ThemeMode.SYSTEM -> "System"
                        ThemeMode.LIGHT -> "Light"
                        ThemeMode.DARK -> "Dark"
                    }
                },
                onSelect = vm::setTheme,
            )
        }
    }
}

@Composable
private fun MapSection(s: AppSettings, keyTest: KeyTest, vm: SettingsViewModel) {
    Section("Map provider") {
        RadioItem(
            title = "OpenStreetMap",
            subtitle = "Free. Routing by OSRM, search by Nominatim",
            selected = s.mapProvider == MapProvider.OSM,
            onClick = { vm.setProvider(MapProvider.OSM) },
        )
        Divider(color = GeoTheme.colors.divider, startIndent = 56.dp)
        RadioItem(
            title = "Google Maps",
            subtitle = "Your own API key for tiles, routing and search",
            selected = s.mapProvider == MapProvider.GOOGLE,
            onClick = { vm.setProvider(MapProvider.GOOGLE) },
        )

        AnimatedVisibility(visible = s.mapProvider == MapProvider.OSM) {
            Padded {
                Label("Map style")
                SegmentedTabs(OsmStyle.entries, s.osmStyle, { it.label }, vm::setOsmStyle)
            }
        }
        AnimatedVisibility(visible = s.mapProvider == MapProvider.GOOGLE) {
            GoogleKeyEditor(s, keyTest, vm)
        }
    }
}

@Composable
private fun GoogleKeyEditor(s: AppSettings, keyTest: KeyTest, vm: SettingsViewModel) {
    var key by rememberSaveable(s.googleApiKey) { mutableStateOf(s.googleApiKey) }
    var visible by rememberSaveable { mutableStateOf(false) }
    val dirty = key.trim() != s.googleApiKey

    Padded {
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Google Maps API key") },
            leadingIcon = { Icon(Icons.Rounded.Key, null) },
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        if (visible) "Hide key" else "Show key",
                    )
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            textStyle = MaterialTheme.typography.body1.copy(fontFamily = FontFamily.Monospace),
            colors = TextFieldDefaults.outlinedTextFieldColors(
                focusedBorderColor = MaterialTheme.colors.onSurface,
                focusedLabelColor = MaterialTheme.colors.onSurface,
                cursorColor = MaterialTheme.colors.onSurface,
                leadingIconColor = GeoTheme.colors.muted,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Save", { vm.saveApiKey(key) }, enabled = dirty, modifier = Modifier.weight(1f))
            PrimaryButton(
                "Test key",
                { vm.testApiKey(key) },
                enabled = key.isNotBlank() && keyTest != KeyTest.Running,
                container = GeoTheme.colors.fill,
                content = MaterialTheme.colors.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        when (keyTest) {
            KeyTest.Running -> StatusLine(null, "Checking key…") {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colors.onSurface)
            }
            KeyTest.Ok -> StatusLine(GeoTheme.colors.accent, "Key works with Map Tiles API") {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = GeoTheme.colors.accent)
            }
            is KeyTest.Failed -> StatusLine(MaterialTheme.colors.error, keyTest.message) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(18.dp), tint = MaterialTheme.colors.error)
            }
            KeyTest.Idle -> Unit
        }
        Text(
            "Enable Map Tiles API, Routes API and Geocoding API for this key. It's stored only on this device." +
                if (s.googleApiKey.isBlank()) " Until a key is saved, OpenStreetMap is used." else "",
            style = MaterialTheme.typography.caption,
            color = GeoTheme.colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
        Label("Map type")
        SegmentedTabs(GoogleMapType.entries, s.googleMapType, { it.label }, vm::setGoogleMapType)
    }
}

@Composable
private fun StatusLine(color: androidx.compose.ui.graphics.Color?, text: String, icon: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.body2, color = color ?: MaterialTheme.colors.onSurface)
    }
}

@Composable
private fun SimulationSection(s: AppSettings, vm: SettingsViewModel) {
    Section("Simulation") {
        Padded {
            Label("Update interval")
            SegmentedTabs(
                listOf(500L, 1000L, 2000L),
                s.updateIntervalMs,
                { if (it < 1000) "$it ms" else "${it / 1000} s" },
                vm::setInterval,
            )
            Spacer(Modifier.height(16.dp))
            var accuracy by rememberSaveable(s.accuracyMeters) { mutableStateOf(s.accuracyMeters) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reported accuracy", style = MaterialTheme.typography.subtitle1, modifier = Modifier.weight(1f))
                Text("${accuracy.roundToInt()} m", style = MaterialTheme.typography.subtitle1)
            }
            Slider(
                value = accuracy,
                onValueChange = { accuracy = it.roundToInt().toFloat() },
                onValueChangeFinished = { vm.setAccuracy(accuracy) },
                valueRange = 1f..50f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colors.onSurface,
                    activeTrackColor = MaterialTheme.colors.onSurface,
                    inactiveTrackColor = GeoTheme.colors.fillStrong,
                ),
            )
        }
    }
}

@Composable
private fun MockSection(isMockApp: Boolean) {
    val context = LocalContext.current
    Section("Mock location") {
        NavRow(
            title = if (isMockApp) "GeoForge is the mock location app" else "Not selected as mock location app",
            subtitle = "Developer options → Select mock location app",
            onClick = { openDeveloperOptions(context) },
            leading = {
                Icon(
                    if (isMockApp) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    null,
                    tint = if (isMockApp) GeoTheme.colors.accent else MaterialTheme.colors.error,
                )
            },
        )
    }
}

@Composable
private fun AboutSection() {
    val context = LocalContext.current
    Section("About") {
        NavRow(
            title = "GeoForge ${BuildConfig.VERSION_NAME}",
            subtitle = "Source on GitHub",
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/yohannesTz/Geoforge")))
            },
        )
    }
}

// region building blocks

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.overline,
            color = GeoTheme.colors.muted,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colors.surface,
            elevation = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) { content() }
        }
    }
}

@Composable
private fun Padded(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { content() }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.subtitle2,
        color = GeoTheme.colors.muted,
        modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
    )
}

@Composable
private fun RadioItem(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colors.onSurface),
            modifier = Modifier.padding(12.dp),
        )
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.subtitle1)
            Text(subtitle, style = MaterialTheme.typography.body2, color = GeoTheme.colors.muted)
        }
    }
}

@Composable
private fun NavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (leading != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(GeoTheme.colors.fill),
                contentAlignment = Alignment.Center,
            ) { leading() }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.subtitle1)
            Text(subtitle, style = MaterialTheme.typography.body2, color = GeoTheme.colors.muted)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = GeoTheme.colors.muted)
    }
}

// endregion
