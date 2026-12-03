package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

enum class Mode(val label: String) {
    SOLID("צבע"),
    BREATHE("נשימה"),
    RAINBOW("קשת"),
    LAVA("לבה"),
    SPARKLE("נצנצים"),
    MUSIC("אקולייזר"),
}

fun wrapHue(h: Float): Float = ((h % 360f) + 360f) % 360f

fun Color.toHsv(): FloatArray {
    val out = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), out)
    return out
}

/** Same color with its hue rotated by [deg] degrees. */
fun Color.shiftHue(deg: Float): Color {
    if (deg == 0f) return this
    val hsv = toHsv()
    return Color.hsv(wrapHue(hsv[0] + deg), hsv[1], hsv[2])
}

fun DrawScope.drawSolid(color: Color) = drawRect(color)

/** [t] is the animation clock in seconds; [bpm] the rhythm in beats per minute. */
fun DrawScope.drawBreathe(t: Float, color: Color, bpm: Float) {
    val p = 0.5f + 0.5f * sin(2f * PI.toFloat() * t * bpm / 60f)
    drawRect(color.copy(alpha = 0.12f + 0.88f * p))
}

fun DrawScope.drawRainbow(t: Float, bpm: Float, hueOffset: Float) {
    val hue = wrapHue(t * bpm + hueOffset)
    val c1 = Color.hsv(hue, 0.85f, 1f)
    val c2 = Color.hsv(wrapHue(hue + 60f), 0.85f, 1f)
    drawRect(Brush.verticalGradient(listOf(c1, c2)))
}

/**
 * [world] is the dream world in the background; [dream] 0..1 is how deep you've zoomed into it
 * (the lava dims and a night sky appears).
 */
