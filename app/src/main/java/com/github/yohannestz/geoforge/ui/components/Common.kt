package com.github.yohannestz.geoforge.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Soft pulsing dot used as a "live" indicator. */
@Composable
fun PulseDot(color: Color, animate: Boolean = true, size: Dp = 12.dp) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (animate) 2.2f else 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "scale",
    )
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = if (animate) 0f else 0.45f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "alpha",
    )
    Box(Modifier.size(size * 2.4f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .scale(scale)
                .clip(CircleShape)
                .background(color.copy(alpha = alpha))
        )
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

/**
 * Opens Developer options. When they are not enabled yet, opens "About phone" instead and
 * tells the user how to unlock them.
 */
fun openDeveloperOptions(context: Context) {
    val enabled = Settings.Global.getInt(
        context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0,
    ) == 1
    val intent = if (enabled) {
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    } else {
        Toast.makeText(context, "Tap “Build number” 7 times to enable Developer options", Toast.LENGTH_LONG).show()
        Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
