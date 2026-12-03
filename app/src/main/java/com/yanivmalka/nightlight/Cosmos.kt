package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A dreamy universe for "zooming out" of the city: street -> neighborhood -> city -> region ->
 * continent -> planet -> other worlds. Pinch to fly, tap a light to dive into a city.
 * Units are abstract; altitude 0 = standing in the current city.
 */
class CosmosCity(val world: CosmosWorld, val x: Float, val y: Float, val size: Float, val seed: Int)

class CosmosWorld(val x: Float, val y: Float, val r: Float, val hue: Float, val seed: Int) {
    val continents = ArrayList<FloatArray>() // (x, y, radius) in absolute units
    val cities = ArrayList<CosmosCity>()
}

class Cosmos {
    val worlds = ArrayList<CosmosWorld>()
    var camX = 0f
    var camY = 0f
    /** 0 = in the city, ~2 = whole city, ~6 = the planet, ~8+ = other worlds. */
    var alt = 0f
    var current: CosmosCity
        private set
    var autopilot: CosmosCity? = null
    private var idle = 0f
    var landedCount = 0
        private set

    init {
        val rnd = Random(7)
        val spacing = 5200f
        for (gx in -2..2) for (gy in -2..2) {
            val wx = gx * spacing + (if (gx == 0 && gy == 0) 0f else rnd.nextFloat() * 1400f - 700f)
            val wy = gy * spacing + (if (gx == 0 && gy == 0) 0f else rnd.nextFloat() * 1400f - 700f)
            val r = 700f + rnd.nextFloat() * 500f
            val w = CosmosWorld(wx, wy, r, rnd.nextFloat() * 360f, rnd.nextInt())
            repeat(5 + rnd.nextInt(5)) {
                val a = rnd.nextFloat() * 6.283f
                val d = sqrt(rnd.nextFloat()) * r * 0.6f
                w.continents += floatArrayOf(wx + cos(a) * d, wy + sin(a) * d, r * (0.2f + rnd.nextFloat() * 0.3f))
            }
            // cities sit on continents, some in clusters
            repeat(8 + rnd.nextInt(14)) {
                val c = w.continents[rnd.nextInt(w.continents.size)]
                val a = rnd.nextFloat() * 6.283f
                val d = sqrt(rnd.nextFloat()) * c[2] * 0.8f
                w.cities += CosmosCity(w, c[0] + cos(a) * d, c[1] + sin(a) * d, 3f + rnd.nextFloat() * 8f, rnd.nextInt())
            }
            worlds += w
        }
        // home city at the center of the first world
        val home = worlds.minByOrNull { hypot(it.x, it.y) }!!
        val homeCity = CosmosCity(home, home.x, home.y, 8f, 1)
        home.cities += homeCity
        home.continents += floatArrayOf(home.x, home.y, home.r * 0.35f)
        current = homeCity
        camX = homeCity.x
        camY = homeCity.y
    }

    /** Pixels per unit at the current altitude. */
    fun ppu(minSide: Float): Float = minSide / (40f * exp(alt - 2f))

    fun toScreen(ux: Float, uy: Float, w: Float, h: Float): Offset {
        val p = ppu(min(w, h))
        return Offset(w / 2f + (ux - camX) * p, h / 2f + (uy - camY) * p)
    }

    fun touched() {
        idle = 0f
        autopilot = null
    }

    /** Pinch: [zoom] > 1 flies down, < 1 flies up; keeps the point under the fingers in place. */
    fun pinch(zoom: Float, pan: Offset, centroid: Offset, w: Float, h: Float) {
        touched()
        val m = min(w, h)
        val p0 = ppu(m)
        val ux = camX + (centroid.x - w / 2f) / p0
        val uy = camY + (centroid.y - h / 2f) / p0
        alt = (alt - ln(zoom.coerceIn(0.5f, 2f))).coerceIn(0f, 9.5f)
        val p1 = ppu(m)
        camX = ux - (centroid.x - w / 2f) / p1 - pan.x / p1
        camY = uy - (centroid.y - h / 2f) / p1 - pan.y / p1
    }

    /** Tap on the map: fly to the city (or the world) under the finger. */
    fun tap(pos: Offset, w: Float, h: Float, touchRadius: Float) {
        touched()
        var best: CosmosCity? = null
        var bestD = touchRadius
        for (wd in worlds) for (c in wd.cities) {
            val s = toScreen(c.x, c.y, w, h)
            val d = hypot(s.x - pos.x, s.y - pos.y)
            if (d < bestD) {
                bestD = d
                best = c
            }
        }
        if (best == null) {
            val p = ppu(min(w, h))
            val ux = camX + (pos.x - w / 2f) / p
            val uy = camY + (pos.y - h / 2f) / p
            val world = worlds.minByOrNull { hypot(it.x - ux, it.y - uy) / it.r } ?: return
            best = world.cities.minByOrNull { hypot(it.x - ux, it.y - uy) }
        }
        autopilot = best
    }

