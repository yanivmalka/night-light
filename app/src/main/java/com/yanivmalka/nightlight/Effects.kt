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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidPath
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
    // the child's drawings and the funny shapes are soft clouds, in the colors of the sky's clouds
    val cloudBase = cloudColor(world?.dayness ?: 0f)
    fun cloudTint(hueShift: Float, amount: Float): Color = androidx.compose.ui.graphics.lerp(
        cloudBase, Color.hsv(wrapHue(hsv[0] + hueShift), 0.45f, 1f), amount,
    )
    val nc = drawContext.canvas.nativeCanvas
    // echoes of the child's drawings: faraway clouds in the background
    for (e in sim.echoes) {
        val a = (minOf(e.age / 2.5f, (e.life - e.age) / 3f).coerceIn(0f, 1f)) * (0.12f + 0.38f * (1f - e.depth))
        if (a <= 0.01f) continue
        val ca = kotlin.math.cos(e.angle)
        val sa = sin(e.angle)
        val path = linePath(e.parts, e.lineGap) { p ->
            (e.x + (p[0] * ca - p[1] * sa) * e.scale) to (e.y + (p[0] * sa + p[1] * ca) * e.scale)
        }
        val r = (e.parts[0][2] * e.scale).coerceAtLeast(1.5f)
        cloudStroke(nc, path, cloudTint(e.hueShift, 0.15f), a, r)
    }
    val blobAlpha = 1f - 0.6f * dream
    for (b in sim.blobs) {
        if (!b.alive) continue
        val r = b.r * b.grow * (1f + 0.12f * pulse)
        if (r < 1f) continue
        val c = Color.hsv(wrapHue(hsv[0] + b.hueShift), sat, 1f)
        val center = Offset(b.x, b.y)
        val brush = Brush.radialGradient(
            colors = listOf(c.copy(alpha = blobAlpha), c.copy(alpha = 0.6f * blobAlpha), c.copy(alpha = 0f)),
            center = center,
            radius = r,
        )
        if (kotlin.math.abs(b.sqX) + kotlin.math.abs(b.sqY) > 0.01f) {
            // squashed against the screen edge, like a water bubble
            val sx = 1f - b.sqX + 0.5f * b.sqY
            val sy = 1f - b.sqY + 0.5f * b.sqX
            scale(sx, sy, pivot = center) { drawCircle(brush = brush, radius = r, center = center) }
        } else {
            drawCircle(brush = brush, radius = r, center = center)
        }
    }
    if (world != null) {
        drawWorld(world, Color.hsv(wrapHue(hsv[0] + 180f), 0.5f, 1f), dream)
        drawClouds(world)
    }
    // Funny shapes (double tap) and the child's drawings: soft clouds that form, float and dissolve
    val t = sim.clock
    for (sh in sim.shapes) {
        val form = (sh.age / sh.formTime).coerceIn(0f, 1f)
        val fadeOut = ((sh.life - sh.age) / 1.2f).coerceIn(0f, 1f)
        val a = form * fadeOut
        if (a <= 0f) continue
        val joy = (sh.joy / 0.6f).coerceIn(0f, 1f) * minOf(1f, (sh.joyMax - sh.joy) * 5f + 0.3f)
        // a happy shape glows in rainbow colors
        val c = if (joy > 0.01f) {
            androidx.compose.ui.graphics.lerp(
                cloudTint(sh.hueShift, 0.22f),
                Color.hsv(wrapHue(t * 160f + sh.wobble * 57f), 0.55f, 1f),
                joy * 0.75f,
            )
        } else cloudTint(sh.hueShift, 0.22f)
        if (sh.lineGap > 0f) {
            // a child's drawing: a cloud along the drawn line
            val path = linePath(sh.parts, sh.lineGap) { sh.partX(it) to sh.partY(it) }
            val r = sh.parts[0][2] * sh.scale * (0.5f + 0.5f * form)
            cloudStroke(nc, path, c, a, r)
            // little puffs along the line make the edge fluffy
            val n = sh.parts.size
            val stride = (n / 28).coerceAtLeast(1)
            var i = 0
            while (i < n) {
                val p = sh.parts[i]
                val pr = r * (1.5f + 0.6f * sin(i * 1.7f + sh.wobble))
                cloudPuff(nc, sh.partX(p), sh.partY(p), pr, c, 0.45f * a)
                i += stride
            }
        } else {
            for ((i, part) in sh.parts.withIndex()) {
                val r = part[2] * sh.scale * (0.5f + 0.5f * form) * (1.2f + 0.08f * sin(t * 1.3f + i + sh.wobble))
                if (r < 1f) continue
                cloudPuff(nc, sh.partX(part), sh.partY(part), r, c, 0.7f * a)
            }
        }
        if (joy > 0.01f) drawHappyFace(sh, joy * a)
    }
    // Twinkling shapes: little golden stars dance around them, inviting a touch
    for (sh in sim.shapes) {
        if (sh.twinkle <= 0f || sh.dissolved) continue
        val a = (minOf(sh.twinkle / 1f, (9f - sh.twinkle) * 2f)).coerceIn(0f, 1f)
        if (a <= 0.01f) continue
        val rr = sh.reach * sh.scale * 1.05f
        for (k in 0 until 5) {
            val ang = t * 1.4f + k * 1.2566f + sh.wobble
            val rad = rr * (0.85f + 0.15f * sin(t * 2.3f + k))
            val tw = 0.5f + 0.5f * sin(t * 6f + k * 2.1f)
            drawTwinkle(Offset(sh.x + kotlin.math.cos(ang) * rad, sh.y + sin(ang) * rad), (4f + 4f * tw).dp.toPx(), a * (0.55f + 0.45f * tw))
        }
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
    // Droplets from popped lava: soft and out of focus, like lava bursting in water; confetti in rainbow colors
    for (p in sim.bubbles) {
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        val center = Offset(p.x, p.y)
        if (p.gen == -1) {
            val cc = Color.hsv(wrapHue(p.hueShift), 0.65f, 1f)
            drawCircle(cc.copy(alpha = 0.9f * a), radius = p.r, center = center)
            drawCircle(Color.White.copy(alpha = 0.5f * a), radius = p.r * 0.35f, center = Offset(p.x - p.r * 0.3f, p.y - p.r * 0.3f))
            continue
        }
        val c = Color.hsv(wrapHue(hsv[0] + p.hueShift), sat, 1f)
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

/** The color of clouds: soft white by day, moonlit lilac at night. */
fun cloudColor(dayness: Float) = Color(
    0.72f + 0.28f * dayness,
    0.74f + 0.26f * dayness,
    0.86f + 0.14f * dayness,
)

private val cloudPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
private val blurCache = HashMap<Int, android.graphics.BlurMaskFilter>()

private fun blur(r: Float): android.graphics.BlurMaskFilter {
    val k = r.toInt().coerceIn(1, 120)
    return blurCache.getOrPut(k) { android.graphics.BlurMaskFilter(k.toFloat(), android.graphics.BlurMaskFilter.Blur.NORMAL) }
}

private fun Color.argb(alpha: Float): Int = android.graphics.Color.argb(
    (alpha.coerceIn(0f, 1f) * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
)

/** A soft, fluffy cloud along a line (a drawing). */
private fun cloudStroke(nc: android.graphics.Canvas, path: Path, c: Color, a: Float, r: Float) {
    val ap = path.asAndroidPath()
    val p = cloudPaint
    p.style = android.graphics.Paint.Style.STROKE
    p.strokeCap = android.graphics.Paint.Cap.ROUND
    p.strokeJoin = android.graphics.Paint.Join.ROUND
    p.strokeWidth = r * 4f
    p.maskFilter = blur(r * 1.3f)
    p.color = c.argb(0.38f * a)
    nc.drawPath(ap, p)
    p.strokeWidth = r * 2.4f
    p.maskFilter = blur(r * 0.6f)
    p.color = c.argb(0.6f * a)
    nc.drawPath(ap, p)
    p.maskFilter = null
}

/** One soft cloud puff. */
private fun cloudPuff(nc: android.graphics.Canvas, x: Float, y: Float, r: Float, c: Color, a: Float) {
    val p = cloudPaint
    p.style = android.graphics.Paint.Style.FILL
    p.maskFilter = blur(r * 0.4f)
    p.color = c.argb(a)
    nc.drawCircle(x, y, r, p)
    p.maskFilter = null
}

/** A happy face on a shape that was caught: two eyes, a big smile and rosy cheeks. */
private fun DrawScope.drawHappyFace(sh: ShapeBlob, a: Float) {
    val s = sh.scale
    val ink = Color(0xFF3A3550).copy(alpha = 0.8f * a)
    fun at(dx: Float, dy: Float): Offset {
        val ca = kotlin.math.cos(sh.angle)
        val sa = sin(sh.angle)
        return Offset(sh.x + (dx * ca - dy * sa) * s, sh.y + (dx * sa + dy * ca) * s)
    }
    // eyes blink now and then
    val blink = if (((sh.joy * 1.3f) % 2.2f) < 0.12f) 0.25f else 1f
    for (ex in listOf(-0.17f, 0.17f)) {
        val e = at(ex, -0.1f)
        drawOval(ink, topLeft = Offset(e.x - s * 0.045f, e.y - s * 0.06f * blink), size = Size(s * 0.09f, s * 0.12f * blink))
    }
    val m = at(0f, 0.02f)
    drawArc(
        ink, 15f + sh.angle * 57.3f, 150f, false,
        topLeft = Offset(m.x - s * 0.2f, m.y - s * 0.14f),
        size = Size(s * 0.4f, s * 0.3f),
        style = Stroke(width = s * 0.045f, cap = StrokeCap.Round),
    )
    for (cx in listOf(-0.3f, 0.3f)) {
        drawCircle(Color(0xFFFF8FA3).copy(alpha = 0.45f * a), radius = s * 0.07f, center = at(cx, 0.06f))
    }
}

/** A little four-pointed golden twinkle. */
private fun DrawScope.drawTwinkle(c: Offset, r: Float, a: Float) {
    val gold = Color(0xFFFFE08A)
    drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.5f * a), Color.Transparent), center = c, radius = r * 1.8f), radius = r * 1.8f, center = c)
    val path = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticBezierTo(c.x, c.y, c.x + r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y + r)
        quadraticBezierTo(c.x, c.y, c.x - r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y - r)
        close()
    }
    drawPath(path, Color.White.copy(alpha = 0.95f * a))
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
