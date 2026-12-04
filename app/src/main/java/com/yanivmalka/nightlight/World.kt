package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private fun rr(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

/**
 * A creature silhouette. Parts are circles (dx, dy, r, glow) in unit space, facing right (+x).
 * kind: 0 = sea creature swimming across, 1 = land animal walking on the ground, 2 = jellyfish drifting up.
 * foot = how far below the center the feet reach (unit space), for land animals.
 */
class CreatureTemplate(val parts: Array<FloatArray>, val kind: Int, val scaleMul: Float, val foot: Float = 0f) {
    /** Radius of the whole creature (unit space). */
    val reach: Float = parts.maxOf { kotlin.math.sqrt(it[0] * it[0] + it[1] * it[1]) + it[2] }
    /** Does it carry a little light (anglerfish lure, jellyfish)? */
    val hasBulb: Boolean = parts.any { it[3] > 0f }
}

private fun p(x: Float, y: Float, r: Float, glow: Float = 0f) = floatArrayOf(x, y, r, glow)

private val CREATURES = listOf(
    // whale
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.45f), p(-0.4f, 0.05f, 0.38f), p(0.4f, 0f, 0.4f), p(0.75f, 0.05f, 0.28f),
            p(-0.75f, 0f, 0.25f), p(-1.0f, -0.05f, 0.15f), p(-1.2f, -0.22f, 0.13f), p(-1.22f, 0.12f, 0.11f),
            p(0.15f, 0.4f, 0.12f),
        ), 0, 1.4f,
    ),
    // deep-sea anglerfish with a glowing lure
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.4f), p(0.3f, 0.05f, 0.33f), p(-0.3f, 0f, 0.3f), p(-0.6f, 0f, 0.18f),
            p(-0.8f, -0.2f, 0.14f), p(-0.8f, 0.2f, 0.14f), p(0.42f, -0.42f, 0.04f), p(0.55f, -0.58f, 0.04f),
            p(0.7f, -0.62f, 0.09f, 1f),
        ), 0, 1f,
    ),
    // small fish
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.3f), p(0.25f, 0f, 0.25f), p(-0.25f, 0f, 0.25f), p(-0.5f, 0f, 0.14f),
            p(-0.68f, -0.16f, 0.12f), p(-0.68f, 0.16f, 0.12f), p(0f, -0.3f, 0.1f),
        ), 0, 0.7f,
    ),
    // sea turtle
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.4f), p(-0.25f, 0f, 0.3f), p(0.25f, 0f, 0.3f), p(0.62f, -0.05f, 0.15f),
            p(0.3f, -0.38f, 0.13f), p(0.42f, -0.5f, 0.09f), p(0.3f, 0.38f, 0.13f), p(0.42f, 0.5f, 0.09f),
            p(-0.38f, -0.3f, 0.1f), p(-0.38f, 0.3f, 0.1f),
        ), 0, 1f,
    ),
    // octopus
    CreatureTemplate(
        arrayOf(
            p(0f, -0.35f, 0.38f), p(0f, -0.05f, 0.28f),
            p(-0.3f, 0.25f, 0.08f), p(-0.45f, 0.45f, 0.07f), p(-0.4f, 0.65f, 0.06f),
            p(-0.1f, 0.3f, 0.08f), p(-0.12f, 0.55f, 0.07f), p(-0.05f, 0.78f, 0.06f),
            p(0.1f, 0.3f, 0.08f), p(0.15f, 0.55f, 0.07f), p(0.1f, 0.78f, 0.06f),
            p(0.3f, 0.25f, 0.08f), p(0.45f, 0.45f, 0.07f), p(0.42f, 0.65f, 0.06f),
        ), 0, 1f,
    ),
    // jellyfish
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.35f), p(-0.25f, 0.08f, 0.22f), p(0.25f, 0.08f, 0.22f),
            p(-0.2f, 0.35f, 0.05f), p(-0.22f, 0.55f, 0.045f), p(-0.2f, 0.75f, 0.04f),
            p(0f, 0.35f, 0.05f), p(0.02f, 0.6f, 0.045f), p(0f, 0.85f, 0.04f),
            p(0.2f, 0.35f, 0.05f), p(0.22f, 0.55f, 0.045f), p(0.2f, 0.75f, 0.04f),
            p(0f, -0.05f, 0.12f, 1f),
        ), 2, 0.9f,
    ),
    // elephant
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.5f), p(-0.35f, 0f, 0.42f), p(0.3f, -0.05f, 0.42f), p(0.75f, -0.25f, 0.3f),
            p(0.58f, -0.22f, 0.26f), p(1.0f, 0f, 0.1f), p(1.05f, 0.22f, 0.09f), p(1.02f, 0.42f, 0.08f),
            p(-0.45f, 0.5f, 0.13f), p(-0.45f, 0.72f, 0.13f), p(-0.15f, 0.5f, 0.13f), p(-0.15f, 0.72f, 0.13f),
            p(0.25f, 0.5f, 0.13f), p(0.25f, 0.72f, 0.13f), p(0.5f, 0.45f, 0.13f), p(0.5f, 0.7f, 0.13f),
            p(-0.88f, -0.05f, 0.05f), p(-0.95f, 0.1f, 0.04f),
        ), 1, 1.2f, foot = 0.85f,
    ),
    // duck, paddling by
    CreatureTemplate(
        arrayOf(
            p(0f, 0.2f, 0.42f), p(-0.33f, 0.24f, 0.33f), p(0.3f, 0.25f, 0.33f), p(-0.58f, 0.05f, 0.2f),
            p(-0.75f, -0.1f, 0.12f), p(0.38f, -0.1f, 0.18f), p(0.46f, -0.36f, 0.26f), p(0.76f, -0.3f, 0.11f),
            p(0.88f, -0.28f, 0.07f),
        ), 0, 0.9f,
    ),
    // giraffe
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.33f), p(-0.3f, 0f, 0.28f), p(0.3f, -0.05f, 0.28f),
            p(0.45f, -0.38f, 0.12f), p(0.55f, -0.66f, 0.11f), p(0.65f, -0.94f, 0.1f), p(0.72f, -1.2f, 0.1f),
            p(0.86f, -1.32f, 0.13f), p(1.02f, -1.27f, 0.08f), p(0.8f, -1.52f, 0.04f), p(0.9f, -1.5f, 0.04f),
            p(-0.35f, 0.42f, 0.08f), p(-0.35f, 0.75f, 0.07f), p(-0.35f, 1.05f, 0.07f),
            p(-0.12f, 0.42f, 0.08f), p(-0.12f, 0.75f, 0.07f), p(-0.12f, 1.05f, 0.07f),
            p(0.15f, 0.42f, 0.08f), p(0.15f, 0.75f, 0.07f), p(0.15f, 1.05f, 0.07f),
            p(0.35f, 0.4f, 0.08f), p(0.35f, 0.73f, 0.07f), p(0.35f, 1.03f, 0.07f),
            p(-0.6f, -0.1f, 0.04f), p(-0.68f, 0.05f, 0.04f),
        ), 1, 1.1f, foot = 1.12f,
    ),
    // firefly with a glowing tail
    CreatureTemplate(
        arrayOf(
            p(0f, 0f, 0.2f), p(0.24f, -0.03f, 0.13f), p(-0.06f, -0.24f, 0.16f), p(0.1f, -0.26f, 0.13f),
            p(0.34f, -0.16f, 0.03f), p(0.4f, -0.22f, 0.03f),
            p(-0.3f, 0.06f, 0.15f, 1f),
        ), 0, 0.6f,
    ),
)

private val LIGHT_CREATURES = CREATURES.filter { it.hasBulb }

class Swimmer(
    val t: CreatureTemplate,
    var x: Float,
    var y: Float,
    val scale: Float,
    val dir: Float,
    val speed: Float,
    val bob: Float,
) {
    // glowing light (anglerfish lure, jellyfish): touch it to change color, grow, and finally fade
    var glowHue = 0f
    var glowScale = 1f
    var glowTarget = 1f
    var glowTaps = 0
    var glowAlpha = 1f
    /** Chased away by a light shield: extra speed that fades out. */
    var fleeX = 0f
    var fleeY = 0f
    /** Held by a finger. */
    var held = false
    /** A dark creature lights up when touched, and goes dark again with the next touch. */
    var litOn = false
    var lit = 0f
    var tapCount = 0
    var lastTap = -10f
    /** Its little bulb was touched: a strong light shines on it (seconds left), with a light shield. */
    var light = 0f
    var lightMax = 1f
    var shield = 0f
    val shieldR get() = t.reach * scale * 1.15f
}

/**
 * Something in the city that the child can light up with a touch: in the light the dark
 * shadow shows what it really is (a tree, a crane, a person...), and after a while it goes dark again.
 */
open class Lightable {
    var litOn = false
    /** 0..1, follows [litOn] softly. */
    var lit = 0f
    /** Seconds until the light goes out by itself. */
    var litLeft = 0f

    fun toggleLight() {
        litOn = !litOn
        litLeft = if (litOn) 45f else 0f
    }

    fun stepLight(dt: Float) {
        if (litOn) {
            litLeft -= dt
            if (litLeft <= 0f) litOn = false
        }
        val target = if (litOn) 1f else 0f
        // switches on quickly, goes dark slowly (no sudden darkness)
        lit += (target - lit) * min(1f, dt * (if (litOn) 3f else 0.6f))
        if (!litOn && lit < 0.005f) lit = 0f
    }
}

/**
 * Something in the background city: 0 tree, 1 house, 2 building (crane), 3 stone tower (workers).
 * For buildings [built] counts half-floor panels; for towers it counts stones.
 */
class WorldItem(val kind: Int, var x: Float, val width: Float, val height: Float, val floors: Int) : Lightable() {
    var grow = 0f
    var built = 0
    val seed = Random.nextInt(1000)
    var fruits = 0
    var fruitTimer = rr(3f, 7f)
    var pickerComing = false
    val target get() = if (kind == 2) floors * 2 else floors
}

class Crane(var x: Float, var homeX: Float, val target: WorldItem, val fromLeft: Boolean) : Lightable() {
    var state = 0 // 0 driving in, 1 working, 2 driving away
    var hookT = 0f // 0..1 one lift cycle: down to the truck, lift, swing round, lower onto the building
    var truck: Truck? = null
    var carrying = false
}

/** Delivery truck bringing building panels for the crane. */
class Truck(var x: Float, var parkX: Float, val dir: Float) : Lightable() {
    var state = 0 // 0 arriving, 1 parked, 2 leaving
    var load = 3
}

/** A little construction worker with a hard hat. */
class Worker(var x: Float, var dir: Float, val speed: Float, var minX: Float, var maxX: Float) : Lightable() {
    var step = Random.nextFloat() * 6.283f
    var leaving = false
    var job = 0 // 0 wander, 1 walk to stone pile, 2 carry stone to tower, 3 go climb
    var carrying = false
    var lift = 0f // height above ground while climbing
    var waving = false
    // fruit pickers
    var picker = false
    var tree: WorldItem? = null
    var basket = 0
    var pickTimer = 0f
    /** Unloading a delivery truck for this crane (job 6). */
    var crane: Crane? = null
}

/** A drifting cloud. kind: 0 puff, 1 happy face, 2 the child's name. */
class Cloud(var x: Float, var y: Float, val size: Float, val kind: Int, val text: String = "") {
    var age = 0f
    var vx = 0f
    var vy = 0f
    /** Seconds before this cloud starts to appear (words of a name appear one after another). */
    var delay = 0f
    /** Letters shown so far: names are written letter by letter. */
    val shown: String
        get() = if (kind != 2) text else text.take(((age - 1f) / 0.7f).toInt().coerceIn(1, text.length))
    val life = if (kind == 2) 28f else 24f
    val speed = rr(0.012f, 0.025f) * (if (Random.nextBoolean()) 1f else -1f)
    val puffs = Array(Random.nextInt(6, 10)) {
        floatArrayOf(rr(-1f, 1f), rr(-0.3f, 0.15f), rr(0.35f, 0.6f))
    }
    /** 1 = whole puff, 0 = a light shield punched a hole through it (it slowly closes again). */
    val holes = FloatArray(puffs.size) { 1f }
}

