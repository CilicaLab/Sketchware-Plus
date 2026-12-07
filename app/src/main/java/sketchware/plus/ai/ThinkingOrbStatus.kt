package sketchware.plus.ai

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.*

enum class OrbState {
    WORKING, SEARCHING, WEAVING, THINKING, BUILDING, ERROR, SUCCESS,
    ANALYZING, SYNTHESIZING, PATCHING
}

object ThinkingOrbHelper {
    @JvmStatic
    fun setStatusContent(view: ComposeView, state: OrbState, statusText: String?) {
        view.setContent {
            ThinkingOrbStatus(state = state, statusText = statusText)
        }
    }

    @JvmStatic
    fun setHeaderTitleContent(view: ComposeView, titleText: String, isAnimating: Boolean) {
        view.setContent {
            TimelineHeaderShimmerText(text = titleText, isAnimating = isAnimating)
        }
    }

    @JvmStatic
    fun getOrbColor(state: OrbState): Int {
        return when (state) {
            OrbState.WORKING -> 0xFF2C9BA8.toInt()      // Electric Cyan
            OrbState.SEARCHING -> 0xFFFFB300.toInt()    // Golden Amber
            OrbState.WEAVING -> 0xFF7C4DFF.toInt()      // Deep Violet
            OrbState.THINKING -> 0xFFAB47BC.toInt()     // Vibrant Purple
            OrbState.BUILDING -> 0xFF2196F3.toInt()     // Electric Blue
            OrbState.ERROR -> 0xFFFF5252.toInt()        // Alert Coral Red
            OrbState.SUCCESS -> 0xFF4CAF50.toInt()      // Emerald Green
            OrbState.ANALYZING -> 0xFF00E676.toInt()    // Neon Mint
            OrbState.SYNTHESIZING -> 0xFFFF9100.toInt() // Solar Gold
            OrbState.PATCHING -> 0xFFFF007F.toInt()     // Neon Magenta
        }
    }
}

