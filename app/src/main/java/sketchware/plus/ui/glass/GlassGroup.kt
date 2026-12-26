package sketchware.plus.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class GlassElement(
    val bounds: Rect,
    val cornerRadius: Float,
    val group: GlassGroup? = null
)

class GlassGroup(
    val mergeRadius: Dp = 24.dp
) {
    private val elements = mutableListOf<GlassElement>()

    fun register(element: GlassElement) {
        elements.add(element)
    }

    fun unregister(element: GlassElement) {
        elements.remove(element)
    }

    fun getElements(): List<GlassElement> = elements.toList()
}

@Composable
fun rememberGlassGroup(mergeRadius: Dp = 24.dp): GlassGroup {
    return remember(mergeRadius) { GlassGroup(mergeRadius) }
}