/** A flock of birds: starts far away (small), comes closer and flies past in front of the screen. */
class Flock(val fromLeft: Boolean, n: Int) {
    var t = 0f
    val dur = rr(12f, 16f)
    val birds = Array(n) { i ->
        val row = (i + 1) / 2
        val side = if (i % 2 == 0) 1f else -1f
        floatArrayOf(-row * 1.4f + rr(-0.3f, 0.3f), row * 0.7f * side + rr(-0.2f, 0.2f), Random.nextFloat() * 6.283f)
    }
}

/** Workers build a stone tower by hand, one climbs it, waves, and climbs down. */
class TowerJob(val item: WorldItem, var pileX: Float) {
    val crew = ArrayList<Worker>()
    var climbState = 0 // 0 building, 1 climbing up, 2 waving on top, 3 climbing down, 4 done
    var climbT = 0f
}

val DEFAULT_SKY_WORDS = listOf("לילה טוב", "חלומות מתוקים", "אוהבים אותך", "שינה מתוקה", "מחר יום חדש", "לילה רגוע")

class WorldSim {
    var w = 0f
    var h = 0f
    var density = 1f
    val swimmers = ArrayList<Swimmer>()
    val items = ArrayList<WorldItem>()
    val workers = ArrayList<Worker>()
    val cranes = ArrayList<Crane>()
    var tower: TowerJob? = null
    private var clock = 0f
    private var swimTimer = 4f
    private var buildTimer = 3f
    private var lastTouch = -1000f

    // sky: day/night, clouds, birds
    val clouds = ArrayList<Cloud>()
    val flocks = ArrayList<Flock>()
    var childName = ""
    /** Also write kind words in the sky ("לילה טוב", "חלומות מתוקים"...). */
    var goodWords = false
    /** Kind words written in the sky (editable as tags in the menu). */
    var kindWords: List<String> = DEFAULT_SKY_WORDS

