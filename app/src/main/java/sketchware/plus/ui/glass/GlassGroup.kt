package sketchware.plus.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun rememberGlassGroup(mergeRadius: Dp = 24.dp): GlassGroup {
    return remember(mergeRadius) { GlassGroup(mergeRadius) }
}
