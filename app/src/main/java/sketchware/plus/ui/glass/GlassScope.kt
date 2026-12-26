package sketchware.plus.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

val LocalGlassScope = compositionLocalOf<GlassScopeState?> { null }

@Stable
class GlassScopeState {
    val registeredElements = mutableStateListOf<GlassElement>()

    fun registerElement(element: GlassElement) {
        registeredElements.add(element)
    }

    fun unregisterElement(element: GlassElement) {
        registeredElements.remove(element)
    }
}

@Composable
fun GlassScope(
    modifier: Modifier = Modifier,
    refractionStrength: Float = 15f,
    glassColor: Color = Color.White.copy(alpha = 0.25f),
    content: @Composable GlassScopeState.() -> Unit
) {
    val scopeState = remember { GlassScopeState() }

    CompositionLocalProvider(LocalGlassScope provides scopeState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeShader = remember { RuntimeShader(GlassShaders.REFRACTION_SHADER) }

            Box(
                modifier = modifier.graphicsLayer {
                    if (scopeState.registeredElements.isNotEmpty()) {
                        val elements = scopeState.registeredElements
                        val rectCount = elements.size.coerceAtMost(16)

                        val rectsArray = FloatArray(rectCount * 4)
                        val radiiArray = FloatArray(rectCount)

                        for (i in 0 until rectCount) {
                            val bounds = elements[i].bounds
                            rectsArray[i * 4] = bounds.left
                            rectsArray[i * 4 + 1] = bounds.top
                            rectsArray[i * 4 + 2] = bounds.width
                            rectsArray[i * 4 + 3] = bounds.height
                            radiiArray[i] = elements[i].cornerRadius
                        }

                        runtimeShader.setFloatUniform("resolution", size.width, size.height)
                        runtimeShader.setFloatUniform("refractionStrength", refractionStrength)
                        runtimeShader.setFloatUniform("bevelWidth", 8.0f)
                        runtimeShader.setFloatUniform(
                            "glassColor",
                            glassColor.red,
                            glassColor.green,
                            glassColor.blue,
                            glassColor.alpha
                        )
                        runtimeShader.setFloatUniform("rects", rectsArray)
                        runtimeShader.setFloatUniform("cornerRadii", radiiArray)
                        runtimeShader.setIntUniform("rectCount", rectCount)

                        renderEffect = RenderEffect
                            .createRuntimeShaderEffect(runtimeShader, "backdrop")
                            .asComposeRenderEffect()
                    }
                }
            ) {
                scopeState.content()
            }
        } else {
            Box(modifier = modifier) {
                scopeState.content()
            }
        }
    }
}
