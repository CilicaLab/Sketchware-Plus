package sketchware.plus.ui.glass

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import sketchware.plus.utility.theme.ThemeManager

/**
 * Adaptive Glass Scope wrapper that checks user preference and system API level.
 *
 * If Material Glass is enabled and supported (API 33+), it renders full Rahkeen AGSL refraction shaders.
 * Otherwise, it gracefully falls back to a standard Compose container.
 */
@Composable
fun SketchwareGlassScope(
    modifier: Modifier = Modifier,
    appearance: GlassAppearance = GlassAppearance(),
    content: @Composable GlassScope.() -> Unit
) {
    val context = LocalContext.current
    val isGlassEnabled = remember(context) { ThemeManager.isMaterialGlassEnabled(context) }
    val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    if (isGlassEnabled && isSupported) {
        GlassScope(
            modifier = modifier,
            appearance = appearance,
            content = content
        )
    } else {
        Box(modifier = modifier)
    }
}