    /** Returns true when it just landed in a different city. */
    fun step(dt: Float, touching: Boolean): Boolean {
        if (touching) {
            idle = 0f
            return false
        }
        idle += dt
        if (autopilot == null && alt > 0.05f && idle > 4f) {
            // autopilot: from far away, pick a random world; otherwise the nearest city
            autopilot = if (alt > 7f) {
                worlds.random().cities.random()
            } else {
                worlds.flatMap { it.cities }.minByOrNull { hypot(it.x - camX, it.y - camY) }
            }
        }
        val t = autopilot ?: return false
        val dx = t.x - camX
        val dy = t.y - camY
        val dist = hypot(dx, dy)
        val f = 1f - exp(-dt * 1.2f)
        camX += dx * f
        camY += dy * f
        // stay high while far away, come down as we get close
        val altTarget = (ln(1f + dist / 6f) * 1.1f).coerceIn(0f, 9.5f)
        alt += (altTarget - alt) * (1f - exp(-dt * 0.9f))
        if (alt < 0.03f && dist < 0.5f) {
            alt = 0f
            camX = t.x
            camY = t.y
            autopilot = null
            val changed = t !== current
            current = t
            if (changed) landedCount++
            return changed
        }
        return false
    }
}

private val STARS = Array(90) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) }

/** Draws the map / planets / space view. [alpha] fades it in over the lava. */
fun DrawScope.drawCosmos(cs: Cosmos, alpha: Float, t: Float) {
    if (alpha <= 0.01f) return
    val w = size.width
    val h = size.height
    val m = min(w, h)
    val p = cs.ppu(m)
    val space = ((cs.alt - 5f) / 2f).coerceIn(0f, 1f)

    // background: deep night land far below -> outer space
    drawRect(
        Brush.verticalGradient(
            listOf(
                Color(0xFF070816).copy(alpha = alpha),
                Color(0xFF120B2A).copy(alpha = alpha),
            )
        )
    )
    // twinkling stars (more of them out in space)
    for ((i, s) in STARS.withIndex()) {
        val tw = 0.5f + 0.5f * sin(t * (1f + s[2]) + i)
        val par = 0.02f * (1f + s[2])
        val sx = ((s[0] * w - cs.camX * p * par) % w + w) % w
        val sy = ((s[1] * h - cs.camY * p * par) % h + h) % h
        drawCircle(Color.White.copy(alpha = alpha * tw * (0.15f + 0.6f * space)), radius = 1f + s[2] * 1.5f, center = Offset(sx, sy))
    }

    for (wd in cs.worlds) {
        val c = cs.toScreen(wd.x, wd.y, w, h)
        val rr = wd.r * p
        if (c.x + rr * 1.3f < 0f || c.x - rr * 1.3f > w || c.y + rr * 1.3f < 0f || c.y - rr * 1.3f > h) continue
        // atmosphere glow + ocean
        val sea = Color.hsv(wd.hue, 0.55f, 0.35f + 0.15f * space)
        val glow = Color.hsv(wrapHue(wd.hue + 30f), 0.5f, 1f)
        drawCircle(
            Brush.radialGradient(listOf(glow.copy(alpha = 0.35f * alpha), Color.Transparent), center = c, radius = rr * 1.25f),
            radius = rr * 1.25f, center = c,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(sea.copy(alpha = alpha), Color.hsv(wd.hue, 0.6f, 0.15f).copy(alpha = alpha)),
                center = Offset(c.x - rr * 0.3f, c.y - rr * 0.3f),
                radius = rr * 1.4f,
            ),
            radius = rr, center = c,
        )
        // continents
        val land = Color.hsv(wrapHue(wd.hue + 80f), 0.35f, 0.28f)
        for (ct in wd.continents) {
            val cc = cs.toScreen(ct[0], ct[1], w, h)
            val cr = ct[2] * p
            if (cr < 0.5f) continue
            drawCircle(
                Brush.radialGradient(listOf(land.copy(alpha = alpha), land.copy(alpha = 0.6f * alpha), Color.Transparent), center = cc, radius = cr * 1.2f),
                radius = cr * 1.2f, center = cc,
            )
        }
        // city lights: a warm glow with a little cluster of dots when close
        for (city in wd.cities) {
            val s = cs.toScreen(city.x, city.y, w, h)
            if (s.x < -50f || s.x > w + 50f || s.y < -50f || s.y > h + 50f) continue
            val cr = max(2f, city.size * p)
            val warm = Color(0xFFFFD27A)
            val pulse = 0.8f + 0.2f * sin(t * 1.5f + city.seed)
            drawCircle(
                Brush.radialGradient(listOf(warm.copy(alpha = 0.55f * alpha * pulse), Color.Transparent), center = s, radius = cr * 2.5f + 6f),
                radius = cr * 2.5f + 6f, center = s,
            )
            if (cr > 6f) {
                val rnd = Random(city.seed)
                repeat(16) {
                    val a = rnd.nextFloat() * 6.283f
                    val d = sqrt(rnd.nextFloat()) * cr
                    drawCircle(warm.copy(alpha = alpha), radius = max(1f, cr * 0.06f), center = Offset(s.x + cos(a) * d, s.y + sin(a) * d))
                }
            } else {
                drawCircle(warm.copy(alpha = alpha), radius = max(1.2f, cr * 0.35f), center = s)
            }
            if (city === cs.current) {
                drawCircle(Color.White.copy(alpha = 0.5f * alpha * pulse), radius = cr * 1.2f + 4f, center = s, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
        }
    }
}
