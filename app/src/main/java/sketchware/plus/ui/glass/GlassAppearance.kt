package sketchware.plus.ui.glass

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

/**
 * The appearance knobs worth tuning by hand: how wide the beveled edge is, how
 * far the glass is extruded off the background, how hard that bevel bends
 * the light passing through it, how far the color channels split apart
 * (chromatic aberration, in px at full refraction), and how much the backdrop
 * is blurred before it's refracted (0 = sharp). Set on a [GlassScope], or per
 * glass element to override it.
 */
data class GlassAppearance(
    val bevelWidth: Dp = 20.dp,
    val extrusion: Dp = 6.dp,
    val strength: Float = 100f,
    val aberration: Float = 32f,
    val blurRadius: Dp = 3.dp,
)

/**
 * Glass heights and the bevel and extrusion tuned by eye for them: the split
 * button's ExtraSmall, Small and Medium, and the 96dp media controls. All
 * about a fifth of the height in bevel.
 */
private val SizedAnchors = listOf(
    Triple(32.dp, 6.dp, 2.5.dp),
    Triple(40.dp, 8.dp, 3.dp),
    Triple(56.dp, 12.dp, 4.dp),
    Triple(96.dp, 20.dp, 6.dp),
)

/**
 * This appearance with the bevel and extrusion for glass [height] tall, so
 * every component's edge takes the same share of it: a bevel tuned for a
 * 96dp button eats most of a 56dp one, and one tuned for 56dp looks flat on
 * 96dp. Interpolates between [SizedAnchors], exactly matching them, and
 * carries the 56–96dp slope on past either end (clamped at the smallest).
 *
 * For a group of pieces that merge (and so share one appearance), pass the
 * smallest piece's height.
 */
fun GlassAppearance.sizedFor(height: Dp): GlassAppearance {
    val anchors = SizedAnchors
    val (lo, hi) = when {
        height <= anchors.first().first -> return copy(bevelWidth = anchors.first().second, extrusion = anchors.first().third)
        height >= anchors.last().first -> anchors[anchors.size - 2] to anchors.last()
        else -> anchors.zipWithNext().first { (a, b) -> height <= b.first }
    }
    val t = (height - lo.first) / (hi.first - lo.first)
    return copy(
        bevelWidth = lerp(lo.second, hi.second, t),
        extrusion = lerp(lo.third, hi.third, t),
    )
}
