package sketchware.plus.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.glass(
    cornerRadius: Dp = 16.dp,
    group: GlassGroup? = null
): Modifier {
    val glassScope = LocalGlassScope.current
    val density = LocalDensity.current
    var element by remember { mutableStateOf<GlassElement?>(null) }

    return this
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            val radiusPx = with(density) { cornerRadius.toPx() }
            val newElement = GlassElement(bounds, radiusPx, group)

            element?.let {
                glassScope?.unregisterElement(it)
                group?.unregister(it)
            }
            element = newElement
            glassScope?.registerElement(newElement)
            group?.register(newElement)
        }
        .background(
            color = Color.White.copy(alpha = 0.15f),
            shape = RoundedCornerShape(cornerRadius)
        )
        .border(
            width = 1.dp,
            color = Color.White.copy(alpha = 0.35f),
            shape = RoundedCornerShape(cornerRadius)
        )
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    group: GlassGroup? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .glass(cornerRadius = size / 2, group = group)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun GlassSplitButton(
    label: String,
    onClick: () -> Unit,
    onToggleClick: () -> Unit,
    toggleIcon: ImageVector,
    modifier: Modifier = Modifier,
    group: GlassGroup? = null
) {
    Row(
        modifier = modifier
            .glass(cornerRadius = 24.dp, group = group)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickable { onClick() }
        )
        IconButton(onClick = onToggleClick, modifier = Modifier.size(24.dp)) {
            Icon(
                imageVector = toggleIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun GlassHorizontalFloatingToolbar(
    actions: List<Pair<ImageVector, () -> Unit>>,
    modifier: Modifier = Modifier,
    group: GlassGroup? = null
) {
    Row(
        modifier = modifier
            .glass(cornerRadius = 28.dp, group = group)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        actions.forEach { (icon, action) ->
            IconButton(onClick = action) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
