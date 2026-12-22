package com.github.yohannestz.geoforge.mock

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether any GeoForge activity is visible (process-wide), for the floating window. */
object AppVisibility {
    private val _inForeground = MutableStateFlow(true)
    val inForeground: StateFlow<Boolean> = _inForeground.asStateFlow()

    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { _inForeground.value = true }
            override fun onStop(owner: LifecycleOwner) { _inForeground.value = false }
        })
    }
}
