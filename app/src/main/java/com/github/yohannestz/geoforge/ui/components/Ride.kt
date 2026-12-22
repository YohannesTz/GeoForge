package com.github.yohannestz.geoforge.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.yohannestz.geoforge.ui.theme.GeoTheme

/** White circular floating map control, like the locate / menu buttons in ride apps. */
@Composable
fun RoundMapButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 48.dp,
    content: (@Composable () -> Unit)? = null,
) {
    val bg by animateColorAsState(
        if (active) MaterialTheme.colors.primary else MaterialTheme.colors.surface, label = "bg",
    )
    val fg = if (active) MaterialTheme.colors.onPrimary else MaterialTheme.colors.onSurface
    Surface(
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        elevation = 6.dp,
        modifier = modifier.size(size).clip(CircleShape).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (content != null) content() else Icon(icon, contentDescription, Modifier.size(22.dp))
        }
    }
}

/** Full-width black (white in dark) call-to-action. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    container: Color = MaterialTheme.colors.primary,
    content: Color = MaterialTheme.colors.onPrimary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            backgroundColor = container,
            contentColor = content,
            disabledBackgroundColor = GeoTheme.colors.fillStrong,
            disabledContentColor = GeoTheme.colors.muted,
        ),
        modifier = modifier.fillMaxWidth().height(56.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.button)
    }
}

/** Selectable pill used for options such as "Follow roads" or "Loop". */
@Composable
fun TogglePill(text: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colors.primary else GeoTheme.colors.fill, label = "pill")
    val fg = if (selected) MaterialTheme.colors.onPrimary else MaterialTheme.colors.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = fg)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.subtitle2, color = fg)
    }
}

/** Segmented control: grey track with a white "selected" pill that slides between options. */
@Composable
fun <T> SegmentedTabs(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(GeoTheme.colors.fill)
            .padding(4.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by animateDpAsState(segment * index, animationSpec = tween(220), label = "pill")
        // One opaque pill, so no shadow or ripple ever shows through a half-transparent tab.
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .shadow(1.dp, RoundedCornerShape(9.dp))
                .background(GeoTheme.colors.tabSelected, RoundedCornerShape(9.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEach { option ->
                val isSelected = option == selected
                val color by animateColorAsState(
                    if (isSelected) MaterialTheme.colors.onSurface else GeoTheme.colors.muted, label = "tabText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) { onSelect(option) },
                ) {
                    Text(
                        label(option),
                        style = MaterialTheme.typography.subtitle2,
                        color = color,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** − value + stepper. */
@Composable
fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        StepButton(Icons.Rounded.Remove, "Slower", onMinus)
        Text(
            value,
            style = MaterialTheme.typography.subtitle1,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(84.dp),
        )
        StepButton(Icons.Rounded.Add, "Faster", onPlus)
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(GeoTheme.colors.fill)
            .clickable(onClick = onClick),
    ) { Icon(icon, description, Modifier.size(20.dp)) }
}

/** Small grey drag handle at the top of the bottom sheet. */
@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(40.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(GeoTheme.colors.fillStrong)
    )
}

@Composable
fun OutlineCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) GeoTheme.colors.fill else MaterialTheme.colors.surface,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colors.primary else GeoTheme.colors.divider,
        ),
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        content = content,
    )
}
