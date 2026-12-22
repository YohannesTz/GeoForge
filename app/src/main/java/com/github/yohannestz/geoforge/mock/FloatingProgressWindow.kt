package com.github.yohannestz.geoforge.mock

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.github.yohannestz.geoforge.MainActivity
import com.github.yohannestz.geoforge.core.Format
import com.github.yohannestz.geoforge.data.settings.ThemeMode
import com.github.yohannestz.geoforge.ui.components.PulseDot
import com.github.yohannestz.geoforge.ui.theme.GeoForgeTheme
import com.github.yohannestz.geoforge.ui.theme.GeoTheme
import kotlin.math.roundToInt

/**
 * A small draggable card drawn over other apps ("Display over other apps") that shows the
 * running simulation, so progress is visible while testing a location-tracking app.
 */
class FloatingProgressWindow(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onStop: () -> Unit,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var themeMode: ThemeMode = ThemeMode.SYSTEM

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        val d = context.resources.displayMetrics.density
        x = (12 * d).toInt()
        y = (120 * d).toInt()
    }

    val isShowing: Boolean get() = view != null

    fun show(themeMode: ThemeMode) {
        this.themeMode = themeMode
        if (view != null || !BackgroundAccess.canDrawOverlays(context)) return
        val owner = OverlayOwner().also { it.start() }
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { Card() }
        }
        try {
            windowManager.addView(composeView, params)
            view = composeView
            this.owner = owner
        } catch (_: Exception) {
            owner.stop()
        }
    }

    fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        owner?.stop()
        view = null
        owner = null
    }

    private fun moveBy(dx: Float, dy: Float) {
        val v = view ?: return
        params.x = (params.x + dx).roundToInt().coerceAtLeast(0)
        params.y = (params.y + dy).roundToInt().coerceAtLeast(0)
        runCatching { windowManager.updateViewLayout(v, params) }
    }

    private fun openApp() {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    @Composable
    private fun Card() {
        val dark = when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        GeoForgeTheme(darkTheme = dark) {
            val state by SimulationController.state.collectAsState()
            val route = state.plan is SimulationPlan.Route
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colors.surface,
                elevation = 10.dp,
                modifier = Modifier
                    .width(232.dp)
                    .padding(6.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            moveBy(drag.x, drag.y)
                        }
                    }
                    .clickable { openApp() },
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val live = state.status == SimStatus.RUNNING || state.status == SimStatus.STARTING
                        PulseDot(if (live) GeoTheme.colors.accent else GeoTheme.colors.muted, animate = live, size = 8.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (state.status) {
                                SimStatus.PAUSED -> "PAUSED"
                                SimStatus.ARRIVED -> "ARRIVED"
                                else -> "GEOFORGE · LIVE"
                            },
                            style = MaterialTheme.typography.overline,
                            color = GeoTheme.colors.muted,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            !route -> (state.plan as? SimulationPlan.Point)?.label ?: state.position?.format(5) ?: "Teleported"
                            state.status == SimStatus.ARRIVED -> "You've arrived"
                            else -> "${Format.distance(state.remainingMeters)} left"
                        },
                        style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (route) {
                        val etaSeconds = if (state.speedKmh > 0f) state.remainingMeters / (state.speedKmh / 3.6) else 0.0
                        Text(
                            "${state.speedKmh.roundToInt()} km/h · ${Format.duration(etaSeconds)}",
                            style = MaterialTheme.typography.caption,
                            color = GeoTheme.colors.muted,
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = state.progress,
                            color = GeoTheme.colors.accent,
                            backgroundColor = GeoTheme.colors.fill,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (route && state.status != SimStatus.ARRIVED) {
                            MiniButton(
                                if (state.status == SimStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                if (state.status == SimStatus.PAUSED) "Resume" else "Pause",
                                GeoTheme.colors.fill,
                                MaterialTheme.colors.onSurface,
                                onTogglePause,
                            )
                        }
                        MiniButton(Icons.Rounded.Close, "Stop", MaterialTheme.colors.error, Color.White, onStop)
                    }
                }
            }
        }
    }

    @Composable
    private fun MiniButton(icon: ImageVector, label: String, bg: Color, fg: Color, onClick: () -> Unit) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        ) { Icon(icon, label, Modifier.size(20.dp), tint = fg) }
    }

    /** Minimal lifecycle + saved-state owner so Compose can run outside an Activity. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        fun start() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
