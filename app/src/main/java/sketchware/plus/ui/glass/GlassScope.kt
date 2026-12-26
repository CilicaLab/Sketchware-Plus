package sketchware.plus.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Stable
sealed interface GlassScope {
    fun Modifier.glass(
        corners: GlassCorners,
        tint: Color = Color.Transparent,
        group: GlassGroup? = null,
        scale: Float = 1f,
        appearance: GlassAppearance? = null,
        mergeRadius: Dp = 0.dp,
    ): Modifier

    fun Modifier.glass(
        cornerRadius: Dp,
        tint: Color = Color.Transparent,
        group: GlassGroup? = null,
        scale: Float = 1f,
        appearance: GlassAppearance? = null,
        mergeRadius: Dp = 0.dp,
    ): Modifier = glass(GlassCorners(cornerRadius), tint, group, scale, appearance, mergeRadius)
}

@Stable
class GlassGroup(mergeRadius: Dp = 24.dp) {
    var mergeRadius: Dp by mutableStateOf(mergeRadius)
}

@Composable
fun GlassScope(
    modifier: Modifier = Modifier,
    appearance: GlassAppearance = GlassAppearance(),
    content: @Composable GlassScope.() -> Unit,
) {
    val scope = remember { GlassScopeImpl() }
    Box(modifier = modifier.then(GlassScopeElement(scope, appearance))) {
        scope.content()
    }
}

internal class GlassScopeImpl : GlassScope {
    internal val elements = mutableListOf<GlassElementNode>()
    internal var root: GlassScopeNode? = null

    internal fun register(element: GlassElementNode) {
        if (element !in elements) elements += element
        invalidate()
    }

    internal fun unregister(element: GlassElementNode) {
        if (elements.remove(element)) invalidate()
    }

    internal fun invalidate() {
        root?.takeIf { it.isAttached }?.invalidateDraw()
    }

    override fun Modifier.glass(
        corners: GlassCorners,
        tint: Color,
        group: GlassGroup?,
        scale: Float,
        appearance: GlassAppearance?,
        mergeRadius: Dp,
    ): Modifier =
        this then GlassElement(this@GlassScopeImpl, corners, tint, group, scale, appearance, mergeRadius)
}
