package com.github.yohannestz.geoforge.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.yohannestz.geoforge.GeoForgeApp
import com.github.yohannestz.geoforge.data.settings.AppSettings
import com.github.yohannestz.geoforge.data.settings.GoogleMapType
import com.github.yohannestz.geoforge.data.settings.MapProvider
import com.github.yohannestz.geoforge.data.settings.OsmStyle
import com.github.yohannestz.geoforge.data.settings.ThemeMode
import com.github.yohannestz.geoforge.mock.MockLocationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface KeyTest {
    data object Idle : KeyTest
    data object Running : KeyTest
    data object Ok : KeyTest
    data class Failed(val message: String) : KeyTest
}

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as GeoForgeApp).container
    private val repo = container.settings

    val settings: StateFlow<AppSettings?> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _keyTest = MutableStateFlow<KeyTest>(KeyTest.Idle)
    val keyTest: StateFlow<KeyTest> = _keyTest.asStateFlow()

    private val _isMockApp = MutableStateFlow(false)
    val isMockApp: StateFlow<Boolean> = _isMockApp.asStateFlow()

    fun refresh() {
        _isMockApp.value = MockLocationEngine.isSelectedMockApp(getApplication())
    }

    fun setTheme(v: ThemeMode) = launch { repo.setThemeMode(v) }
    fun setProvider(v: MapProvider) = launch { repo.setMapProvider(v) }
    fun setOsmStyle(v: OsmStyle) = launch { repo.setOsmStyle(v) }
    fun setGoogleMapType(v: GoogleMapType) = launch { repo.setGoogleMapType(v) }
    fun setInterval(v: Long) = launch { repo.setUpdateInterval(v) }
    fun setAccuracy(v: Float) = launch { repo.setAccuracy(v) }

    fun saveApiKey(key: String) = launch {
        repo.setGoogleApiKey(key)
        _keyTest.value = KeyTest.Idle
    }

    /** Validates the key by creating a Map Tiles session — the same call the map makes. */
    fun testApiKey(key: String) = launch {
        _keyTest.value = KeyTest.Running
        _keyTest.value = try {
            container.googleTiles.session(key.trim(), GoogleMapType.ROADMAP, dark = false)
            KeyTest.Ok
        } catch (e: Exception) {
            KeyTest.Failed(e.message ?: "Request failed")
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setFloatingWindow(value: Boolean) {
        viewModelScope.launch { repo.setFloatingWindow(value) }
    }
}
