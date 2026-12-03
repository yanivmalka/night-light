package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    if (dream > 0.01f) {
        drawRect(
            Brush.verticalGradient(
                listOf(
                    Color(0xFF0B1030).copy(alpha = dream),
                    Color(0xFF2A1B4A).copy(alpha = dream),
                    Color.hsv(hsv[0], sat, 0.6f).copy(alpha = dream),
                )
            )
        )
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
    if (world != null) drawWorld(world, Color.hsv(wrapHue(hsv[0] + 180f), 0.5f, 1f), dream)
    // Funny shapes (double tap): soft lava clouds that form, float and dissolve
    for (sh in sim.shapes) {
        val form = (sh.age / sh.formTime).coerceIn(0f, 1f)
        val fadeOut = ((sh.life - sh.age) / 1.2f).coerceIn(0f, 1f)
        val a = form * fadeOut
        if (a <= 0f) continue
        val c = Color.hsv(wrapHue(hsv[0] + sh.hueShift), sat, 1f)
        for (part in sh.parts) {
            val center = Offset(sh.x + part[0] * sh.scale, sh.y + part[1] * sh.scale)
            val r = part[2] * sh.scale * (0.4f + 0.6f * form) * 1.25f
            if (r < 1f) continue
            drawCircle(
                brush = Brush.radialGradient(
                    0f to c.copy(alpha = a),
                    0.65f to c.copy(alpha = 0.9f * a),
                    1f to c.copy(alpha = 0f),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
    }
    // A drawing in progress: a glowing lava line under the finger
    if (sim.drawing.isNotEmpty()) {
        val c = Color.hsv(hsv[0], sat, 1f)
        val r = 14.dp.toPx()
        for (pt in sim.drawing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c.copy(alpha = 0.95f), c.copy(alpha = 0.5f), c.copy(alpha = 0f)),
                    center = pt,
                    radius = r,
                ),
                radius = r,
                center = pt,
            )
        }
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