    /** The words for the next sky message: the names, sometimes with a kind word. */
    private fun nameWords(): List<String> {
        val names = childName.split(',', '،', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        if (goodWords && kindWords.isNotEmpty() && (names.isEmpty() || Random.nextFloat() < 0.6f)) out += kindWords.random().split(' ').filter { it.isNotBlank() }
        out += names.flatMap { it.split(' ').filter { p -> p.isNotBlank() } }
        return out.take(6)
    }

    /** Writes words one after another, near each other but not in a straight line. */
    private fun spawnWords(words: List<String>, m: Float) {
        if (words.isEmpty()) return
        val baseX = w * rr(0.3f, 0.7f)
        val baseY = h * rr(0.18f, 0.3f)
        var delay = 0f
        words.forEachIndexed { i, word ->
            val dx = (if (i % 2 == 0) -1f else 1f) * w * rr(0.05f, 0.18f) * (if (i == 0) 0f else 1f)
            val dy = i * h * 0.075f + rr(-0.02f, 0.02f) * h
            val c = Cloud(baseX + dx, baseY + dy, m * 0.17f, 2, word)
            c.delay = delay
            clouds += c
            delay += 0.9f + word.length * 0.7f
        }
    }

    // searchlights from the city at night
    val beams = ArrayList<FloatArray>() // (x, phase, speed)
    private var beamTimer = rr(10f, 20f)
    private var beamLeft = 0f
    /** 0..1 fade of the searchlights (they show up rarely and only for a short while). */
    var beamFade = 0f
        private set
    /** 0..1 position in the day; 0.25 = noon, 0.75 = midnight. */
    var dayPhase = 0.6f
        private set
    private var cloudTimer = 2f
    private var flockTimer = 25f
    private var nameTimer = 6f
    private var faceTimer = 25f
    private var pickerCooldown = 8f
    /** 1 = full day, 0 = night. */
    val dayness: Float
        get() {
            val v = 0.5f + 0.5f * sin(dayPhase * 6.2832f)
            return (v * v * (3f - 2f * v))
        }

    /** City camera: zooms out as the city grows (1 = normal, smaller = see more). */
    var scale = 1f
        private set
    private var targetScale = 1f
    /** Logical width of the city at the current zoom. */
    val cityW get() = if (scale > 0f) w / scale else w

    // Camera looking at a wide, endless horizon: it slowly moves towards the city and sideways now and then.
    /** Magnification of the camera as seen on screen (<1 = wider horizon, >1 = closer to the city). */
    var camZoom = 0.9f
        private set
    /** The camera's resting zoom (without the zoom-out while the city is moving). */
    private var baseZoom = 0.9f
    /** 0..1 how far the camera has pulled back because the child is moving the city. */
    private var moveOut = 0f
    /** The resting zoom from before the child started moving the city, and where the move started. */
    private var zoomBeforeMove = -1f
    private var moveStartX = 0f
    /** The world x at the middle of the screen. The land goes on forever in both directions. */
    var camX = 0f
        private set
    private var camZoomTarget = 1.2f
    private var camXTarget = 0f
    private var camTimer = rr(10f, 20f)
    private var camVel = 0f
    private var flingLeft = 0f
    private var dragging = false
    /** Seconds the camera has been standing still (then the land comes alive and the city grows). */
    var still = 0f
        private set

    val viewW get() = w / camZoom
    val viewL get() = camX - viewW / 2f
    val viewR get() = camX + viewW / 2f

    /** Dragging the city: it moves with the finger. [dx] in screen pixels. */
    fun dragCity(dx: Float) {
        if (zoomBeforeMove < 0f) {
            zoomBeforeMove = camZoomTarget
            moveStartX = camX
        }
        dragging = true
        camVel = 0f
        camX -= dx / camZoom
        camXTarget = camX
        still = 0f
        lastTouch = clock
    }

    /** Letting go: the city keeps sliding for a while, then slows down and stops. [vx] in pixels per second. */
    fun flingCity(vx: Float) {
        dragging = false
        camVel = (-vx / camZoom).coerceIn(-w * 3f, w * 3f)
        flingLeft = rr(1.2f, 2.8f)
        camTimer = rr(12f, 22f)
    }

    private fun stepCamera(dt: Float) {
        // dreamy drift: now closer, now farther; now to new land, now back to the city
        camTimer -= dt
        if (camTimer <= 0f && !dragging && camVel == 0f) {
            camTimer = rr(16f, 32f)
            camZoomTarget = if (Random.nextFloat() < 0.35f) rr(0.75f, 0.95f) else rr(1.05f, 1.6f)
            val r = Random.nextFloat()
            camXTarget = when {
                r < 0.35f -> camX + (if (Random.nextBoolean()) 1f else -1f) * w * rr(0.5f, 1.4f) // new land
                r < 0.75f && items.isNotEmpty() -> items.random().x
                else -> camX + w * rr(-0.3f, 0.3f)
            }
        }
        baseZoom += (camZoomTarget - baseZoom) * min(1f, dt * 0.07f)
        val before = camX
        if (!dragging) {
            if (camVel != 0f) {
                // a slide that goes on for a moment, then slows down and stops
                if (flingLeft > 0f) {
                    flingLeft -= dt
                    camVel *= exp(-0.25f * dt)
                } else {
                    camVel *= exp(-1.6f * dt)
                }
                camX += camVel * dt
                if (abs(camVel) < w * 0.004f) camVel = 0f
                camXTarget = camX
            } else {
                camX += (camXTarget - camX) * min(1f, dt * 0.12f)
            }
        }
        val moving = dragging || abs(camX - before) > w * 0.01f * dt
        still = if (moving) 0f else still + dt

        // While the child moves the city the camera slowly pulls back to show more of the land;
        // once it stops, it slowly comes back in.
        val userMoving = dragging || camVel != 0f
        moveOut = if (userMoving) min(1f, moveOut + dt * 0.45f) else max(0f, moveOut - dt * 0.3f)
        if (!userMoving && zoomBeforeMove > 0f && still > 0.6f) {
            camZoomTarget = if (abs(camX - moveStartX) < w * 0.5f) zoomBeforeMove else contextZoom()
            camTimer = max(camTimer, rr(14f, 24f))
            zoomBeforeMove = -1f
        }
        val ease = moveOut * moveOut * (3f - 2f * moveOut)
        camZoom = baseZoom * (1f - 0.38f * ease)
    }

    /**
     * How close the camera should be at the place where it stopped:
     * lots of things there = a little farther back to see them all; a few = closer, to see them well.
     */
    private fun contextZoom(): Float {
        val half = w / 1.1f / 2f
        val n = items.count { it.x + it.width > camX - half && it.x < camX + half } +
            cranes.count { abs(it.x - camX) < half } + workers.count { abs(it.x - camX) < half } / 2
        return when {
            n == 0 -> rr(0.95f, 1.05f) // empty land: things will soon grow here
            n <= 3 -> rr(1.3f, 1.5f)
            n <= 7 -> rr(1.05f, 1.25f)
            else -> rr(0.8f, 0.92f)
        }
    }

    /**
     * A light shield at ([x], [y]) with radius [r]: creatures run away from it
     * and it punches holes through clouds.
     */
    fun repel(x: Float, y: Float, r: Float, dt: Float, self: Swimmer? = null) {
        val m = min(w, h)
        for (s in swimmers) {
            if (s === self || s.held) continue
            val near = s.t.parts.any { pt ->
                val px = s.x + pt[0] * s.scale * s.dir
                val py = s.y + pt[1] * s.scale
                hypotF(px - x, py - y) < r + pt[2] * s.scale
            }
            if (near) {
                val dx = s.x - x
                val dy = s.y - y
                val d = hypotF(dx, dy).coerceAtLeast(1f)
                s.fleeX += dx / d * m * 4f * dt
                s.fleeY += dy / d * m * 4f * dt
            }
        }
        for (c in clouds) {
            if (c.delay > 0f) continue
            if (c.kind == 2) {
                if (abs(c.y - y) < r + c.size * 0.5f && abs(c.x - x) < r + c.size * c.text.length * 0.4f) {
                    val dx = c.x - x
                    val dy = c.y - y
                    val d = hypotF(dx, dy).coerceAtLeast(1f)
                    c.vx += dx / d * m * 2f * dt
                    c.vy += dy / d * m * 2f * dt
                }
                continue
            }
            for (i in c.puffs.indices) {
                val pf = c.puffs[i]
                if (hypotF(c.x + pf[0] * c.size - x, c.y + pf[1] * c.size - y) < r + pf[2] * c.size * 0.5f) {
                    c.holes[i] = max(0f, c.holes[i] - dt * 6f)
                }
            }
        }
    }

    /** How present the dream world is (0..1): grows while you play, fades like a dream when you stop. */
    var presence = 0f
        private set

    val groundY get() = h * 0.9f
    val floorH get() = h * 0.035f
    val stoneH get() = h * 0.02f

    fun touched() {
        lastTouch = clock
    }

    fun ensure(width: Float, height: Float, dens: Float) {
        density = dens
        if (width != w || height != h) {
            w = width
            h = height
            camX = w / 2f
            camXTarget = camX
            camVel = 0f
            swimmers.clear()
            clearWorld()
        }
    }

    /** Landed in a new city (dream travel): start a fresh neighborhood. */
    fun newPlace() {
        clearWorld()
        clouds.clear()
        lastTouch = clock
    }

    private fun clearWorld() {
        items.clear()
        workers.clear()
        cranes.clear()
        tower = null
        scale = 1f
        targetScale = 1f
    }

    /** World x of a point on the screen (the city is drawn scaled around the ground line). */
    fun worldX(sx: Float) = camX + (sx - w / 2f) / camZoom
    fun worldY(sy: Float) = groundY + (sy - groundY) / camZoom
    fun screenX(wx: Float) = w / 2f + (wx - camX) * camZoom
    fun screenY(wy: Float) = groundY + (wy - groundY) * camZoom

    /** Crane mast top (world y), the same as it is drawn. */
    fun mastTop(c: Crane) = min(groundY - h * 0.45f, groundY - c.target.height - h * 0.08f)
    val workerH get() = h * 0.045f

    /**
     * A touch on something in the city (a person, a truck, a crane, a tree, a bush, a house...):
     * it lights up so the child can see what the dark shape really is. Touching it again turns it off.
     * Returns true if something was touched.
     */
    fun lightAt(pos: Offset, slop: Float): Boolean {
        if (presence < 0.3f) return false
        val x = worldX(pos.x)
        val y = worldY(pos.y)
        val s = slop / camZoom
        val gy = groundY
        if (y > gy + s) return false
        val wh = workerH
        workers.firstOrNull { k ->
            abs(k.x - x) < wh * 0.3f + s && y > gy - k.lift - wh - s && y < gy - k.lift + s
        }?.let { it.toggleLight(); lastTouch = clock; return true }
        for (c in cranes) {
            c.truck?.let { t ->
                val len = c.target.width * 1.1f
                if (abs(t.x - x) < len / 2f + s && y > gy - len * 0.35f - s) {
                    t.toggleLight(); lastTouch = clock; return true
                }
            }
        }
        // the smallest thing under the finger wins (a bush in front of a building)
        var best: Lightable? = null
        var bestArea = Float.MAX_VALUE
        for (it in items) {
            val top = when (it.kind) {
                2 -> gy - it.height * it.built / it.target.coerceAtLeast(1)
                3 -> gy - stoneH * it.built - it.width * 0.6f
                4 -> gy - it.width * 0.6f * it.grow
                1 -> gy - it.height * 1.05f * it.grow
                else -> gy - it.height * 1.1f * it.grow
            }
            val l = if (it.kind == 4) it.x - it.width * 0.15f else it.x - it.width * 0.08f
            val r = if (it.kind == 4) it.x + it.width * 1.15f else it.x + it.width * 1.08f
            if (x > l - s && x < r + s && y > top - s && y < gy + s) {
                val area = (r - l) * (gy - top)
                if (area < bestArea) {
                    bestArea = area
                    best = it
                }
            }
        }
        for (c in cranes) {
            val mt = mastTop(c)
            val mw = max(4f, w * 0.018f)
            if (abs(c.x - x) < mw * 1.6f + s && y > mt - mw * 2.5f - s) {
                val area = mw * 3.2f * (gy - mt)
                if (area < bestArea) {
                    bestArea = area
                    best = c
                }
            }
        }
        val b = best ?: return false
        b.toggleLight()
        lastTouch = clock
        return true
    }

    fun step(dt: Float, creatures: Boolean, building: Boolean) {
        if (w <= 0f) return
        clock += dt
        for (it in items) it.stepLight(dt)
        for (k in workers) k.stepLight(dt)
        for (c in cranes) {
            c.stepLight(dt)
            c.truck?.stepLight(dt)
        }
        stepCreatures(dt, creatures, building)
        stepCreatureShields(dt)
        stepWind(dt)
        stepSky(dt, creatures)
        stepCamera(dt)

        // the dream world: appears while you play, fades away ~1 minute after the last touch
        val alive = building && clock - lastTouch < 60f
        presence = if (alive) min(1f, presence + dt / 3f) else max(0f, presence - dt / 15f)
        if (presence <= 0f && !alive && items.isNotEmpty()) clearWorld()
        if (presence <= 0f) return

        if (alive && presence > 0.3f) {
            buildTimer -= dt
            // when the camera stops on empty land, things start growing and building right away
            if (still > 1.2f && items.count { it.x + it.width > viewL && it.x < viewR } < 9) buildTimer = min(buildTimer, rr(1.2f, 2.5f))
            if (buildTimer <= 0f) {
                buildTimer = rr(6f, 12f)
                addSomething()
            }
        }
        val fast = if (still > 1.2f) 3f else 1f
        for (it in items) {
            if (it.kind == 0 && it.grow >= 1f && it.fruits < 6) {
                it.fruitTimer -= dt
                if (it.fruitTimer <= 0f) {
                    it.fruits++
                    it.fruitTimer = rr(2f, 4f)
                }
            }
            when (it.kind) {
                0 -> it.grow = min(1f, it.grow + dt * fast / 10f)
                1 -> it.grow = min(1f, it.grow + dt / 5f)
                4 -> it.grow = min(1f, it.grow + dt * fast / 3f)
                else -> it.grow = 1f
            }
        }
        for (c in cranes.toList()) {
            stepCrane(c, dt)
            stepTruck(c, dt)
        }
        backCraneAngle += dt * 0.15f
        stepTower(dt)
        stepPickers(dt)
        stepWorkers(dt)
    }

    private fun stepSky(dt: Float, creatures: Boolean) {
        dayPhase = (dayPhase + dt / 150f) % 1f // a whole day every 2.5 minutes
        val m = min(w, h)
        // ordinary clouds only while the dream world is there
        if (presence > 0.2f) {
            cloudTimer -= dt
            if (cloudTimer <= 0f) {
                cloudTimer = rr(6f, 12f)
                if (clouds.count { it.kind == 0 } < 5) clouds += Cloud(w * rr(0.05f, 0.95f), h * rr(0.08f, 0.35f), m * rr(0.1f, 0.18f), 0)
            }
        }
        if (creatures) {
            faceTimer -= dt
            if (faceTimer <= 0f) {
                faceTimer = rr(35f, 60f)
                clouds += Cloud(w * rr(0.25f, 0.75f), h * rr(0.15f, 0.4f), m * 0.16f, 1)
            }
            if (childName.isNotBlank() || goodWords) {
                nameTimer -= dt
                if (nameTimer <= 0f) {
                    nameTimer = rr(45f, 75f)
                    if (clouds.none { it.kind == 2 }) spawnWords(nameWords(), m)
                }
            }
            flockTimer -= dt
            if (flockTimer <= 0f) {
                flockTimer = rr(40f, 70f)
                if (flocks.isEmpty()) flocks += Flock(Random.nextBoolean(), Random.nextInt(5, 10))
            }
        }
        // searchlights: a few beams sweeping the night sky from the city
        if (beamLeft > 0f) {
            beamLeft -= dt
            beamFade = min(1f, beamFade + dt)
        } else {
            beamFade = max(0f, beamFade - dt * 0.7f)
            if (beamFade <= 0f) beams.clear()
            if (presence > 0.3f && dayness < 0.55f) {
                beamTimer -= dt
                if (beamTimer <= 0f) {
                    beamTimer = rr(18f, 35f) // often, so the night is full of friendly lights
                    beamLeft = rr(10f, 16f)
                    beams.clear()
                    repeat(Random.nextInt(1, 3)) { beams += floatArrayOf(w * rr(0.15f, 0.85f), rr(0f, 6.28f), rr(0.15f, 0.3f)) }
                }
            }
        }

        val ci = clouds.iterator()
        while (ci.hasNext()) {
            val c = ci.next()
            if (c.delay > 0f) {
                c.delay -= dt
                continue
            }
            c.age += dt
            for (i in c.holes.indices) if (c.holes[i] < 1f) c.holes[i] = min(1f, c.holes[i] + dt * 0.25f)
            c.x += c.speed * w * dt + c.vx * dt
            c.y += c.vy * dt
            val cd = exp(-1.5f * dt) // like drifting in water
            c.vx *= cd
            c.vy *= cd
            if (c.age >= c.life || c.x < -w * 0.8f || c.x > w * 1.8f || c.y < -h * 0.5f || c.y > h * 1.5f) ci.remove()
        }
        val fi = flocks.iterator()
        while (fi.hasNext()) {
            val f = fi.next()
            f.t += dt
            if (f.t >= f.dur) fi.remove()
        }
    }

    /** Fruit pickers walk to a tree full of fruit and fill their baskets. */
    /**
     * Tap pops a passing creature (duck, giraffe, whale...) or a cloud.
     * Returns the circles (x, y, r) it was made of, so they can burst into bubbles.
     */
    /**
     * Touching a dark creature: it lights up; touching again turns it off;
     * quick taps one after another (3) pop it. Returns 0 = missed, 1 = lit/unlit, 2 = popped (see [lastPopped]).
     */
    fun tapCreature(pos: Offset, slop: Float): Int {
        val si = swimmers.iterator()
        while (si.hasNext()) {
            val s = si.next()
            val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
            val parts = s.t.parts.map { pt ->
                floatArrayOf(s.x + pt[0] * s.scale * s.dir, s.y + bobY + pt[1] * s.scale, pt[2] * s.scale)
            }
            if (parts.any { hypotF(it[0] - pos.x, it[1] - pos.y) < it[2] + slop }) {
                s.tapCount = if (clock - s.lastTap < 0.45f) s.tapCount + 1 else 1
                s.lastTap = clock
                if (s.tapCount >= 3) {
                    si.remove()
                    lastPopped = parts
                    return 2
                }
                s.litOn = !s.litOn
                return 1
            }
        }
        return 0
    }

    /** The circles of the creature that was just popped, to burst into bubbles. */
    var lastPopped: List<FloatArray> = emptyList()
        private set

    fun popAt(pos: Offset, slop: Float): List<FloatArray>? {
        val ci = clouds.iterator()
        while (ci.hasNext()) {
            val c = ci.next()
            val hit = if (c.kind == 2) {
                abs(c.y - pos.y) < c.size * 0.8f && abs(c.x - pos.x) < c.size * c.text.length * 0.5f + slop
            } else {
                c.puffs.any { pf -> hypotF(c.x + pf[0] * c.size - pos.x, c.y + pf[1] * c.size - pos.y) < pf[2] * c.size + slop }
            }
            if (hit) {
                ci.remove()
                return if (c.kind == 2) {
                    List(c.text.length.coerceAtLeast(1) * 3) { i ->
                        val n = c.text.length.coerceAtLeast(1) * 3
                        floatArrayOf(c.x + (i - n / 2f) * c.size * 0.18f, c.y - c.size * 0.3f, c.size * 0.25f)
                    }
                } else c.puffs.map { pf -> floatArrayOf(c.x + pf[0] * c.size, c.y + pf[1] * c.size, pf[2] * c.size) }
            }
        }
        return null
    }

    private fun hypotF(x: Float, y: Float) = kotlin.math.sqrt(x * x + y * y)

    /** Touching a creature's little light: it changes color and grows; the 4th touch makes it fade away. */
    fun touchGlow(pos: Offset, slop: Float): Boolean {
        for (s in swimmers) {
            if (s.glowAlpha <= 0.05f) continue
            val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
            for (pt in s.t.parts) {
                if (pt[3] <= 0f) continue
                val gx = s.x + pt[0] * s.scale * s.dir
                val gy = s.y + bobY + pt[1] * s.scale
                if (hypotF(gx - pos.x, gy - pos.y) < pt[2] * s.scale * 3f * s.glowScale + slop) {
                    // the bulb shines strongly on the creature, and a light shield grows around it
                    s.glowHue += rr(40f, 90f)
                    s.lightMax = rr(5f, 9f)
                    s.light = s.lightMax
                    s.shield = s.lightMax
                    s.glowTarget = 1.6f
                    return true
                }
            }
        }
        return false
    }

    /** A creature under the finger (to pick up and throw), or null. */
    fun swimmerAt(pos: Offset, slop: Float): Swimmer? {
        for (s in swimmers.asReversed()) {
            val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
            val hit = s.t.parts.any { pt ->
                hypotF(s.x + pt[0] * s.scale * s.dir - pos.x, s.y + bobY + pt[1] * s.scale - pos.y) < pt[2] * s.scale * (if (pt[3] > 0f) 3f else 1f) + slop
            }
            if (hit) return s
        }
        return null
    }

    fun moveSwimmer(s: Swimmer, d: Offset) {
        s.held = true
        s.x += d.x
        s.y += d.y
        lastTouch = clock
    }

    /** Let go of a creature: it flies on with the finger's speed and slows down. */
    fun throwSwimmer(s: Swimmer, vx: Float, vy: Float) {
        s.held = false
        val m = min(w, h)
        s.fleeX = vx.coerceIn(-m * 5f, m * 5f)
        s.fleeY = vy.coerceIn(-m * 5f, m * 5f)
    }

    /** Shaking rolls the clouds (and passing creatures) off the screen. */
    fun shake(dir: Offset, strength: Float) {
        val m = min(w, h)
        for (c in clouds) {
            c.vx += dir.x * m * 1f * strength
            c.vy += dir.y * m * 1f * strength
        }
        for (s in swimmers) {
            s.x += dir.x * m * 0.3f * strength
            s.y += dir.y * m * 0.3f * strength
        }
    }

    private fun stepPickers(dt: Float) {
        pickerCooldown -= dt
        if (pickerCooldown > 0f) return
        pickerCooldown = rr(4f, 8f)
        if (workers.count { it.picker } >= 3) return
        val tree = items.filter { it.kind == 0 && it.fruits >= 2 && !it.pickerComing }.randomOrNull() ?: return
        tree.pickerComing = true
        val fromLeft = tree.x + tree.width / 2f < camX // come from the nearest side
        val k = Worker(
            if (fromLeft) viewL - w * 0.05f else viewR + w * 0.05f,
            if (fromLeft) 1f else -1f,
            cityW * rr(0.06f, 0.08f),
            tree.x,
            tree.x + tree.width,
        )
        k.picker = true
        k.tree = tree
        k.job = 4
        workers += k
    }

    private fun shiftAll(d: Float) {
        if (d == 0f) return
        items.forEach { it.x += d }
        workers.forEach {
            it.x += d
            it.minX += d
            it.maxX += d
        }
        for (c in cranes) {
            c.x += d
            c.homeX += d
            c.truck?.let {
                it.x += d
                it.parkX += d
            }
        }
        tower?.let { it.pileX += d }
    }

    private fun stepCreatures(dt: Float, creatures: Boolean, building: Boolean) {
        val m = min(w, h)
        if (creatures) {
            swimTimer -= dt
            if (swimTimer <= 0f) {
                swimTimer = rr(10f, 20f)
                spawnCreature(building && presence > 0.3f)
            }
        }
        val iter = swimmers.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            s.glowScale += (s.glowTarget - s.glowScale) * min(1f, dt * 4f)
            if (s.held) continue
            s.lit += ((if (s.litOn) 1f else 0f) - s.lit) * min(1f, dt * 3f)
            if (s.light > 0f) {
                s.light = max(0f, s.light - dt)
                if (s.light <= 0f) s.glowTarget = 1f
            }
            if (s.shield > 0f) s.shield = max(0f, s.shield - dt)
            if (s.fleeX != 0f || s.fleeY != 0f) {
                // like a balloon: floats a little, and bounces off the screen edges at the same angle
                s.x += s.fleeX * dt
                s.y += s.fleeY * dt
                val fd = exp(-0.7f * dt)
                s.fleeX *= fd
                s.fleeY *= fd
                val edge = s.t.reach * s.scale * 0.8f
                if (s.x < edge && s.fleeX < 0f) s.fleeX = -s.fleeX * 0.85f
                if (s.x > w - edge && s.fleeX > 0f) s.fleeX = -s.fleeX * 0.85f
                if (s.y < edge && s.fleeY < 0f) s.fleeY = -s.fleeY * 0.85f
                if (s.y > h - edge && s.fleeY > 0f) s.fleeY = -s.fleeY * 0.85f
                if (abs(s.fleeX) + abs(s.fleeY) < m * 0.03f) {
                    s.fleeX = 0f
                    s.fleeY = 0f
                }
                continue
            }
            if (s.t.kind == 2) {
                s.y -= s.speed * 0.5f * dt
                s.x += sin(clock * 0.5f + s.bob) * m * 0.01f * dt
                if (s.y < -s.scale * 2f) iter.remove()
            } else {
                s.x += s.dir * s.speed * dt
                if (s.x < -s.scale * 2.5f || s.x > w + s.scale * 2.5f) iter.remove()
            }
        }
    }