fun DrawScope.drawLava(sim: LavaSim, base: Color, pulse: Float, world: WorldSim? = null, dream: Float = 0f) {
    val hsv = base.toHsv()
    drawRect(Color.hsv(hsv[0], hsv[1], 0.25f))
    val sat = hsv[1].coerceIn(0.55f, 1f)
    if (world != null) drawSky(world, maxOf(dream, world.presence * 0.55f))
    // echoes of the child's drawings, far away in the background
    for (e in sim.echoes) {
        val a = (minOf(e.age / 2.5f, (e.life - e.age) / 3f).coerceIn(0f, 1f)) * (0.14f + 0.42f * (1f - e.depth))
        if (a <= 0.01f) continue
        val c = Color.hsv(wrapHue(hsv[0] + e.hueShift), sat * (0.6f + 0.4f * (1f - e.depth)), 1f)
        val ca = kotlin.math.cos(e.angle)
        val sa = sin(e.angle)
        val path = linePath(e.parts, e.lineGap) { p ->
            (e.x + (p[0] * ca - p[1] * sa) * e.scale) to (e.y + (p[0] * sa + p[1] * ca) * e.scale)
        }
        val r = (e.parts[0][2] * e.scale).coerceAtLeast(1.5f)
        drawPath(path, c.copy(alpha = a), style = Stroke(width = r * 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    val blobAlpha = 1f - 0.6f * dream
    for (b in sim.blobs) {
        if (!b.alive) continue
        val r = b.r * b.grow * (1f + 0.12f * pulse)
        if (r < 1f) continue
        val c = Color.hsv(wrapHue(hsv[0] + b.hueShift), sat, 1f)
        val center = Offset(b.x, b.y)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c.copy(alpha = blobAlpha), c.copy(alpha = 0.6f * blobAlpha), c.copy(alpha = 0f)),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
    }
    if (world != null) {
        drawWorld(world, Color.hsv(wrapHue(hsv[0] + 180f), 0.5f, 1f), dream)
        drawClouds(world)
    }
    // Funny shapes (double tap): soft lava clouds that form, float and dissolve
    for (sh in sim.shapes) {
        val form = (sh.age / sh.formTime).coerceIn(0f, 1f)
        val fadeOut = ((sh.life - sh.age) / 1.2f).coerceIn(0f, 1f)
        val a = form * fadeOut
        if (a <= 0f) continue
        val c = Color.hsv(wrapHue(hsv[0] + sh.hueShift), sat, 1f)
        if (sh.lineGap > 0f) {
            // a child's drawing: one smooth glowing line instead of hundreds of circles
            val path = linePath(sh.parts, sh.lineGap) { sh.partX(it) to sh.partY(it) }
            val r = sh.parts[0][2] * sh.scale * (0.4f + 0.6f * form) * 1.1f
            drawPath(path, c.copy(alpha = 0.35f * a), style = Stroke(width = r * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, c.copy(alpha = a), style = Stroke(width = r * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            continue
        }
        for (part in sh.parts) {
            val center = Offset(sh.partX(part), sh.partY(part))
            val r = part[2] * sh.scale * (0.4f + 0.6f * form) * 1.1f
            if (r < 1f) continue
            drawCircle(
                brush = Brush.radialGradient(
                    0f to c.copy(alpha = a),
                    0.82f to c.copy(alpha = a),
                    1f to c.copy(alpha = 0f),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
    }
    // Light shields: a shimmering bubble of light around a shape, for a short while
    for (sh in sim.shapes) {
        if (sh.shield <= 0f) continue
        val life = sh.shield / sh.shieldMax
        val a = (minOf(1f, (1f - life) * 6f) * minOf(1f, sh.shield / 0.8f)).coerceIn(0f, 1f)
        if (a <= 0.01f) continue
        val shimmer = 0.85f + 0.15f * sin(sh.age * 9f + sh.wobble)
        val r = sh.shieldR * (0.96f + 0.04f * sin(sh.age * 5f))
        val center = Offset(sh.x, sh.y)
        val c = Color.hsv(wrapHue(hsv[0] + 180f + sh.hueShift), 0.35f, 1f)
        drawCircle(
            Brush.radialGradient(
                0f to Color.Transparent,
                0.72f to c.copy(alpha = 0.10f * a),
                0.93f to c.copy(alpha = 0.45f * a * shimmer),
                1f to c.copy(alpha = 0f),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
        drawCircle(Color.White.copy(alpha = 0.55f * a * shimmer), radius = r * 0.93f, center = center, style = Stroke(width = 1.5.dp.toPx()))
        // a glint that runs around the shield
        val ga = sh.age * 2.2f + sh.wobble
        drawCircle(Color.White.copy(alpha = 0.7f * a), radius = 3.dp.toPx(), center = Offset(sh.x + kotlin.math.cos(ga) * r * 0.93f, sh.y + sin(ga) * r * 0.93f))
    }
    // Drawings in progress (one line per finger): a glowing lava line
    if (sim.drawing.isNotEmpty() || sim.activeStrokes.isNotEmpty()) {
        val c = Color.hsv(hsv[0], sat, 1f)
        val r = 14.dp.toPx()
        val gap = 7.dp.toPx() * 2.5f
        val path = Path()
        fun add(pts: List<Offset>) {
            var prev: Offset? = null
            for (pt in pts) {
                val pr = prev
                if (pr == null || (pt - pr).getDistance() > gap) {
                    path.moveTo(pt.x, pt.y)
                    path.lineTo(pt.x + 0.01f, pt.y)
                } else path.lineTo(pt.x, pt.y)
                prev = pt
            }
        }
        add(sim.drawing)
        for (st in sim.activeStrokes.values) add(st)
        drawPath(path, c.copy(alpha = 0.35f), style = Stroke(width = r * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, c.copy(alpha = 0.95f), style = Stroke(width = r * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    // Droplets from popped lava: soft and out of focus, like lava bursting in water
    for (p in sim.bubbles) {
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        val c = Color.hsv(wrapHue(hsv[0] + p.hueShift), sat, 1f)
        val center = Offset(p.x, p.y)
        val r = p.r * (1.6f + 0.6f * (1f - a))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c.copy(alpha = 0.75f * a), c.copy(alpha = 0.3f * a), c.copy(alpha = 0f)),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
    }
    if (world != null) {
        drawWind(world)
        drawBirds(world)
    }
}

/** A line through the points; where two points are farther apart than [gap] (unit space) a new line starts. */
private inline fun linePath(parts: Array<FloatArray>, gap: Float, pos: (FloatArray) -> Pair<Float, Float>): Path {
    val path = Path()
    var prev: FloatArray? = null
    for (p in parts) {
        val (x, y) = pos(p)
        val pr = prev
        if (pr == null || kotlin.math.hypot(p[0] - pr[0], p[1] - pr[1]) > gap) {
            path.moveTo(x, y)
            path.lineTo(x + 0.01f, y) // a single dot still shows
        } else {
            path.lineTo(x, y)
        }
        prev = p
    }
    return path
}

fun DrawScope.drawSparkles(sim: SparkleSim, base: Color) {
    val hsv = base.toHsv()
    drawRect(Color.hsv(hsv[0], hsv[1], 0.12f))
    val sat = (hsv[1] * 0.7f).coerceIn(0f, 1f)
    val t = sim.t
    for (s in sim.stars) {
        if (!s.alive) continue
        val tw = sin(t * s.speed + s.phase) * s.fadeIn
        if (tw <= 0f) continue
        val center = Offset(s.x * size.width, s.y * size.height)
        val c = Color.hsv(wrapHue(hsv[0] + s.hueShift), sat, 1f)
        val r = s.size.dp.toPx() * (0.5f + 0.5f * tw)
        drawCircle(c.copy(alpha = 0.18f * tw), radius = r * 4f, center = center)
        drawCircle(c.copy(alpha = tw), radius = r, center = center)
        drawCircle(Color.White.copy(alpha = tw * 0.9f), radius = r * 0.4f, center = center)
    }
    for (p in sim.bits) {
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        val flicker = 0.6f + 0.4f * sin(t * 9f + p.wobble)
        val c = Color.hsv(wrapHue(hsv[0] + p.hueShift), sat, 1f)
        val center = Offset(p.x, p.y)
        drawCircle(c.copy(alpha = 0.25f * a * flicker), radius = p.r * 3f, center = center)
        drawCircle(Color.White.copy(alpha = a * flicker), radius = p.r, center = center)
    }
}

fun DrawScope.drawMusic(bands: FloatArray, level: Float, base: Color) {
    val hsv = base.toHsv()
    drawRect(Color.hsv(hsv[0], hsv[1], 0.08f + 0.45f * level))
    val n = bands.size
    if (n == 0) return
    val gap = 5.dp.toPx()
    val w = (size.width - gap * (n + 1)) / n
    if (w <= 0f) return
    for (i in 0 until n) {
        val h = size.height * 0.8f * bands[i].coerceIn(0.02f, 1f)
        val c = Color.hsv(wrapHue(hsv[0] + i * (140f / n)), 0.85f, 1f)
        val left = gap + i * (w + gap)
        val top = size.height - h
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(c, c.copy(alpha = 0.25f)), startY = top, endY = size.height),
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(w / 3f, w / 3f),
        )
    }
}