@Composable
fun TimelineHeaderShimmerText(
    text: String,
    modifier: Modifier = Modifier,
    isAnimating: Boolean = true
) {
    val violetColor = Color(0xFFAB47BC)
    val silverColor = Color(0xFFF8FAFC)

    if (!isAnimating || text.isEmpty()) {
        Text(
            text = text,
            color = violetColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = modifier
        )
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "header_shimmer_transition")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    val startPos = -3f
    val endPos = text.length + 3f
    val progress = time / (2 * PI.toFloat())
    val shimmerPos = startPos + progress * (endPos - startPos)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        text.forEachIndexed { index, char ->
            if (char == ' ') {
                Spacer(modifier = Modifier.width(3.5.dp))
            } else {
                val dist = abs(index - shimmerPos)
                val intensity = if (dist < 2.5f) {
                    cos((dist / 2.5f) * (PI.toFloat() / 2f)).coerceIn(0f, 1f)
                } else {
                    0f
                }

                val charColor = lerpColor(violetColor, silverColor, intensity * 0.95f)

                Text(
                    text = char.toString(),
                    color = charColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ThinkingOrbStatus(
    modifier: Modifier = Modifier,
    state: OrbState = OrbState.WORKING,
    statusText: String? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_transition")

    // fast clock: drives the motion of the dots
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    // slow clock: drives the shape morph (orb -> special shape -> orb)
    val morphClock by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "morph"
    )

    var startBounce by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(280)
        startBounce = true
    }

    val effectiveDotColor by animateColorAsState(
        targetValue = Color(ThinkingOrbHelper.getOrbColor(state)),
        animationSpec = tween(400),
        label = "orb_color"
    )

    val m = morphAmount(morphClock)

    Row(
        modifier = modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.width / 2.2f

            when (state) {
                OrbState.WORKING -> drawWorkingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.SEARCHING -> drawSearchingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.WEAVING -> drawWeavingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.THINKING -> drawThinkingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.BUILDING -> drawBuildingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.ERROR -> drawErrorOrb(time, m, effectiveDotColor, center, radius)
                OrbState.SUCCESS -> drawSuccessOrb(time, m, effectiveDotColor, center, radius)
                OrbState.ANALYZING -> drawAnalyzingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.SYNTHESIZING -> drawSynthesizingOrb(time, m, effectiveDotColor, center, radius)
                OrbState.PATCHING -> drawPatchingOrb(time, m, effectiveDotColor, center, radius)
            }
        }

        if (statusText != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                val silverColor = Color(0xFFF8FAFC)
                val textTransition = rememberInfiniteTransition(label = "text_shimmer_transition")
                val textTime by textTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 2 * PI.toFloat(),
                    animationSpec = infiniteRepeatable(
                        animation = tween(4000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "text_time"
                )

                val startPos = -3f
                val endPos = statusText.length + 3f
                val progress = textTime / (2 * PI.toFloat())
                val shimmerPos = startPos + progress * (endPos - startPos)

                statusText.forEachIndexed { index, char ->
                    if (char == ' ') {
                        Spacer(modifier = Modifier.width(3.5.dp))
                    } else {
                        val dist = abs(index - shimmerPos)
                        val intensity = if (dist < 2.5f) {
                            cos((dist / 2.5f) * (PI.toFloat() / 2f)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }

                        val charColor = lerpColor(effectiveDotColor, silverColor, intensity * 0.9f)

                        Text(
                            text = char.toString(),
                            color = charColor,
                            fontSize = 12.sp,
                            fontWeight = if (intensity > 0.35f) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── helpers ─────────────────────────

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = start.alpha + (end.alpha - start.alpha) * f
    )
}

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/**
 * 0..0.35 orb | 0.35..0.5 morphing in | 0.5..0.85 special shape | 0.85..1 morphing back
 * returns 0 = orb, 1 = special shape
 */
private fun morphAmount(clock: Float): Float = when {
    clock < 0.35f -> 0f
    clock < 0.5f -> smoothStep((clock - 0.35f) / 0.15f)
    clock < 0.85f -> 1f
    else -> 1f - smoothStep((clock - 0.85f) / 0.15f)
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private class Dot(val x: Float, val y: Float, val a: Float, val r: Float)

/** point along a polyline, t = 0..1 by total length (unit coords) */
private fun polyPoint(pts: List<Offset>, t: Float): Offset {
    var total = 0f
    for (i in 0 until pts.size - 1) total += (pts[i + 1] - pts[i]).getDistance()
    var d = t.coerceIn(0f, 1f) * total
    for (i in 0 until pts.size - 1) {
        val seg = (pts[i + 1] - pts[i]).getDistance()
        if (d <= seg || i == pts.size - 2) {
            val f = if (seg == 0f) 0f else (d / seg).coerceIn(0f, 1f)
            return pts[i] + (pts[i + 1] - pts[i]) * f
        }
        d -= seg
    }
    return pts.last()
}

private val CHECK_SHAPE = listOf(Offset(-0.7f, 0.0f), Offset(-0.2f, 0.55f), Offset(0.75f, -0.55f))

private val HOUSE_SHAPE = listOf(
    Offset(-0.8f, 0.8f), Offset(-0.8f, -0.05f), Offset(0f, -0.8f),
    Offset(0.8f, -0.05f), Offset(0.8f, 0.8f), Offset(-0.8f, 0.8f)
)

private val VERT_LINE = listOf(Offset(0f, -0.8f), Offset(0f, 0.8f))
private val HORIZ_LINE = listOf(Offset(-0.8f, 0f), Offset(0.8f, 0f))
private val DIAG_A = listOf(Offset(-0.7f, -0.7f), Offset(0.7f, 0.7f))
private val DIAG_B = listOf(Offset(0.7f, -0.7f), Offset(-0.7f, 0.7f))
private val HANDLE_LINE = listOf(Offset(0.22f, 0.22f), Offset(0.85f, 0.85f))

/** draws [count] dots, each one blended between its orb pos and its shape pos */
private fun DrawScope.drawMorph(
    count: Int,
    m: Float,
    color: Color,
    center: Offset,
    base: (Int) -> Dot,
    target: (Int) -> Dot
) {
    for (i in 0 until count) {
        val b = base(i)
        val d = if (m <= 0.001f) b else {
            val t = target(i)
            Dot(
                lerpF(b.x, t.x, m),
                lerpF(b.y, t.y, m),
                lerpF(b.a, t.a, m),
                lerpF(b.r, t.r, m)
            )
        }
        drawCircle(
            color = color.copy(alpha = d.a.coerceIn(0.1f, 1f)),
            radius = d.r.coerceAtLeast(0.5f),
            center = center + Offset(d.x, d.y)
        )
    }
}

// ───────────────────────── WORKING: orbits -> gear ─────────────────────────

private fun DrawScope.drawWorkingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 40

    drawMorph(count, m, color, center,
        base = { i ->
            val orbit = i % 3
            val j = i / 3
            val tilt = (orbit * PI / 3).toFloat()
            val angle = time + (j * 2 * PI / 14).toFloat()

            val x3d = radius * cos(angle)
            val y3d = radius * sin(angle)
            val y2d = y3d * sin(tilt)
            val z3d = y3d * cos(tilt)

            val scale = (z3d / radius + 2) / 2
            val alpha = (z3d / radius + 1) / 2 * 0.8f + 0.2f
            Dot(x3d, y2d, alpha, 1.2f * px * scale)
        },
        target = { i ->
            if (i < 10) {
                // hub
                val a = i / 10f * 2 * PI.toFloat() - time
                Dot(radius * 0.3f * cos(a), radius * 0.3f * sin(a), 0.9f, 1.1f * px)
            } else {
                // toothed rim, slowly turning
                val theta = (i - 10) / 30f * 2 * PI.toFloat() + time * 0.5f
                val tooth = (sin(8f * theta) * 3f).coerceIn(-1f, 1f)
                val r = radius * (0.8f + 0.14f * tooth)
                Dot(r * cos(theta), r * sin(theta), 0.95f, 1.1f * px)
            }
        }
    )
}

// ───────────────────────── SEARCHING: globe -> magnifier ─────────────────────────

private fun DrawScope.drawSearchingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 60
    val twoPi = 2f * PI.toFloat()

    drawMorph(count, m, color, center,
        base = { i ->
            val line = i / 10
            val j = i % 10
            val lat = (line * PI / 5 - PI / 2).toFloat()
            val rLat = radius * cos(lat)
            val y = radius * sin(lat)
            val lon = (j * 2 * PI / 10).toFloat() + time
            val x = rLat * cos(lon)
            val z = rLat * sin(lon)

            val sweep = (lon % twoPi) / twoPi
            val alpha = if (abs(sweep - 0.5f) < 0.2f) 1f else 0.2f
            val zScale = (z / radius + 2) / 2
            Dot(x, y, alpha * ((z / radius + 1) / 2 * 0.7f + 0.3f), 1.0f * px * zScale)
        },
        target = { i ->
            if (i < 40) {
                // lens, dots chase around the glass
                val a = i / 40f * twoPi + time * 0.6f
                val lensR = radius * 0.55f
                val glint = 0.6f + 0.4f * sin(a * 2f - time * 2f)
                Dot(
                    radius * -0.18f + lensR * cos(a),
                    radius * -0.18f + lensR * sin(a),
                    glint, 1.1f * px
                )
            } else {
                val p = polyPoint(HANDLE_LINE, (i - 40) / 19f) * radius
                Dot(p.x, p.y, 0.95f, 1.2f * px)
            }
        }
    )
}

// ───────────────────────── WEAVING: bands -> infinity loom ─────────────────────────

private fun DrawScope.drawWeavingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 60

    drawMorph(count, m, color, center,
        base = { i ->
            val band = i / 12
            val j = i % 12
            val yOffset = (band / 4f * 2 - 1) * radius * 0.7f
            val bandTime = time * (1 + band * 0.2f)
            val angle = (j * 2 * PI / 12).toFloat() + bandTime
            val x = radius * cos(angle)
            val z = radius * sin(angle)

            val scramble = sin(time * 2 + band) * 5f * px
            val alpha = (z / radius + 1) / 2 * 0.8f + 0.2f
            Dot(x + scramble * cos(angle), yOffset, alpha, 1.2f * px)
        },
        target = { i ->
            // lemniscate: thread looping through itself
            val t = i / 60f * 2f * PI.toFloat() + time
            val s = sin(t)
            val denom = 1f + s * s
            val x = radius * 1.0f * cos(t) / denom
            val y = radius * 1.4f * sin(t) * cos(t) / denom
            Dot(x, y, 0.45f + 0.55f * (s + 1f) / 2f, 1.2f * px)
        }
    )
}

// ───────────────────────── THINKING: helix -> brain ─────────────────────────

private fun DrawScope.drawThinkingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 48
    val half = count / 2
    val twoPi = 2f * PI.toFloat()

    drawMorph(count, m, color, center,
        base = { i ->
            val strand = i % 2
            val k = i / 2
            val yNorm = (k.toFloat() / (half - 1)) * 2f - 1f
            val phase = time + yNorm * PI.toFloat() * 1.5f + strand * PI.toFloat()
            val hx = radius * 0.8f * cos(phase)
            val hy = yNorm * radius * 0.8f
            val hz = radius * 0.8f * sin(phase)
            Dot(hx, hy, (hz / radius + 1f) / 2f * 0.8f + 0.2f, 1.1f * px)
        },
        target = { i ->
            val pulse = 1f + 0.03f * sin(time * 2f)
            val s = radius * 0.95f * pulse
            when {
                // outer silhouette: cerebrum + cerebellum + stem
                i < 24 -> {
                    val p = polyPoint(BRAIN_OUTLINE, i / 24f) * s
                    Dot(p.x, p.y, 1f, 1.1f * px)
                }
                // central sulcus (wavy vertical fold)
                i < 31 -> {
                    val t = (i - 24) / 6f
                    val x = 0.05f + 0.1f * sin(t * twoPi * 1.5f)
                    val y = -0.62f + t * 0.62f
                    Dot(x * s, y * s, 0.75f, 1.0f * px)
                }
                // lateral sulcus (wavy horizontal fold)
                i < 39 -> {
                    val t = (i - 31) / 7f
                    val x = -0.7f + t * 1.1f
                    val y = 0.12f - 0.12f * t + 0.07f * sin(t * twoPi * 2f)
                    Dot(x * s, y * s, 0.75f, 1.0f * px)
                }
                // top gyri squiggle
                else -> {
                    val t = (i - 39) / 8f
                    val x = -0.5f + t * 1.1f
                    val y = -0.36f + 0.08f * sin(t * twoPi * 3f)
                    val a = 0.55f + 0.45f * sin(time * 2f + t * 6f)
                    Dot(x * s, y * s, a, 1.0f * px)
                }
            }
        }
    )
}

private val BRAIN_OUTLINE = listOf(
    Offset(-0.88f, 0.05f), Offset(-0.88f, -0.2f), Offset(-0.72f, -0.45f),
    Offset(-0.45f, -0.65f), Offset(-0.15f, -0.76f), Offset(0.2f, -0.76f),
    Offset(0.5f, -0.62f), Offset(0.75f, -0.38f), Offset(0.88f, -0.08f),
    Offset(0.82f, 0.2f), Offset(0.62f, 0.32f), Offset(0.55f, 0.5f),
    Offset(0.38f, 0.6f), Offset(0.2f, 0.5f), Offset(0.12f, 0.55f),
    Offset(0.1f, 0.9f), Offset(-0.1f, 0.9f), Offset(-0.14f, 0.4f),
    Offset(-0.4f, 0.38f), Offset(-0.65f, 0.32f), Offset(-0.82f, 0.22f),
    Offset(-0.88f, 0.05f)
)


// ───────────────────────── BUILDING: grid -> house ─────────────────────────

private fun DrawScope.drawBuildingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 25
    val pulse = (sin(time * 2) + 1) / 2

    drawMorph(count, m, color, center,
        base = { i ->
            val gi = i / 5
            val gj = i % 5
            val nx = gi / 4f * 2f - 1f
            val ny = gj / 4f * 2f - 1f
            val dist = sqrt(nx * nx + ny * ny)
            val cur = radius * (0.6f + 0.4f * pulse)
            Dot(nx * cur, ny * cur, (1f - dist / 1.8f).coerceIn(0.2f, 1f), 1.1f * px)
        },
        target = { i ->
            val p = polyPoint(HOUSE_SHAPE, i / 25f) * (radius * (0.9f + 0.1f * pulse))
            // roof dots flicker like it's being built
            val a = 0.65f + 0.35f * sin(time * 3f - i * 0.5f)
            Dot(p.x, p.y, a, 1.1f * px)
        }
    )
}

// ───────────────────────── ERROR: glitch ring -> X ─────────────────────────

private fun DrawScope.drawErrorOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 24

    drawMorph(count, m, color, center,
        base = { i ->
            val angle = (i * 2 * PI / 24).toFloat() + time * 3
            val jitter = sin(time * 10 + i * 5) * 2f * px
            val cr = radius * 0.7f + jitter
            val alpha = if (i % 2 == 0) (sin(time * 6 + i) * 0.4f + 0.6f) else 0.4f
            Dot(cr * cos(angle), cr * sin(angle), alpha, 1.3f * px)
        },
        target = { i ->
            val line = if (i < 12) DIAG_A else DIAG_B
            val p = polyPoint(line, (i % 12) / 11f) * radius
            // still glitching even as an X
            val gx = sin(time * 12f + i * 3f) * 0.8f * px
            val gy = cos(time * 11f + i * 2f) * 0.8f * px
            Dot(p.x + gx, p.y + gy, 0.55f + 0.45f * sin(time * 6f + i), 1.3f * px)
        }
    )
}

// ───────────────────────── SUCCESS: bloom -> checkmark ─────────────────────────

private fun DrawScope.drawSuccessOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 24
    val breathe = (sin(time) * 0.15f) + 0.85f

    drawMorph(count, m, color, center,
        base = { i ->
            val petal = i / 3
            val j = i % 3 + 1
            val baseAngle = (petal * 2 * PI / 8).toFloat()
            val dist = (j / 3f) * radius * breathe
            val alpha = 1f - (j / 4f) * 0.5f
            Dot(dist * cos(baseAngle), dist * sin(baseAngle), alpha, max(1.5f - j * 0.2f, 0.8f) * px)
        },
        target = { i ->
            val p = polyPoint(CHECK_SHAPE, i / 23f) * (radius * (0.95f + 0.05f * sin(time)))
            Dot(p.x, p.y, 1f, 1.4f * px)
        }
    )
}

// ───────────────────────── ANALYZING: rings -> live bar chart ─────────────────────────

private fun DrawScope.drawAnalyzingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 20

    drawMorph(count, m, color, center,
        base = { i ->
            val ring = i / 10
            val k = i % 10
            val tiltAngle = if (ring == 0) PI.toFloat() / 4f else -PI.toFloat() / 4f
            val speed = if (ring == 0) time * 1.5f else -time * 1.5f
            val angle = speed + (k * 2 * PI / 10).toFloat()
            val x = radius * cos(angle)
            val y = radius * sin(angle)
            val rx = x * cos(tiltAngle) - y * sin(tiltAngle)
            val ry = x * sin(tiltAngle) + y * cos(tiltAngle)
            Dot(rx, ry, sin(angle + time) * 0.35f + 0.65f, (1.3f + 0.3f * sin(time * 3 + k)) * px)
        },
        target = { i ->
            val c = i / 4
            val j = i % 4
            val h = 0.35f + 0.65f * (0.5f + 0.5f * sin(time + c * 1.3f))
            val x = (c - 2) * 0.38f * radius
            val y = radius * (0.8f - j / 3f * h * 1.6f)
            Dot(x, y, 0.55f + 0.45f * (1f - j / 3f), 1.3f * px)
        }
    )
}