    // Now and then a wind blows across the screen
    private var windTimer = rr(30f, 60f)
    private var windT = 0f
    private var windDur = 0f
    private var windDir = 1f
    /** Sideways push of the wind right now, in pixels per second² (0 = calm). */
    var windForce = 0f
        private set
    /** Wind streaks: (x, y, length, age, life). */
    val streaks = ArrayList<FloatArray>()

    private fun stepWind(dt: Float) {
        val m = min(w, h)
        if (windDur <= 0f) {
            windTimer -= dt
            if (windTimer <= 0f) {
                windTimer = rr(45f, 100f)
                windDur = rr(6f, 11f)
                windT = 0f
                windDir = if (Random.nextBoolean()) 1f else -1f
            }
            windForce = 0f
        } else {
            windT += dt
            val env = sin((windT / windDur).coerceIn(0f, 1f) * 3.1416f)
            // gusts inside the wind
            val gust = 0.75f + 0.25f * sin(windT * 2.3f) * sin(windT * 0.9f + 1f)
            windForce = windDir * env * gust * m * 0.7f
            if (windT >= windDur) windDur = 0f
            if (Random.nextFloat() < env * dt * 9f) {
                streaks += floatArrayOf(
                    if (windDir > 0) rr(-0.3f, 0.6f) * w else rr(0.4f, 1.3f) * w,
                    h * rr(0.05f, 0.85f), m * rr(0.12f, 0.3f), 0f, rr(1.2f, 2.2f),
                )
            }
            for (c in clouds) c.vx += windForce * 0.9f * dt
            for (sw in swimmers) if (!sw.held) sw.x += windForce * 0.08f * dt
        }
        val it = streaks.iterator()
        while (it.hasNext()) {
            val st = it.next()
            st[3] += dt
            st[0] += windDir * w * 0.9f * dt
            if (st[3] >= st[4]) it.remove()
        }
    }

    private fun stepCreatureShields(dt: Float) {
        for (s in swimmers.toList()) if (s.shield > 0f) repel(s.x, s.y, s.shieldR, dt, s)
    }

    /** Slowly turning cranes far in the background, just for atmosphere. */
    var backCraneAngle = 0f
        private set

    private fun stepCrane(c: Crane, dt: Float) {
        val sp = cityW * 0.06f
        when (c.state) {
            0 -> {
                val d = c.homeX - c.x
                if (abs(d) < sp * dt) {
                    c.x = c.homeX
                    c.state = 1
                    spawnSiteWorkers(c.target)
                } else {
                    c.x += sp * dt * (if (d > 0) 1f else -1f)
                }
            }
            1 -> {
                val t = c.truck
                if (t == null) {
                    // order a delivery: the truck parks on the other side of the crane,
                    // so the crane picks up on one side, swings round and places on the other
                    val tLen = c.target.width * 1.1f
                    val parkLeft = c.homeX < c.target.x + c.target.width / 2f
                    val park = if (parkLeft) c.homeX - tLen * 0.9f else c.homeX + tLen * 0.9f
                    val dir = if (parkLeft) 1f else -1f
                    c.truck = Truck(if (parkLeft) min(viewL, park) - tLen else max(viewR, park) + tLen, park, dir)
                    return
                }
                val canPick = t.state == 1 && t.load > 0
                if (c.carrying || (c.hookT < 0.25f && canPick) || c.hookT >= 0.25f) {
                    c.hookT += dt / 7f
                }
                if (c.hookT >= 0.25f && !c.carrying && canPick) {
                    c.carrying = true
                    t.load--
                }
                if (c.hookT >= 1f) {
                    c.hookT = 0f
                    if (c.carrying) c.target.built++
                    c.carrying = false
                    if (c.target.built >= c.target.target) {
                        c.state = 2
                        if (t.state != 2) t.state = 2
                        if (cranes.size <= 1) workers.filter { it.job == 0 && !it.picker }.forEach { it.leaving = true }
                    }
                }
                if (t.state == 1 && t.load == 0 && !c.carrying && c.hookT < 0.25f) t.state = 2
            }
            else -> {
                c.x += sp * dt * (if (c.fromLeft) -1f else 1f)
                if ((c.x < viewL - w * 0.4f || c.x > viewR + w * 0.4f) && c.truck == null) cranes.remove(c)
            }
        }
    }

    private fun stepTruck(c: Crane, dt: Float) {
        val t = c.truck ?: return
        val sp = cityW * 0.1f
        when (t.state) {
            0 -> {
                val d = t.parkX - t.x
                if (abs(d) < sp * dt) {
                    t.x = t.parkX
                    t.state = 1
                    // people jump off and unload equipment and materials for the crane
                    repeat(Random.nextInt(2, 4)) { i ->
                        val k = Worker(t.x + rr(-0.02f, 0.02f) * w, -t.dir, w * rr(0.03f, 0.045f), t.x, c.homeX)
                        k.job = 6
                        k.crane = c
                        k.carrying = i % 2 == 0
                        k.step = i * 1.3f
                        workers += k
                    }
                } else {
                    t.x += sp * dt * (if (d > 0) 1f else -1f)
                }
            }
            1 -> {}
            else -> {
                t.x += sp * dt * t.dir
                if (t.x < viewL - w * 0.4f || t.x > viewR + w * 0.4f) c.truck = null
            }
        }
    }

    private fun stepTower(dt: Float) {
        val tj = tower ?: return
        val item = tj.item
        if (item.built >= item.target && tj.climbState == 0) {
            val climber = tj.crew.firstOrNull()
            if (climber == null) {
                tj.climbState = 4
            } else {
                tj.crew.forEach { it.job = 0; it.carrying = false }
                climber.job = 3
                climber.minX = item.x
                climber.maxX = item.x + item.width
            }
        }
        val climber = tj.crew.firstOrNull()
        if (climber != null && climber.job == 3) {
            val towerH = item.built * stoneH
            val atBase = abs(climber.x - (item.x + item.width / 2f)) < item.width * 0.4f
            when (tj.climbState) {
                0 -> if (atBase) tj.climbState = 1
                1 -> {
                    tj.climbT += dt / 3f
                    climber.lift = towerH * min(1f, tj.climbT)
                    if (tj.climbT >= 1f) {
                        tj.climbState = 2
                        tj.climbT = 0f
                        climber.waving = true
                    }
                }
                2 -> {
                    tj.climbT += dt / 2.5f
                    if (tj.climbT >= 1f) {
                        tj.climbState = 3
                        tj.climbT = 0f
                        climber.waving = false
                    }
                }
                3 -> {
                    tj.climbT += dt / 3f
                    climber.lift = towerH * max(0f, 1f - tj.climbT)
                    if (tj.climbT >= 1f) {
                        climber.lift = 0f
                        tj.climbState = 4
                    }
                }
            }
        }
        if (tj.climbState == 4) {
            tj.crew.forEach {
                it.job = 0
                it.leaving = true
            }
            tower = null
        }
    }

