package sketchware.plus.ui.glass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import sketchware.plus.ui.glass.GlassAppearance
import sketchware.plus.ui.glass.GlassCorners
import sketchware.plus.ui.glass.GlassGroup
import sketchware.plus.ui.glass.GlassScope

enum class GlassIconButtonWidth { Narrow, Default, Wide }

fun GlassButtonSize.iconButtonWidth(width: GlassIconButtonWidth): Dp = when (width) {
    GlassIconButtonWidth.Default -> height
    GlassIconButtonWidth.Narrow -> when (this) {
        GlassButtonSize.ExtraSmall -> 28.dp
        GlassButtonSize.Small -> 32.dp
        GlassButtonSize.Medium -> 48.dp
        GlassButtonSize.Large -> 64.dp
        GlassButtonSize.ExtraLarge -> 104.dp
    }
    GlassIconButtonWidth.Wide -> when (this) {
        GlassButtonSize.ExtraSmall -> 40.dp
        GlassButtonSize.Small -> 52.dp
        GlassButtonSize.Medium -> 72.dp
        GlassButtonSize.Large -> 128.dp
        GlassButtonSize.ExtraLarge -> 184.dp
    }
}

val GlassButtonSize.iconButtonIconSize: Dp
    get() = when (this) {
        GlassButtonSize.ExtraSmall -> 20.dp
        GlassButtonSize.Small -> 24.dp
        GlassButtonSize.Medium -> 24.dp
        GlassButtonSize.Large -> 32.dp
        GlassButtonSize.ExtraLarge -> 40.dp
    }

@Composable
fun GlassScope.GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: GlassButtonSize = GlassButtonSize.Medium,
    width: GlassIconButtonWidth = GlassIconButtonWidth.Default,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    group: GlassGroup? = null,
    tintAlpha: Float = GlassSplitButtonDefaults.TintAlpha,
    appearance: GlassAppearance = GlassSplitButtonDefaults.appearance(size),
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, GlassSplitButtonDefaults.slowSpatialSpec())
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = GlassSplitButtonDefaults.fastSpatialSpec(),
    )

    val scale = PressShape.scale(press.value)
    val corner = lerp(size.height / 2, PressShape.corner(size.height), squish) / scale

    Box(
        modifier = modifier
            .size(DpSize(size.iconButtonWidth(width), size.height))
            .glass(
                corners = GlassCorners(corner),
                tint = containerColor.withTint(tintAlpha),
                scale = scale,
                appearance = appearance,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                modifier = Modifier
                    .size(size.iconButtonIconSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
