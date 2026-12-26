package sketchware.plus.ui.glass

import android.graphics.RenderEffect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntRect

internal interface GlassBackdrop {
    fun ContentDrawScope.drawScopeContent()

    fun createSurface(): Surface

    fun release()

    interface Surface {
        fun DrawScope.draw(bounds: IntRect, effect: RenderEffect)

        fun release()
    }
}

internal fun createGlassBackdrop(graphicsContext: GraphicsContext): GlassBackdrop =
    CapturedGlassBackdrop(graphicsContext)

private class CapturedGlassBackdrop(
    private val graphicsContext: GraphicsContext,
) : GlassBackdrop {
    private val contentLayer = graphicsContext.createGraphicsLayer()

    override fun ContentDrawScope.drawScopeContent() {
        contentLayer.record { this@drawScopeContent.drawContent() }
    }

    override fun createSurface(): GlassBackdrop.Surface = object : GlassBackdrop.Surface {
        private val layer = graphicsContext.createGraphicsLayer()

        override fun DrawScope.draw(bounds: IntRect, effect: RenderEffect) {
            val left = bounds.left.toFloat()
            val top = bounds.top.toFloat()
            layer.record(size = bounds.size) {
                translate(-left, -top) { drawLayer(contentLayer) }
            }
            layer.renderEffect = effect.asComposeRenderEffect()
            translate(left, top) { drawLayer(layer) }
        }

        override fun release() = graphicsContext.releaseGraphicsLayer(layer)
    }

    override fun release() = graphicsContext.releaseGraphicsLayer(contentLayer)
}