    private fun stepWorkers(dt: Float) {
        val tj = tower
        val wi = workers.iterator()
        while (wi.hasNext()) {
            val k = wi.next()
            val walking = k.lift == 0f
            if (walking) k.step += dt * 8f
            val goal: Float? = when {
                k.leaving -> null
                k.job == 1 && tj != null -> tj.pileX
                k.job == 2 && tj != null -> tj.item.x + tj.item.width / 2f
                k.job == 3 && tj != null -> tj.item.x + tj.item.width / 2f
                k.job == 4 -> k.tree?.let { it.x + it.width / 2f + it.width * 0.25f * k.dir }
                else -> null
            }
            if (k.job == 6) {
                // carry from the truck to the crane and back, until the truck leaves
                val c = k.crane
                val t = c?.truck
                if (c == null || t == null || t.state != 1 || c !in cranes) {
                    k.job = 0
                    k.carrying = false
                    k.leaving = true
                    k.dir = if (k.x < camX) -1f else 1f
                    continue
                }
                val goal = if (k.carrying) c.homeX else t.x
                val d = goal - k.x
                if (abs(d) < k.speed * dt * 1.5f) {
                    k.x = goal
                    k.carrying = !k.carrying
                } else {
                    k.dir = if (d > 0) 1f else -1f
                    k.x += k.dir * k.speed * dt
                }
                continue
            }
            if (k.job == 5) {
                // picking fruit, one by one, into the basket
                k.pickTimer += dt
                if (k.pickTimer >= 1.2f) {
                    k.pickTimer = 0f
                    val t = k.tree
                    if (t != null && t.fruits > 0 && t in items) {
                        t.fruits--
                        k.basket++
                    } else {
                        t?.pickerComing = false
                        k.job = 0
                        k.leaving = true
                    }
                }
                continue
            }
            if (goal != null) {
                val d = goal - k.x
                if (abs(d) < k.speed * dt * 1.5f) {
                    k.x = goal
                    when (k.job) {
                        1 -> {
                            k.carrying = true
                            k.job = 2
                        }
                        4 -> {
                            k.job = 5
                            k.pickTimer = 0f
                        }
                        2 -> {
                            k.carrying = false
                            tj!!.item.built++
                            k.job = if (tj.item.built < tj.item.target) 1 else 0
                        }
                    }
                } else if (k.lift == 0f) {
                    k.dir = if (d > 0) 1f else -1f
                    k.x += k.dir * k.speed * dt
                }
            } else if (k.leaving) {
                k.x += k.dir * k.speed * dt * 1.3f
                if (k.x < viewL - w * 0.15f || k.x > viewR + w * 0.15f) wi.remove()
            } else {
                k.x += k.dir * k.speed * dt
                if (k.x < k.minX) k.dir = 1f
                if (k.x > k.maxX) k.dir = -1f
                if (Random.nextFloat() < dt * 0.15f) k.dir = -k.dir
            }
        }
    }

    private fun spawnSiteWorkers(t: WorldItem) {
        repeat(Random.nextInt(2, 4)) {
            workers += Worker(
                rr(t.x - cityW * 0.04f, t.x + t.width + cityW * 0.04f),
                if (Random.nextBoolean()) 1f else -1f,
                cityW * rr(0.015f, 0.03f),
                t.x - cityW * 0.07f,
                t.x + t.width + cityW * 0.07f,
            )
        }
    }

    private fun spawnCreature(onGround: Boolean) {
        val m = min(w, h)
        // creatures that carry a light come more often (about every second one)
        val t = if (Random.nextFloat() < 0.55f) LIGHT_CREATURES.random() else CREATURES[Random.nextInt(CREATURES.size)]
        val scale = m * 0.13f * t.scaleMul
        val dir = if (Random.nextBoolean()) 1f else -1f
        val x = if (dir > 0) -scale * 2f else w + scale * 2f
        val y = when (t.kind) {
            1 -> if (onGround) groundY - t.foot * scale else h * rr(0.35f, 0.6f)
            2 -> h + scale
            else -> h * rr(0.15f, 0.65f)
        }
        val startX = if (t.kind == 2) w * rr(0.15f, 0.85f) else x
        swimmers += Swimmer(t, startX, y, scale, dir, w / rr(18f, 30f), Random.nextFloat() * 6.283f)
        if (swimmers.size > 3) swimmers.removeAt(0)
    }

    private fun freeX(width: Float): Float? {
        val cw = w
        val l = viewL + viewW * 0.03f
        val r = viewR - viewW * 0.03f - width
        if (r <= l) return null
        repeat(18) {
            val x = rr(l, r)
            val ok = items.none { o -> x < o.x + o.width + cw * 0.03f && o.x < x + width + cw * 0.03f }
            if (ok) return x
        }
        return null
    }

    /** No room left here: the camera wanders on to new land. */
    private fun makeRoom() {
        if (!dragging && camVel == 0f && Random.nextFloat() < 0.5f) {
            camXTarget = camX + (if (Random.nextBoolean()) 1f else -1f) * w * rr(0.6f, 1.2f)
            camTimer = rr(16f, 30f)
        }
    }

    /** Forget a tree, plant or house far away from the camera, to keep the world light. */
    private fun forgetFarItem(): Boolean {
        val busy = cranes.map { it.target } + listOfNotNull(tower?.item) + workers.mapNotNull { it.tree }
        val far = items.filter { it !in busy }
            .maxByOrNull { abs(it.x - camX) } ?: return false
        if (abs(far.x - camX) < w * 1.5f) return false
        items.remove(far)
        return true
    }

    private fun addSomething() {
        if (items.size >= 36 && !forgetFarItem()) return
        val r = Random.nextFloat()
        when {
            cranes.size < 3 && r < 0.4f -> {
                val bw = w * rr(0.11f, 0.16f)
                val x = freeX(bw) ?: return makeRoom()
                val floors = Random.nextInt(4, 10)
                val item = WorldItem(2, x, bw, floorH * floors, floors)
                items += item
                val fromLeft = x > camX
                val home = if (fromLeft) x - w * 0.07f else x + bw + w * 0.07f
                cranes += Crane(if (fromLeft) viewL - w * 0.25f else viewR + w * 0.25f, home, item, fromLeft)
            }
            tower == null && r < 0.55f -> {
                val tw = w * 0.05f
                val x = freeX(tw + w * 0.1f) ?: return makeRoom()
                val stones = Random.nextInt(7, 11)
                val item = WorldItem(3, x + w * 0.1f, tw, stoneH * stones, stones)
                items += item
                val tj = TowerJob(item, x + w * 0.02f)
                repeat(Random.nextInt(2, 4)) { i ->
                    val fromLeft = Random.nextBoolean()
                    val k = Worker(
                        if (fromLeft) viewL - w * 0.05f * (i + 1) else viewR + w * 0.05f * (i + 1),
                        if (fromLeft) 1f else -1f,
                        w * rr(0.03f, 0.045f),
                        item.x - w * 0.08f,
                        item.x + item.width + w * 0.08f,
                    )
                    k.job = 1
                    tj.crew += k
                    workers += k
                }
                tower = tj
            }
            r < 0.7f && still > 1.2f -> {
                // bushes and flowers spring up quickly where the camera stops
                val size = h * rr(0.03f, 0.06f)
                val x = freeX(size) ?: return makeRoom()
                items += WorldItem(4, x, size, size, 0)
            }
            r < 0.85f -> {
                val size = h * rr(0.1f, 0.18f)
                val x = freeX(size * 0.6f) ?: return makeRoom()
                items += WorldItem(0, x, size * 0.6f, size, 0)
            }
            else -> {
                val hw = w * rr(0.1f, 0.14f)
                val x = freeX(hw) ?: return makeRoom()
                items += WorldItem(1, x, hw, hw * 0.75f, 0)
            }
        }
    }
}

/** How strongly a searchlight shines on the point (x, y), 0..1. */
fun WorldSim.beamLight(x: Float, y: Float): Float {
    var best = 0f
    val t = dayPhase * 150f
    for (b in beams) {
        val ang = sin(t * b[2] + b[1]) * 0.55f
        val dx = x - b[0]
        val dy = groundY - y
        if (dy <= 0f) continue
        val a = kotlin.math.atan2(dx, dy)
        val diff = abs(a - ang)
        if (diff < 0.09f) best = max(best, 1f - diff / 0.09f)
    }
    return best * presence * beamFade
}

private val SIL = Color(0xFF07060C)
private val WINDOW = Color(0xFFFFD27A)

/** [clarity] 0..1 — the world becomes clearer as you zoom (dive) into it. */
fun DrawScope.drawWorld(world: WorldSim, glow: Color, clarity: Float) {
    val w = size.width
    val h = size.height
    val gy = world.groundY

    // searchlight beams sweeping up from the city
    val tBeam = world.dayPhase * 150f
    for (b in world.beams) {
        val ang = sin(tBeam * b[2] + b[1]) * 0.55f
        val len = h * 1.2f
        val tipX = b[0] + kotlin.math.sin(ang) * len
        val tipY = world.groundY - kotlin.math.cos(ang) * len
        val spread = len * 0.09f
        val nx = kotlin.math.cos(ang) * spread
        val ny = kotlin.math.sin(ang) * spread
        val beam = Path().apply {
            moveTo(b[0], world.groundY)
            lineTo(tipX - nx, tipY - ny)
            lineTo(tipX + nx, tipY + ny)
            close()
        }
        drawPath(
            beam,
            Brush.linearGradient(
                listOf(Color(0xFFFFF1C4).copy(alpha = 0.28f * world.presence * world.beamFade), Color.Transparent),
                start = Offset(b[0], world.groundY),
                end = Offset(tipX, tipY),
            ),
        )
    }

    // creatures (dark silhouettes against the glowing lava; a searchlight paints them in color)
    for (s in world.swimmers) {
        val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
        // the bulb's strong light, falling on the creature
        val strong = if (s.light > 0f) (min(1f, (s.lightMax - s.light) * 3f) * min(1f, s.light / 1.2f)) else 0f
        var bulbX = s.x
        var bulbY = s.y
        s.t.parts.firstOrNull { it[3] > 0f }?.let {
            bulbX = s.x + it[0] * s.scale * s.dir
            bulbY = s.y + bobY + it[1] * s.scale
        }
        if (strong > 0.01f) {
            val lr = s.scale * 2.6f
            val lc = Color(0xFFFFF0C8)
            drawCircle(
                Brush.radialGradient(listOf(lc.copy(alpha = 0.45f * strong), lc.copy(alpha = 0.12f * strong), Color.Transparent), center = Offset(bulbX, bulbY), radius = lr),
                radius = lr, center = Offset(bulbX, bulbY),
            )
        }
        val tint = Color.hsv(wrapHue(s.bob * 57f), 0.45f, 1f)
        for (pt in s.t.parts) {
            val cx = s.x + pt[0] * s.scale * s.dir
            val cy = s.y + bobY + pt[1] * s.scale
            val r = pt[2] * s.scale
            if (pt[3] > 0f) {
                if (s.glowAlpha <= 0.01f) continue
                val g = glow.shiftHue(s.glowHue)
                val gr = r * 3f * s.glowScale
                drawCircle(
                    Brush.radialGradient(listOf(g.copy(alpha = s.glowAlpha), g.copy(alpha = 0f)), center = Offset(cx, cy), radius = gr),
                    radius = gr, center = Offset(cx, cy),
                )
                drawCircle(Color.White.copy(alpha = 0.9f * s.glowAlpha), radius = r * 0.6f * s.glowScale, center = Offset(cx, cy))
            } else {
                drawCircle(SIL.copy(alpha = 0.78f), radius = r, center = Offset(cx, cy))
                val near = strong * (1f - hypot(cx - bulbX, cy - bulbY) / (s.scale * 2.4f)).coerceIn(0f, 1f)
                val lit = maxOf(world.beamLight(cx, cy), s.lit * 0.85f, near)
                if (lit > 0.02f) {
                    val warm = if (near > s.lit) Color(0xFFFFE7B0) else tint
                    drawCircle(warm.copy(alpha = 0.7f * lit), radius = r, center = Offset(cx, cy))
                    // a little texture: spots that only show in the light
                    drawCircle(Color.White.copy(alpha = 0.35f * lit), radius = r * 0.25f, center = Offset(cx - r * 0.3f, cy - r * 0.2f))
                    drawCircle(Color.White.copy(alpha = 0.25f * lit), radius = r * 0.15f, center = Offset(cx + r * 0.35f, cy + r * 0.15f))
                }
            }
        }
    }

    // light shields around creatures whose bulb was touched
    for (s in world.swimmers) {
        if (s.shield <= 0f) continue
        val sa = (min(1f, (s.lightMax - s.shield) * 4f) * min(1f, s.shield / 0.8f)).coerceIn(0f, 1f)
        val r = s.shieldR * (0.96f + 0.04f * sin(s.shield * 5f))
        val c = Offset(s.x, s.y)
        drawCircle(
            Brush.radialGradient(0f to Color.Transparent, 0.75f to Color(0xFFFFF0C8).copy(alpha = 0.08f * sa), 0.95f to Color(0xFFFFF0C8).copy(alpha = 0.4f * sa), 1f to Color.Transparent, center = c, radius = r),
            radius = r, center = c,
        )
        drawCircle(Color.White.copy(alpha = 0.5f * sa), radius = r * 0.94f, center = c, style = Stroke(width = 1.5.dp.toPx()))
    }

    val a = (world.presence * (0.5f + 0.5f * clarity)).coerceIn(0f, 1f)
    if (a <= 0.01f) return
    // draw the world in its own layer so it fades in/out as one, like a dream
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = a })

    // endless land: far mountains and nearer hills, moving slower than the city (depth)
    landLayer(world, 0.25f, h * 0.06f, h * 0.24f, 11.3f, Color(0xFF1A1830).copy(alpha = 0.75f))
    landLayer(world, 0.55f, h * 0.015f, h * 0.07f, 3.7f, Color(0xFF0E0C18).copy(alpha = 0.9f))
    // ground
    drawRect(SIL.copy(alpha = 0.92f), topLeft = Offset(0f, gy), size = Size(w, h - gy))

    // the city, seen by the drifting camera (scaled around the ground line)
    val sc = world.camZoom
    withTransform({
        scale(sc, sc, pivot = Offset(w / 2f, gy))
        translate(w / 2f - world.camX, 0f)
    }) {
        drawCity(world, gy)
    }

    drawContext.canvas.restore()
}

