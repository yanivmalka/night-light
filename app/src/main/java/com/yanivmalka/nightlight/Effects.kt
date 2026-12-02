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
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Mode(val label: String) {
    SOLID("צבע"),
    BREATHE("נשימה"),
    RAINBOW("קשת"),
    LAVA("לבה"),
    SPARKLE("נצנצים"),
    MUSIC("מוזיקה"),
}

class Spark(
    val x: Float,
    val y: Float,
    val phase: Float,
    val speed: Float,
    val size: Float,
    val hueShift: Float,
)

fun makeSparks(count: Int = 150): List<Spark> = List(count) {
    Spark(
        x = Random.nextFloat(),
        y = Random.nextFloat(),
        phase = Random.nextFloat() * 6.283f,
        speed = 0.5f + Random.nextFloat() * 2f,
        size = 1.5f + Random.nextFloat() * 3.5f,
        hueShift = Random.nextFloat() * 60f - 30f,
    )
}

fun wrapHue(h: Float): Float = ((h % 360f) + 360f) % 360f

fun Color.toHsv(): FloatArray {
    val out = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), out)
    return out
}

/** Speed factor: the "rhythm" slider is in beats per minute. */
private fun beat(t: Float, bpm: Float): Float = sin(2f * PI.toFloat() * t * bpm / 60f)

fun DrawScope.drawSolid(color: Color) = drawRect(color)

fun DrawScope.drawBreathe(t: Float, color: Color, bpm: Float) {
    val p = 0.5f + 0.5f * beat(t, bpm)
    drawRect(color.copy(alpha = 0.12f + 0.88f * p))
}

fun DrawScope.drawRainbow(t: Float, bpm: Float) {
    val hue = wrapHue(t * bpm)
    val c1 = Color.hsv(hue, 0.85f, 1f)
    val c2 = Color.hsv(wrapHue(hue + 60f), 0.85f, 1f)
    drawRect(Brush.verticalGradient(listOf(c1, c2)))
}

fun DrawScope.drawLava(t: Float, base: Color, bpm: Float) {
    val hsv = base.toHsv()
    drawRect(Color.hsv(hsv[0], hsv[1], 0.25f))
    val s = bpm / 30f
    val minSide = min(size.width, size.height)
    for (i in 0 until 7) {
        val fi = i.toFloat()
        val x = size.width * (0.5f + 0.4f * sin(t * s * (0.30f + 0.07f * fi) + fi * 1.7f))
        val y = size.height * (0.5f + 0.42f * sin(t * s * (0.21f + 0.05f * fi) + fi * 2.3f))
        val r = minSide * (0.30f + 0.14f * sin(t * s * 0.5f + fi))
        val c = Color.hsv(wrapHue(hsv[0] + (fi - 3f) * 10f), hsv[1].coerceIn(0.55f, 1f), 1f)
        val center = Offset(x, y)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c, c.copy(alpha = 0.6f), c.copy(alpha = 0f)),
                center = center,
                radius = r,
            ),
            radius = r,
            center = center,
        )
    }
}

fun DrawScope.drawSparkles(t: Float, base: Color, bpm: Float, sparks: List<Spark>) {
    val hsv = base.toHsv()
    drawRect(Color.hsv(hsv[0], hsv[1], 0.12f))
    val s = bpm / 30f
    for (p in sparks) {
        val tw = sin(t * p.speed * (0.4f + s) + p.phase)
        if (tw <= 0f) continue
        val y = ((p.y + t * 0.004f * p.speed * s) % 1f) * size.height
        val center = Offset(p.x * size.width, y)
        val c = Color.hsv(wrapHue(hsv[0] + p.hueShift), (hsv[1] * 0.7f).coerceIn(0f, 1f), 1f)
        val r = p.size.dp.toPx() * (0.5f + 0.5f * tw)
        drawCircle(c.copy(alpha = 0.18f * tw), radius = r * 4f, center = center)
        drawCircle(c.copy(alpha = tw), radius = r, center = center)
        drawCircle(Color.White.copy(alpha = tw * 0.9f), radius = r * 0.4f, center = center)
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