// ───────────────────────── SYNTHESIZING: spiral -> sparkle ─────────────────────────

private fun DrawScope.drawSynthesizingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 36
    val phi = 1.6180339887f

    drawMorph(count, m, color, center,
        base = { i ->
            val frac = i.toFloat() / count
            val r = radius * sqrt(frac) * (0.8f + 0.2f * sin(time * 2 + i))
            val angle = time * 2f + i * 2 * PI.toFloat() * phi
            Dot(r * cos(angle), r * sin(angle), 0.3f + 0.7f * frac, (1.0f + 0.5f * frac) * px)
        },
        target = { i ->
            // 4-point star (astroid), pulsing + slow spin
            val t = i / 36f * 2f * PI.toFloat() + time * 0.5f
            val c = cos(t)
            val s = sin(t)
            val pulse = 0.9f + 0.1f * sin(time * 3f)
            Dot(
                radius * 0.95f * pulse * c * c * c,
                radius * 0.95f * pulse * s * s * s,
                0.6f + 0.4f * sin(time * 2f + i),
                1.2f * px
            )
        }
    )
}

// ───────────────────────── PATCHING: cube -> medic plus ─────────────────────────

private fun DrawScope.drawPatchingOrb(time: Float, m: Float, color: Color, center: Offset, radius: Float) {
    val px = 1.dp.toPx()
    val count = 20
    val rotX = time * 0.8f
    val rotY = time * 1.2f
    val side = radius * 0.7f

    val corners = arrayOf(
        floatArrayOf(-side, -side, -side), floatArrayOf(side, -side, -side),
        floatArrayOf(side, side, -side), floatArrayOf(-side, side, -side),
        floatArrayOf(-side, -side, side), floatArrayOf(side, -side, side),
        floatArrayOf(side, side, side), floatArrayOf(-side, side, side)
    )
    val edges = arrayOf(
        intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 0),
        intArrayOf(4, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 4),
        intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7)
    )

    // project corners (x, y, z) after rotation
    val proj = Array(8) { idx ->
        val c = corners[idx]
        val y1 = c[1] * cos(rotX) - c[2] * sin(rotX)
        val z1 = c[1] * sin(rotX) + c[2] * cos(rotX)
        val x2 = c[0] * cos(rotY) + z1 * sin(rotY)
        val z2 = -c[0] * sin(rotY) + z1 * cos(rotY)
        floatArrayOf(x2, y1, z2)
    }

    val pulse = 1f + 0.06f * sin(time * 3f)

    drawMorph(count, m, color, center,
        base = { i ->
            val x: Float
            val y: Float
            val z: Float
            if (i < 8) {
                x = proj[i][0]; y = proj[i][1]; z = proj[i][2]
            } else {
                val e = edges[i - 8]
                x = (proj[e[0]][0] + proj[e[1]][0]) / 2f
                y = (proj[e[0]][1] + proj[e[1]][1]) / 2f
                z = (proj[e[0]][2] + proj[e[1]][2]) / 2f
            }
            val scale = (z / radius + 2f) / 2f
            val alpha = ((z / radius + 1f) / 2f * 0.7f + 0.3f)
            Dot(x, y, alpha, 1.3f * px * scale)
        },
        target = { i ->
            val line = if (i < 10) VERT_LINE else HORIZ_LINE
            val p = polyPoint(line, (i % 10) / 9f) * (radius * pulse)
            Dot(p.x, p.y, 0.95f, 1.4f * px)
        }
    )
}