/** Smooth endless ridge, 0..1, for world position [v] (in screen widths). */
private fun ridge(v: Float, seed: Float): Float {
    val r = sin(v * 2.1f + seed) * 0.45f + sin(v * 5.3f + seed * 1.7f) * 0.3f +
        sin(v * 12.7f + seed * 2.3f) * 0.17f + sin(v * 29.1f + seed * 3.1f) * 0.08f
    return (r + 1f) / 2f
}

/** A layer of mountains or hills that moves [parallax] times as fast as the city. */
private fun DrawScope.landLayer(world: WorldSim, parallax: Float, minH: Float, maxH: Float, seed: Float, color: Color) {
    val w = size.width
    val gy = world.groundY
    val zoom = 1f + (world.camZoom - 1f) * parallax
    val path = Path().apply {
        moveTo(0f, gy + 2f)
        var sx = 0f
        val step = 12.dp.toPx()
        while (sx <= w + step) {
            val u = (sx - w / 2f) / zoom + world.camX * parallax
            val y = gy - (minH + (maxH - minH) * ridge(u / w, seed)) * zoom
            lineTo(sx, y)
            sx += step
        }
        lineTo(w + step, gy + 2f)
        close()
    }
    drawPath(path, color)
}

// Real colors that show when something in the city is lit up
private val TRUNK = Color(0xFF8B5A3C)
private val LEAVES = Color(0xFF4CAF50)
private val LEAVES_HI = Color(0xFF8BD17C)
private val BUSH = Color(0xFF5DBB63)
private val WALL = Color(0xFFF3D9A4)
private val ROOF = Color(0xFFD9534F)
private val DOOR = Color(0xFF9C6B45)
private val FACADE = Color(0xFF9DB4D6)
private val STONE = Color(0xFFC2B197)
private val CRANE_Y = Color(0xFFFFC107)
private val STEEL = Color(0xFF9E9E9E)
private val TRUCK_BODY = Color(0xFF42A5F5)
private val TRUCK_CAB = Color(0xFFEF5350)
private val TYRE = Color(0xFF3A3A3A)
private val SHIRT = Color(0xFF3F7DD8)
private val VEST = Color(0xFFFF9800)
private val PICKER_SHIRT = Color(0xFF66BB6A)
private val SKIN = Color(0xFFF1C27D)
private val FACE_INK = Color(0xFF4A3426)
private val LAMP = Color(0xFFFFE9B8)

/** The dark silhouette color, turning into the real color [real] as the light [lit] (0..1) comes on. */
private fun shade(real: Color, lit: Float): Color = if (lit <= 0.01f) SIL else lerp(SIL, real, lit.coerceAtMost(1f) * 0.95f)

/** How lit something is: by the child's touch, or by a passing searchlight. */
private fun WorldSim.lightOf(o: Lightable, wx: Float, wy: Float): Float =
    max(o.lit, if (beamFade > 0f) beamLight(screenX(wx), screenY(wy)) * 0.9f else 0f)

/** A soft warm pool of light around something that was lit up. */
private fun DrawScope.lightPool(cx: Float, cy: Float, r: Float, lit: Float) {
    if (lit <= 0.01f || r < 1f) return
    drawCircle(
        Brush.radialGradient(
            0f to LAMP.copy(alpha = 0.42f * lit),
            0.55f to LAMP.copy(alpha = 0.16f * lit),
            1f to Color.Transparent,
            center = Offset(cx, cy),
            radius = r,
        ),
        radius = r,
        center = Offset(cx, cy),
    )
}

private fun DrawScope.drawCity(world: WorldSim, gy: Float) {
    val w = world.w
    val h = world.h
    // only what the camera can see is drawn
    val cullL = world.viewL - w * 0.3f
    val cullR = world.viewR + w * 0.3f
    for (it in world.items) {
        if (it.x + it.width < cullL || it.x > cullR) continue
        when (it.kind) {
            4 -> { // bush with little flowers
                val g = it.grow
                val r = it.width * 0.35f * g
                if (r > 0.5f) {
                    val cx = it.x + it.width / 2f
                    val lit = world.lightOf(it, cx, gy - r)
                    lightPool(cx, gy - r * 0.6f, r * 3.2f, lit)
                    val c = shade(BUSH, lit)
                    drawCircle(c, radius = r, center = Offset(cx, gy - r * 0.6f))
                    drawCircle(c, radius = r * 0.75f, center = Offset(cx - r * 0.8f, gy - r * 0.35f))
                    drawCircle(c, radius = r * 0.75f, center = Offset(cx + r * 0.8f, gy - r * 0.35f))
                    if (lit > 0.02f) {
                        drawCircle(LEAVES_HI.copy(alpha = 0.6f * lit), radius = r * 0.35f, center = Offset(cx - r * 0.25f, gy - r * 0.95f))
                    }
                    if (g > 0.7f) for (f in 0 until 3) {
                        val fx = cx + (f - 1) * r * 0.7f
                        val fy = gy - r * (1.1f + 0.25f * ((it.seed + f * 7) % 3))
                        drawCircle(Color.hsv(((it.seed * 37 + f * 90) % 360).toFloat(), 0.5f, 1f).copy(alpha = (g - 0.7f) / 0.3f * 0.8f), radius = r * 0.16f, center = Offset(fx, fy))
                    }
                }
            }
            0 -> { // tree
                val g = it.grow
                val trunkW = it.width * 0.16f
                val trunkH = it.height * 0.45f * g
                val cx = it.x + it.width / 2f
                val cr = it.width * 0.42f * g
                val top = gy - trunkH
                val lit = world.lightOf(it, cx, top - cr * 0.3f)
                lightPool(cx, top - cr * 0.2f, (it.height * g) * 0.95f, lit)
                drawRect(shade(TRUNK, lit), topLeft = Offset(cx - trunkW / 2f, gy - trunkH), size = Size(trunkW, trunkH + 2f))
                if (cr > 1f) {
                    val lc = shade(LEAVES, lit)
                    drawCircle(lc, radius = cr, center = Offset(cx, top - cr * 0.6f))
                    drawCircle(lc, radius = cr * 0.8f, center = Offset(cx - cr * 0.7f, top - cr * 0.1f))
                    drawCircle(lc, radius = cr * 0.8f, center = Offset(cx + cr * 0.7f, top - cr * 0.1f))
                    if (lit > 0.02f) {
                        // leaves catching the light
                        drawCircle(LEAVES_HI.copy(alpha = 0.55f * lit), radius = cr * 0.45f, center = Offset(cx - cr * 0.25f, top - cr * 0.9f))
                        drawCircle(LEAVES_HI.copy(alpha = 0.4f * lit), radius = cr * 0.3f, center = Offset(cx + cr * 0.8f, top - cr * 0.35f))
                    }
                    // fruit (in color, so you can see what's ripe)
                    for (i in 0 until it.fruits) {
                        val a = it.seed * 0.7f + i * 2.1f
                        val fx = cx + cos(a) * cr * 0.8f
                        val fy = top - cr * 0.35f + sin(a) * cr * 0.45f
                        val fc = if ((it.seed + i) % 3 == 0) Color(0xFFFF5A3C) else Color(0xFFFFA62B)
                        drawCircle(fc.copy(alpha = 0.35f), radius = cr * 0.2f, center = Offset(fx, fy))
                        drawCircle(fc, radius = cr * 0.1f, center = Offset(fx, fy))
                    }
                }
            }
            1 -> { // house
                val g = it.grow
                val bh = it.height * 0.6f * g
                val lit = world.lightOf(it, it.x + it.width / 2f, gy - bh / 2f)
                lightPool(it.x + it.width / 2f, gy - bh * 0.6f, it.width * 1.3f, lit)
                drawRect(shade(WALL, lit), topLeft = Offset(it.x, gy - bh), size = Size(it.width, bh + 2f))
                val roof = Path().apply {
                    moveTo(it.x - it.width * 0.08f, gy - bh)
                    lineTo(it.x + it.width / 2f, gy - bh - it.height * 0.45f * g)
                    lineTo(it.x + it.width * 1.08f, gy - bh)
                    close()
                }
                drawPath(roof, shade(ROOF, lit))
                if (lit > 0.02f && g > 0.5f) {
                    // a door and a chimney you only see in the light
                    drawRect(DOOR.copy(alpha = lit), topLeft = Offset(it.x + it.width * 0.62f, gy - bh * 0.5f), size = Size(it.width * 0.18f, bh * 0.5f))
                    drawCircle(WINDOW.copy(alpha = lit), radius = it.width * 0.015f, center = Offset(it.x + it.width * 0.66f, gy - bh * 0.25f))
                }
                if (g >= 1f) {
                    val ws = it.width * 0.2f
                    drawRect(WINDOW.copy(alpha = 0.85f), topLeft = Offset(it.x + it.width * 0.2f, gy - bh * 0.7f), size = Size(ws, ws))
                    if (it.seed % 2 == 0 && lit <= 0.02f) {
                        drawRect(WINDOW.copy(alpha = 0.7f), topLeft = Offset(it.x + it.width * 0.6f, gy - bh * 0.7f), size = Size(ws, ws))
                    }
                }
            }
            2 -> { // building, half-floor panel by panel
                val floorH = it.height / it.floors
                val full = it.built / 2
                val half = it.built % 2
                val bh = floorH * full
                val lit = world.lightOf(it, it.x + it.width / 2f, gy - max(bh, floorH) / 2f)
                lightPool(it.x + it.width / 2f, gy - bh * 0.5f, max(it.width * 1.2f, bh * 0.8f), lit)
                val fc = shade(FACADE, lit)
                if (bh > 0f) drawRect(fc, topLeft = Offset(it.x, gy - bh), size = Size(it.width, bh + 2f))
                if (half == 1) {
                    drawRect(fc, topLeft = Offset(it.x, gy - bh - floorH), size = Size(it.width / 2f, floorH + 1f))
                }
                if (lit > 0.02f && full > 0) {
                    // floor lines and an entrance
                    for (f in 1 until full) drawRect(SIL.copy(alpha = 0.25f * lit), topLeft = Offset(it.x, gy - floorH * f), size = Size(it.width, max(1f, floorH * 0.06f)))
                    drawRect(DOOR.copy(alpha = lit), topLeft = Offset(it.x + it.width * 0.42f, gy - floorH * 0.7f), size = Size(it.width * 0.16f, floorH * 0.7f))
                }
                val cols = 3
                val ww = it.width / (cols * 2 + 1)
                for (f in 0 until full) {
                    for (c in 0 until cols) {
                        if ((it.seed + f * 7 + c * 13) % 3 == 0) continue
                        if (f == 0 && c == 1 && lit > 0.02f) continue // the entrance is there
                        drawRect(
                            WINDOW.copy(alpha = 0.75f),
                            topLeft = Offset(it.x + ww * (1 + c * 2), gy - floorH * (f + 1) + floorH * 0.3f),
                            size = Size(ww, floorH * 0.4f),
                        )
                    }
                }
            }
            else -> { // hand-built stone tower with a little lantern on top
                val sh = world.stoneH
                val lit = world.lightOf(it, it.x + it.width / 2f, gy - sh * it.built / 2f)
                lightPool(it.x + it.width / 2f, gy - sh * it.built * 0.5f, max(it.width * 2.5f, sh * it.built * 0.9f), lit)
                for (i in 0 until it.built) {
                    val off = if (i % 2 == 0) 0f else it.width * 0.06f
                    val sc = if (lit > 0.01f) lerp(SIL, lerp(STONE, Color(0xFFA89474), ((it.seed + i * 5) % 3) / 3f), lit * 0.95f) else SIL
                    drawRect(sc, topLeft = Offset(it.x + off, gy - sh * (i + 1)), size = Size(it.width * 0.94f, sh * 0.9f))
                }
                if (it.built >= it.target) {
                    drawCircle(WINDOW.copy(alpha = 0.35f), radius = it.width * 0.9f, center = Offset(it.x + it.width / 2f, gy - sh * it.built - it.width * 0.3f))
                    drawCircle(WINDOW, radius = it.width * 0.18f, center = Offset(it.x + it.width / 2f, gy - sh * it.built - it.width * 0.3f))
                }
            }
        }
    }

    // stone pile for the tower builders
    world.tower?.let { tj ->
        val left = tj.item.target - tj.item.built
        val sh = world.stoneH
        val sw = tj.item.width * 0.7f
        val pc = shade(STONE, tj.item.lit)
        var i = 0
        var row = 0
        while (i < left) {
            val inRow = max(1, 3 - row)
            for (j in 0 until inRow) {
                if (i >= left) break
                drawRect(pc, topLeft = Offset(tj.pileX - sw * inRow / 2f + j * sw, gy - sh * (row + 1)), size = Size(sw * 0.9f, sh * 0.85f))
                i++
            }
            row++
        }
    }

    // slowly turning cranes far in the background
    val bgA = 0.35f
    for (i in 0 until 2) {
        val bx = world.viewL + world.viewW * (0.15f + 0.7f * i)
        val top = gy - h * (0.5f + 0.08f * i)
        val bw = max(1.5f, w * 0.003f)
        val col = SIL.copy(alpha = bgA)
        drawLine(col, Offset(bx, gy), Offset(bx, top), bw * 2f)
        val ang = world.backCraneAngle * (if (i == 0) 1f else -0.7f) + i * 2f
        val len = w * 0.16f
        val reach = cos(ang) * len
        drawLine(col, Offset(bx - reach * 0.3f, top), Offset(bx + reach, top), bw * 1.5f)
        drawLine(col, Offset(bx + reach * 0.8f, top), Offset(bx + reach * 0.8f, top + h * 0.12f), bw * 0.7f)
    }

    for (c in world.cranes) {
        if ((c.x < cullL - w * 0.3f || c.x > cullR + w * 0.3f) && (c.truck?.let { it.x < cullL - w * 0.3f || it.x > cullR + w * 0.3f } != false)) continue
        val target = c.target
        // delivery truck
        c.truck?.let { t ->
            val len = target.width * 1.1f
            val th = len * 0.35f
            val back = t.x - len / 2f
            val cabRight = t.dir > 0
            val cabW = len * 0.28f
            val cabX = if (cabRight) back + len - cabW else back
            val lit = world.lightOf(t, t.x, gy - th * 0.5f)
            lightPool(t.x, gy - th * 0.5f, len * 0.9f, lit)
            drawRect(shade(TRUCK_BODY, lit), topLeft = Offset(back, gy - th * 0.55f), size = Size(len, th * 0.3f))
            drawRect(shade(TRUCK_CAB, lit), topLeft = Offset(cabX, gy - th), size = Size(cabW, th * 0.75f))
            drawRect(WINDOW.copy(alpha = 0.6f), topLeft = Offset(cabX + cabW * 0.25f, gy - th * 0.9f), size = Size(cabW * 0.5f, th * 0.25f))
            val bedX = if (cabRight) back else back + cabW
            val bedW = len - cabW
            val pw = bedW / 3.2f
            val panel = shade(FACADE, lit)
            for (i in 0 until t.load) {
                drawRect(panel, topLeft = Offset(bedX + pw * 0.1f + i * pw * 1.05f, gy - th * 0.55f - th * 0.35f), size = Size(pw, th * 0.33f))
            }
            val tyre = shade(TYRE, lit)
            drawCircle(tyre, radius = th * 0.17f, center = Offset(back + len * 0.18f, gy - th * 0.12f))
            drawCircle(tyre, radius = th * 0.17f, center = Offset(back + len * 0.82f, gy - th * 0.12f))
            if (lit > 0.02f) {
                drawCircle(STEEL.copy(alpha = lit), radius = th * 0.07f, center = Offset(back + len * 0.18f, gy - th * 0.12f))
                drawCircle(STEEL.copy(alpha = lit), radius = th * 0.07f, center = Offset(back + len * 0.82f, gy - th * 0.12f))
                // headlights
                val hx = if (cabRight) back + len else back
                drawCircle(Brush.radialGradient(listOf(WINDOW.copy(alpha = 0.7f * lit), Color.Transparent), center = Offset(hx, gy - th * 0.4f), radius = th * 0.5f), radius = th * 0.5f, center = Offset(hx, gy - th * 0.4f))
            }
        }

        // the crane: mast with lattice
        val mastTop = world.mastTop(c)
        val mastW = max(4f, w * 0.018f)
        val lw = max(2f, w * 0.004f)
        val lit = world.lightOf(c, c.x, (mastTop + gy) / 2f)
        lightPool(c.x, mastTop + (gy - mastTop) * 0.35f, (gy - mastTop) * 0.75f, lit)
        val cc = shade(CRANE_Y, lit)
        val sc = shade(STEEL, lit)
        drawRect(cc, topLeft = Offset(c.x - mastW / 2f, mastTop), size = Size(lw, gy - mastTop))
        drawRect(cc, topLeft = Offset(c.x + mastW / 2f - lw, mastTop), size = Size(lw, gy - mastTop))
        var y = gy
        var left = true
        while (y > mastTop) {
            val ny = y - mastW
            drawLine(cc, Offset(c.x + (if (left) -mastW / 2f else mastW / 2f), y), Offset(c.x + (if (left) mastW / 2f else -mastW / 2f), ny), lw)
            y = ny
            left = !left
        }
        drawRect(cc, topLeft = Offset(c.x - mastW, mastTop - mastW * 1.2f), size = Size(mastW * 2f, mastW * 1.2f)) // cab
        if (lit > 0.02f) {
            drawRect(WINDOW.copy(alpha = 0.8f * lit), topLeft = Offset(c.x - mastW * 0.7f, mastTop - mastW), size = Size(mastW * 0.8f, mastW * 0.6f))
        }

        // the jib swings round: it picks up from the truck on one side and places on the other
        val floorH = target.height / target.floors
        val panelW = target.width / 2f
        val full = target.built / 2
        val roofY = gy - floorH * full
        val placeX = target.x + (if (target.built % 2 == 0) panelW / 2f else panelW * 1.5f)
        val tr = c.truck
        val pickX = tr?.parkX ?: (c.x - (placeX - c.x))
        val pickD = pickX - c.x
        val placeD = placeX - c.x
        val ht = if (c.state == 1) c.hookT else 0f
        // angle 0 = pointing at the truck side, PI = pointing at the building side (rotating through the front)
        val u = ((ht - 0.5f) / 0.25f).coerceIn(0f, 1f)
        val ang = if (ht < 0.5f) 0f else (u * 3.1416f)
        val trolley = if (ht < 0.5f) kotlin.math.abs(pickD) else if (ht < 0.75f) kotlin.math.abs(pickD) + (kotlin.math.abs(placeD) - kotlin.math.abs(pickD)) * u else kotlin.math.abs(placeD)
        val sideSign = if (pickD >= 0f) 1f else -1f
        val jibLen = max(kotlin.math.abs(pickD), kotlin.math.abs(placeD)) + target.width * 0.3f
        val proj = cos(ang) * sideSign // +-1 when sideways, 0 when pointing at us
        val jibEnd = c.x + jibLen * proj
        val counterEnd = c.x - w * 0.06f * proj
        drawLine(cc, Offset(counterEnd, mastTop), Offset(jibEnd, mastTop), lw * 1.8f)
        drawRect(sc, topLeft = Offset(counterEnd - mastW * 0.6f, mastTop), size = Size(mastW * 1.2f, mastW * 1.2f))
        drawLine(sc, Offset(c.x, mastTop - mastW * 2.4f), Offset(jibEnd, mastTop), lw)
        drawLine(sc, Offset(c.x, mastTop - mastW * 2.4f), Offset(counterEnd, mastTop), lw)
        if (kotlin.math.abs(proj) < 0.35f) {
            // jib pointing towards us: show its tip as a little dot
            drawCircle(cc, radius = mastW * (1.2f - kotlin.math.abs(proj)), center = Offset(c.x, mastTop + mastW * 0.3f))
        }

        if (c.state == 1) {
            val topY = mastTop + mastW * 2f
            val bedY = gy - (target.width * 1.1f) * 0.35f * 0.55f - floorH * 0.2f
            val hx = c.x + trolley * proj
            val hy: Float = when {
                ht < 0.25f -> topY + (bedY - topY) * (ht / 0.25f)
                ht < 0.5f -> bedY + (topY - bedY) * ((ht - 0.25f) / 0.25f)
                ht < 0.75f -> topY
                else -> topY + (roofY - topY) * ((ht - 0.75f) / 0.25f)
            }
            val cableEnd = if (c.carrying) hy - floorH else hy
            drawLine(sc, Offset(hx, mastTop), Offset(hx, cableEnd), lw * 0.8f)
            drawRect(sc, topLeft = Offset(hx - mastW * 0.4f, mastTop - lw), size = Size(mastW * 0.8f, lw * 3f))
            if (c.carrying) {
                val pw = panelW * (0.35f + 0.65f * kotlin.math.abs(proj)) // turns with the jib
                drawRect(shade(FACADE, lit), topLeft = Offset(hx - pw / 2f, hy - floorH), size = Size(pw, floorH))
            } else {
                drawCircle(sc, radius = lw * 2f, center = Offset(hx, hy))
            }
        }
    }

    // workers with hard hats
    val wh = world.workerH
    val lw = max(2f, wh * 0.09f)
    for (k in world.workers) {
        if (k.x < cullL || k.x > cullR) continue
        val feet = gy - k.lift
        val hip = feet - wh * 0.45f
        val neck = feet - wh * 0.8f
        val lit = world.lightOf(k, k.x, hip)
        lightPool(k.x, hip, wh * 1.3f, lit)
        val legs = shade(Color(0xFF3B4A6B), lit)
        val body = shade(if (k.picker) PICKER_SHIRT else SHIRT, lit)
        val arm = shade(SKIN, lit * 0.6f)
        val swing = if (k.lift > 0f) wh * 0.08f else sin(k.step) * wh * 0.15f
        drawLine(legs, Offset(k.x, hip), Offset(k.x + swing, feet), lw)
        drawLine(legs, Offset(k.x, hip), Offset(k.x - swing, feet), lw)
        drawLine(body, Offset(k.x, hip), Offset(k.x, neck), lw * 1.4f)
        if (!k.picker && lit > 0.02f) {
            // a bright safety vest
            drawLine(VEST.copy(alpha = lit), Offset(k.x, hip - wh * 0.05f), Offset(k.x, neck + wh * 0.06f), lw * 1.5f)
        }
        when {
            k.picker -> {
                // arm reaching up while picking, basket in the other hand
                if (k.job == 5) {
                    val reach = sin(k.pickTimer * 5f) * wh * 0.08f
                    drawLine(arm, Offset(k.x, neck + wh * 0.05f), Offset(k.x - k.dir * wh * 0.1f, neck - wh * 0.45f + reach), lw)
                }
                val bx = k.x + k.dir * wh * 0.28f
                val by = hip - wh * 0.02f
                val basket = shade(TRUNK, lit)
                drawLine(arm, Offset(k.x, neck + wh * 0.08f), Offset(bx, by - wh * 0.08f), lw)
                drawArc(basket, 0f, 180f, true, topLeft = Offset(bx - wh * 0.16f, by - wh * 0.12f), size = Size(wh * 0.32f, wh * 0.26f))
                drawArc(basket, 180f, 180f, false, topLeft = Offset(bx - wh * 0.12f, by - wh * 0.22f), size = Size(wh * 0.24f, wh * 0.22f), style = Stroke(lw * 0.6f))
                for (i in 0 until min(k.basket, 5)) {
                    drawCircle(Color(0xFFFFA62B), radius = wh * 0.045f, center = Offset(bx - wh * 0.09f + i * wh * 0.045f, by - wh * 0.01f))
                }
            }
            k.waving -> {
                val wave = sin(k.step * 1.5f + world.presence) * wh * 0.15f
                drawLine(arm, Offset(k.x, neck + wh * 0.05f), Offset(k.x + wh * 0.25f + wave, neck - wh * 0.3f), lw)
                drawLine(arm, Offset(k.x, neck + wh * 0.05f), Offset(k.x - wh * 0.25f - wave, neck - wh * 0.3f), lw)
                k.step += 0.15f
            }
            k.carrying -> {
                drawLine(arm, Offset(k.x, neck + wh * 0.05f), Offset(k.x - wh * 0.12f, neck - wh * 0.32f), lw)
                drawLine(arm, Offset(k.x, neck + wh * 0.05f), Offset(k.x + wh * 0.12f, neck - wh * 0.32f), lw)
                drawRect(shade(STONE, lit), topLeft = Offset(k.x - wh * 0.2f, neck - wh * 0.5f), size = Size(wh * 0.4f, wh * 0.18f))
            }
            else -> drawLine(arm, Offset(k.x, neck + wh * 0.08f), Offset(k.x + k.dir * wh * 0.25f, hip - wh * 0.05f), lw)
        }
        val head = Offset(k.x, neck - wh * 0.1f)
        drawCircle(shade(SKIN, lit), radius = wh * 0.11f, center = head)
        if (lit > 0.3f) {
            // in the light you can see it's just a friendly, smiling person
            val fa = ((lit - 0.3f) / 0.7f).coerceIn(0f, 1f)
            val ink = FACE_INK.copy(alpha = fa)
            drawCircle(ink, radius = wh * 0.016f, center = Offset(head.x - wh * 0.04f + k.dir * wh * 0.02f, head.y - wh * 0.01f))
            drawCircle(ink, radius = wh * 0.016f, center = Offset(head.x + wh * 0.04f + k.dir * wh * 0.02f, head.y - wh * 0.01f))
            drawArc(ink, 20f, 140f, false, topLeft = Offset(head.x - wh * 0.05f + k.dir * wh * 0.02f, head.y - wh * 0.01f), size = Size(wh * 0.1f, wh * 0.06f), style = Stroke(max(1f, wh * 0.014f)))
        }
        if (k.picker) {
            if (lit > 0.02f) {
                // a straw sun hat
                drawRect(Color(0xFFE8C872).copy(alpha = lit), topLeft = Offset(k.x - wh * 0.16f, neck - wh * 0.2f), size = Size(wh * 0.32f, wh * 0.035f))
                drawArc(Color(0xFFE8C872).copy(alpha = lit), 180f, 180f, true, topLeft = Offset(k.x - wh * 0.09f, neck - wh * 0.29f), size = Size(wh * 0.18f, wh * 0.18f))
            }
        } else {
            // hard hat
            drawArc(WINDOW.copy(alpha = 0.9f), 180f, 180f, true, topLeft = Offset(k.x - wh * 0.12f, neck - wh * 0.28f), size = Size(wh * 0.24f, wh * 0.24f))
            drawRect(WINDOW.copy(alpha = 0.9f), topLeft = Offset(k.x - wh * 0.16f, neck - wh * 0.17f), size = Size(wh * 0.32f, wh * 0.04f))
        }
    }
}


// ---------------------------------------------------------------- sky

/** Background sky that changes from day to night. [alpha] 0..1 how much of it shows over the lava. */
fun DrawScope.drawSky(world: WorldSim, alpha: Float) {
    if (alpha <= 0.01f) return
    val d = world.dayness
    fun mix(a: Color, b: Color) = Color(
        a.red + (b.red - a.red) * d,
        a.green + (b.green - a.green) * d,
        a.blue + (b.blue - a.blue) * d,
    )
    val top = mix(Color(0xFF070B24), Color(0xFF3E86D6))
    val mid = mix(Color(0xFF1C1640), Color(0xFF8CC4F0))
    val bottom = mix(Color(0xFF3A2350), Color(0xFFF7D08A))
    drawRect(Brush.verticalGradient(listOf(top.copy(alpha = alpha), mid.copy(alpha = alpha), bottom.copy(alpha = alpha))))

    val w = size.width
    val h = size.height
    // stars at night
    val night = 1f - d
    if (night > 0.05f) {
        for (i in 0 until 40) {
            val sx = ((i * 73) % 100) / 100f * w
            val sy = ((i * 37) % 55) / 100f * h
            val tw = 0.5f + 0.5f * sin(world.dayPhase * 400f + i)
            drawCircle(Color.White.copy(alpha = alpha * night * tw * 0.8f), radius = 1.5f + (i % 3), center = Offset(sx, sy))
        }
    }
    // sun by day, moon by night, moving along an arc
    val p = world.dayPhase
    val sunT = ((p + 0.0f) % 0.5f) / 0.5f // 0..1 across the sky during each half
    val cx = w * (0.1f + 0.8f * sunT)
    val cy = h * (0.45f - 0.35f * sin(sunT * 3.1416f))
    val r = min(w, h) * 0.06f
    if (p < 0.5f) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = 0.6f * alpha), Color.Transparent), center = Offset(cx, cy), radius = r * 3f), radius = r * 3f, center = Offset(cx, cy))
        drawCircle(Color(0xFFFFE9A8).copy(alpha = alpha), radius = r, center = Offset(cx, cy))
    } else {
        drawCircle(Color(0xFFF2F0E6).copy(alpha = alpha * 0.9f), radius = r * 0.8f, center = Offset(cx, cy))
        drawCircle(top.copy(alpha = alpha), radius = r * 0.7f, center = Offset(cx + r * 0.35f, cy - r * 0.15f))
    }
}

/** Clouds: soft puffs, happy faces, and the child's name. */
fun DrawScope.drawClouds(world: WorldSim) {
    val d = world.dayness
    val baseC = Color(
        0.72f + 0.28f * d,
        0.74f + 0.26f * d,
        0.86f + 0.14f * d,
    )
    for (c in world.clouds) {
        if (c.delay > 0f) continue
        val lit = world.beamLight(c.x, c.y)
        val base = if (lit > 0.02f) Color(
            baseC.red + (1f - baseC.red) * lit * 0.4f,
            baseC.green + (0.85f - baseC.green) * lit * 0.4f,
            baseC.blue + (0.55f - baseC.blue) * lit * 0.4f,
        ) else baseC
        val form = (c.age / 4f).coerceIn(0f, 1f)
        val out = ((c.life - c.age) / 5f).coerceIn(0f, 1f)
        val a = form * out
        if (a <= 0f) continue
        val spread = 1f + (1f - out) * 0.6f // puffs drift apart as the cloud fades
        if (c.kind == 2) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                textSize = (size.width * 0.6f / (c.text.length.coerceAtLeast(3) * 0.75f)).coerceAtMost(size.height * 0.12f)
                color = android.graphics.Color.argb((a * 150).toInt(), (base.red * 255).toInt(), (base.green * 255).toInt(), (base.blue * 255).toInt())
                maskFilter = android.graphics.BlurMaskFilter(textSize * 0.18f * spread, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            val nc = drawContext.canvas.nativeCanvas
            nc.drawText(c.shown, c.x, c.y, paint)
            paint.maskFilter = android.graphics.BlurMaskFilter(paint.textSize * 0.05f * spread, android.graphics.BlurMaskFilter.Blur.NORMAL)
            paint.alpha = (a * 220).toInt()
            nc.drawText(c.shown, c.x, c.y, paint)
            continue
        }
        for ((i, pf) in c.puffs.withIndex()) {
            val hole = c.holes[i]
            if (hole <= 0.02f) continue
            val center = Offset(c.x + pf[0] * c.size * spread, c.y + pf[1] * c.size * spread)
            val r = pf[2] * c.size * (0.6f + 0.4f * form) * hole
            drawCircle(
                Brush.radialGradient(
                    0f to base.copy(alpha = 0.75f * a),
                    0.7f to base.copy(alpha = 0.55f * a),
                    1f to base.copy(alpha = 0f),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
        if (c.kind == 1) {
            // a happy face
            drawCircle(base.copy(alpha = 0.8f * a), radius = c.size * 0.75f, center = Offset(c.x, c.y))
            val ink = Color(0xFF3A3550).copy(alpha = 0.75f * a)
            drawCircle(ink, radius = c.size * 0.08f, center = Offset(c.x - c.size * 0.28f, c.y - c.size * 0.12f))
            drawCircle(ink, radius = c.size * 0.08f, center = Offset(c.x + c.size * 0.28f, c.y - c.size * 0.12f))
            drawArc(
                ink, 20f, 140f, false,
                topLeft = Offset(c.x - c.size * 0.38f, c.y - c.size * 0.2f),
                size = Size(c.size * 0.76f, c.size * 0.5f),
                style = Stroke(width = c.size * 0.07f),
            )
            drawCircle(Color(0xFFFF8FA3).copy(alpha = 0.35f * a), radius = c.size * 0.1f, center = Offset(c.x - c.size * 0.45f, c.y + c.size * 0.08f))
            drawCircle(Color(0xFFFF8FA3).copy(alpha = 0.35f * a), radius = c.size * 0.1f, center = Offset(c.x + c.size * 0.45f, c.y + c.size * 0.08f))
        }
    }
}

/** Wind streaks: thin soft lines flying across the screen. */
fun DrawScope.drawWind(world: WorldSim) {
    for (st in world.streaks) {
        val a = sin((st[3] / st[4]).coerceIn(0f, 1f) * 3.1416f) * 0.22f
        if (a <= 0.01f) continue
        val y = st[1] + sin(st[3] * 3f + st[1]) * st[2] * 0.08f
        drawLine(Color.White.copy(alpha = a), Offset(st[0], y), Offset(st[0] - st[2], y + st[2] * 0.03f), 1.5.dp.toPx())
    }
}

/** Birds coming from far away and flying past in front of the screen. */
fun DrawScope.drawBirds(world: WorldSim) {
    val w = size.width
    val h = size.height
    val m = min(w, h)
    for (f in world.flocks) {
        val p = (f.t / f.dur).coerceIn(0f, 1f)
        // they come a bit closer but pass well off to the side, high up — never at the viewer
        val near = 0.15f + 0.6f * p.pow(2f)
        val startX = if (f.fromLeft) -w * 0.1f else w * 1.1f
        val endX = if (f.fromLeft) w * 1.3f else -w * 0.3f
        val cx = startX + (endX - startX) * p
        val cy = h * (0.1f + 0.08f * sin(p * 3.1416f))
        val bs = m * 0.045f * near
        val alpha = (p / 0.1f).coerceIn(0f, 1f) * 0.85f
        for (b in f.birds) {
            val dirX = if (f.fromLeft) 1f else -1f
            val bx = cx + b[0] * bs * 2.2f * dirX
            val by = cy + b[1] * bs * 2.2f
            val flap = sin(f.t * 9f + b[2])
            val path = Path().apply {
                moveTo(bx - bs, by - bs * 0.45f * flap)
                quadraticBezierTo(bx - bs * 0.45f, by - bs * 0.35f, bx, by)
                quadraticBezierTo(bx + bs * 0.45f, by - bs * 0.35f, bx + bs, by - bs * 0.45f * flap)
            }
            drawPath(path, Color(0xFF07060C).copy(alpha = alpha), style = Stroke(width = (bs * 0.14f).coerceAtLeast(1.5f)))
        }
    }
}
