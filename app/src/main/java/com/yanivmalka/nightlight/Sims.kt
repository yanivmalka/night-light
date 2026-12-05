package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A short-lived particle: a soft lava droplet or a glitter bit. */
class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val r: Float,
    val maxLife: Float,
    val hueShift: Float,
) {
    var life = maxLife
    val wobble = Random.nextFloat() * 6.283f
    /** Sparkles: chain-reaction generation (0 = does not pop other stars). */
    var gen = 0
}

private fun rnd(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

// ---------------------------------------------------------------- Lava

class Blob(var x: Float, var y: Float, var r: Float, val hueShift: Float, val phase: Float) {
    var vx = 0f
    var vy = 0f
    var alive = true
    var respawnIn = 0f
    var grow = 1f
    var spawned = false // created by the user (long press)
    var held = false // under a finger
    /** Jelly squash against the screen edges (x and y), and how fast it springs back. */
    var sqX = 0f
    var sqY = 0f
    var sqVX = 0f
    var sqVY = 0f
}

/** A lava "cloud" that briefly takes a funny shape — like shapes you spot in clouds. */
class ShapeBlob(
    val parts: Array<FloatArray>,
    var x: Float,
    var y: Float,
    val scale: Float,
    val hueShift: Float,
    val life: Float = 14f,
    val formTime: Float = 1.2f,
    /** > 0: a child's drawing, drawn as a line; points farther apart than this start a new line. */
    val lineGap: Float = 0f,
) {
    var age = 0f
    val wobble = Random.nextFloat() * 6.283f
    var dissolved = false
    var vx = 0f
    var vy = 0f
    /** Rotation (radians) and spin (radians per second): it tumbles like a rubber ball. */
    var angle = 0f
    var spin = 0f
    var held = false
    /**
     * Now and then a shape twinkles with little golden stars, inviting a touch (seconds left).
     * Touching or catching it then makes it happy: [joy] seconds of jumping, a smiling face,
     * rainbow colors and confetti.
     */
    var twinkle = 0f
    var twinkleTimer = rnd(3f, 8f)
    var joy = 0f
    val joyMax = 5f

    /** Radius of the whole shape (unit space). */
    val reach: Float = parts.maxOf { sqrt(it[0] * it[0] + it[1] * it[1]) + it[2] }
    /** Radius of gyration squared (unit space), for physical spinning. */
    val gyr2: Float = parts.map { it[0] * it[0] + it[1] * it[1] + it[2] * it[2] * 0.5f }.average().toFloat().coerceAtLeast(0.02f)

    private var cachedAngle = Float.NaN
    private var ca = 1f
    private var sa = 0f
    private fun rot() {
        if (angle != cachedAngle) {
            cachedAngle = angle
            ca = cos(angle)
            sa = sin(angle)
        }
    }

    /** World position of part [p] after rotation. */
    fun partX(p: FloatArray): Float {
        rot()
        return x + (p[0] * ca - p[1] * sa) * scale
    }

    fun partY(p: FloatArray): Float {
        rot()
        return y + (p[0] * sa + p[1] * ca) * scale
    }
}

/** A five-pointed star made of circles. */
private fun starShape(): Array<FloatArray> {
    val out = ArrayList<FloatArray>()
    out += floatArrayOf(0f, 0f, 0.32f)
    for (k in 0 until 5) {
        val a = -1.5708f + k * 1.2566f
        for ((d, r) in listOf(0.35f to 0.2f, 0.58f to 0.14f, 0.78f to 0.09f, 0.92f to 0.05f)) {
            out += floatArrayOf(cos(a) * d, sin(a) * d, r)
        }
    }
    return out.toTypedArray()
}

/** An old key: a round ring, a long shaft and two teeth. */
private fun keyShape(): Array<FloatArray> {
    val out = ArrayList<FloatArray>()
    for (k in 0 until 10) {
        val a = k * 0.6283f
        out += floatArrayOf(-0.6f + cos(a) * 0.27f, sin(a) * 0.27f, 0.09f)
    }
    var x = -0.3f
    while (x <= 0.85f) {
        out += floatArrayOf(x, 0f, 0.08f)
        x += 0.11f
    }
    for (tx in listOf(0.58f, 0.78f)) {
        out += floatArrayOf(tx, 0.12f, 0.07f)
        out += floatArrayOf(tx, 0.24f, 0.07f)
    }
    return out.toTypedArray()
}

/** Each shape is a set of circles (dx, dy, r) in unit space; y grows downwards. */
private val SHAPES: List<Array<FloatArray>> = listOf(
    // star
    starShape(),
    // candle with a flame
    arrayOf(
        floatArrayOf(0f, -0.25f, 0.17f), floatArrayOf(0f, 0f, 0.18f), floatArrayOf(0f, 0.25f, 0.18f),
        floatArrayOf(0f, 0.5f, 0.18f), floatArrayOf(0f, 0.72f, 0.18f),
        floatArrayOf(-0.3f, 0.88f, 0.12f), floatArrayOf(0.3f, 0.88f, 0.12f), floatArrayOf(0f, 0.9f, 0.15f),
        floatArrayOf(0f, -0.46f, 0.035f),
        floatArrayOf(0f, -0.64f, 0.13f), floatArrayOf(0f, -0.8f, 0.09f), floatArrayOf(0f, -0.93f, 0.05f),
    ),
    // key
    keyShape(),
    // duck
    arrayOf(
        floatArrayOf(0f, 0.2f, 0.45f), floatArrayOf(-0.35f, 0.25f, 0.35f), floatArrayOf(0.3f, 0.25f, 0.35f),
        floatArrayOf(-0.6f, 0.05f, 0.22f), floatArrayOf(-0.78f, -0.12f, 0.14f), floatArrayOf(0.38f, -0.1f, 0.2f),
        floatArrayOf(0.48f, -0.38f, 0.28f), floatArrayOf(0.8f, -0.32f, 0.12f), floatArrayOf(0.92f, -0.3f, 0.08f),
    ),
    // apple
    arrayOf(
        floatArrayOf(-0.25f, 0.05f, 0.45f), floatArrayOf(0.25f, 0.05f, 0.45f), floatArrayOf(0f, 0.3f, 0.42f),
        floatArrayOf(-0.15f, -0.2f, 0.3f), floatArrayOf(0.15f, -0.2f, 0.3f), floatArrayOf(0f, -0.55f, 0.06f),
        floatArrayOf(0.03f, -0.66f, 0.05f), floatArrayOf(0.2f, -0.62f, 0.1f), floatArrayOf(0.32f, -0.66f, 0.07f),
    ),
    // shirt
    arrayOf(
        floatArrayOf(-0.25f, 0f, 0.3f), floatArrayOf(0.25f, 0f, 0.3f), floatArrayOf(-0.25f, 0.4f, 0.3f),
        floatArrayOf(0.25f, 0.4f, 0.3f), floatArrayOf(0f, 0.2f, 0.32f), floatArrayOf(-0.3f, -0.3f, 0.24f),
        floatArrayOf(0.3f, -0.3f, 0.24f), floatArrayOf(-0.55f, -0.35f, 0.2f), floatArrayOf(0.55f, -0.35f, 0.2f),
        floatArrayOf(-0.8f, -0.2f, 0.17f), floatArrayOf(0.8f, -0.2f, 0.17f), floatArrayOf(-0.95f, -0.05f, 0.13f),
        floatArrayOf(0.95f, -0.05f, 0.13f),
    ),
    // pants
    arrayOf(
        floatArrayOf(-0.3f, -0.6f, 0.2f), floatArrayOf(0f, -0.6f, 0.2f), floatArrayOf(0.3f, -0.6f, 0.2f),
        floatArrayOf(-0.22f, -0.3f, 0.26f), floatArrayOf(0.22f, -0.3f, 0.26f),
        floatArrayOf(-0.3f, 0f, 0.22f), floatArrayOf(-0.33f, 0.3f, 0.2f), floatArrayOf(-0.36f, 0.6f, 0.19f),
        floatArrayOf(-0.38f, 0.88f, 0.18f), floatArrayOf(0.3f, 0f, 0.22f), floatArrayOf(0.33f, 0.3f, 0.2f),
        floatArrayOf(0.36f, 0.6f, 0.19f), floatArrayOf(0.38f, 0.88f, 0.18f),
    ),
    // loaf of bread
    arrayOf(
        floatArrayOf(-0.6f, 0.1f, 0.3f), floatArrayOf(-0.3f, -0.05f, 0.38f), floatArrayOf(0f, -0.1f, 0.4f),
        floatArrayOf(0.3f, -0.05f, 0.38f), floatArrayOf(0.6f, 0.1f, 0.3f), floatArrayOf(-0.45f, 0.25f, 0.25f),
        floatArrayOf(0f, 0.25f, 0.3f), floatArrayOf(0.45f, 0.25f, 0.25f),
    ),
    // heart
    arrayOf(
        floatArrayOf(-0.3f, -0.2f, 0.35f), floatArrayOf(0.3f, -0.2f, 0.35f), floatArrayOf(0f, 0.1f, 0.35f),
        floatArrayOf(-0.2f, 0.3f, 0.25f), floatArrayOf(0.2f, 0.3f, 0.25f), floatArrayOf(0f, 0.55f, 0.18f),
        floatArrayOf(0f, 0.72f, 0.1f),
    ),
    // fish
    arrayOf(
        floatArrayOf(0f, 0f, 0.35f), floatArrayOf(-0.3f, 0f, 0.3f), floatArrayOf(0.3f, 0f, 0.3f),
        floatArrayOf(0.55f, 0f, 0.18f), floatArrayOf(-0.72f, -0.25f, 0.18f), floatArrayOf(-0.72f, 0.25f, 0.18f),
        floatArrayOf(-0.56f, 0f, 0.12f),
    ),
    // cat face
    arrayOf(
        floatArrayOf(0f, 0f, 0.5f), floatArrayOf(-0.35f, -0.45f, 0.17f), floatArrayOf(0.35f, -0.45f, 0.17f),
        floatArrayOf(-0.42f, -0.6f, 0.09f), floatArrayOf(0.42f, -0.6f, 0.09f),
        floatArrayOf(-0.55f, 0.15f, 0.06f), floatArrayOf(-0.7f, 0.12f, 0.05f), floatArrayOf(0.55f, 0.15f, 0.06f),
        floatArrayOf(0.7f, 0.12f, 0.05f),
    ),
    // snowman
    arrayOf(
        floatArrayOf(0f, 0.45f, 0.42f), floatArrayOf(0f, -0.1f, 0.3f), floatArrayOf(0f, -0.52f, 0.2f),
        floatArrayOf(-0.38f, -0.15f, 0.07f), floatArrayOf(-0.5f, -0.25f, 0.06f), floatArrayOf(0.38f, -0.15f, 0.07f),
        floatArrayOf(0.5f, -0.25f, 0.06f),
    ),
)

/** Indexes of the star, candle, key and heart. */
private val FAVORITES = listOf(0, 1, 2, 8)

/**
 * An echo of a child's drawing, drawn by the night light itself in the background,
 * at different sizes and depths (far = small and faint, near = big and brighter).
 */
class Echo(
    val parts: Array<FloatArray>,
    var x: Float,
    var y: Float,
    val scale: Float,
    val depth: Float, // 0 near .. 1 far
    val vx: Float,
    val vy: Float,
    val spin: Float,
    val life: Float,
    val hueShift: Float,
    val lineGap: Float,
) {
    var age = 0f
    var angle = Random.nextFloat() * 0.6f - 0.3f
    var windVx = 0f
}

class LavaSim {
    /** Touch feedback (vibration) for user actions. */
    var listener: ((Haptic) -> Unit)? = null
    val blobs = ArrayList<Blob>()
    val bubbles = ArrayList<Particle>()
    val shapes = ArrayList<ShapeBlob>()
    var w = 0f
    var h = 0f
    var density = 1f
    private var t = 0f
    private var lastShape = -1

    // Finger drawing that turns into a lava cloud
    val drawing = ArrayList<Offset>()
    /** Lines being drawn right now, one per finger. */
    val activeStrokes = HashMap<Long, ArrayList<Offset>>()
    /** Real seconds since start. */
    var clock = 0f
        private set
    private var drawingStartedAt = 0f
    private var strokeEndedAt = 0f
    /** The child's recent drawings, and their echoes drawn in the background for a while. */
    private val drawings = ArrayList<Array<FloatArray>>()
    private val echoGaps = ArrayList<Float>()
    val echoes = ArrayList<Echo>()
    private var echoUntil = 0f
    private var echoTimer = 0f
    private var echoCount = 0

    /** After a shake, walls are off for a moment so things can roll off the screen. */
    private var wallsOff = 0f

    /** How the phone was just tilted (screen units, about -1..1): bubbles roll slowly that way. */
    private var tiltX = 0f
    private var tiltY = 0f

    fun tilt(x: Float, y: Float) {
        tiltX = x
        tiltY = y
    }

    fun ensure(width: Float, height: Float, dens: Float) {
        if (width <= 0f || height <= 0f) return
        density = dens
        if (blobs.isEmpty() || width != w || height != h) {
            w = width
            h = height
            blobs.clear()
            bubbles.clear()
            shapes.clear()
            val m = min(w, h)
            repeat(7) { i ->
                blobs += Blob(
                    x = Random.nextFloat() * w,
                    y = Random.nextFloat() * h,
                    r = m * rnd(0.16f, 0.28f),
                    hueShift = (i - 3) * 10f,
                    phase = Random.nextFloat() * 6.283f,
                )
            }
        }
    }

    fun step(dt: Float, speed: Float, music: Float) {
        if (w <= 0f) return
        val k = speed * (1f + 0.8f * music)
        t += dt * k
        clock += dt
        if (drawing.isNotEmpty() || activeStrokes.isNotEmpty()) {
            // lifting the finger leaves a short pause to add more lines, then it comes alive
            if (activeStrokes.isEmpty() && clock - strokeEndedAt > 1.2f) finishDrawing()
            // drawing time is limited
            else if (clock - drawingStartedAt > 10f) {
                for (st in activeStrokes.values) drawing.addAll(st)
                activeStrokes.clear()
                finishDrawing()
            }
        }
        val m = min(w, h)
        val damp = exp(-0.9f * dt)
        val iterB = blobs.iterator()
        while (iterB.hasNext()) {
            val b = iterB.next()
            if (b.held) {
                b.grow = min(1.7f, b.grow + dt * 1.1f) // keeps growing while you hold
                continue
            }
            if (!b.alive) {
                if (b.spawned) {
                    iterB.remove()
                    continue
                }
                b.respawnIn -= dt
                if (b.respawnIn <= 0f) {
                    b.alive = true
                    b.grow = 0f
                    b.x = Random.nextFloat() * w
                    b.y = h * rnd(0.6f, 1f)
                    b.vx = 0f
                    b.vy = -m * 0.05f
                }
                continue
            }
            if (b.grow < 1f) b.grow = min(1f, b.grow + dt * 0.4f)
            // lava-lamp flow: slow rise/fall + sideways wander
            b.vx += cos(t * 0.23f + b.phase) * m * 0.025f * k * dt
            b.vy += sin(t * 0.17f + b.phase * 1.3f) * m * 0.035f * k * dt
            // tilting the phone: bubbles roll slowly downhill (little ones more than big ones)
            val tk = if (b.spawned) 1.1f else 0.55f
            b.vx += tiltX * m * tk * dt
            b.vy += tiltY * m * tk * dt
            // soft springy walls, like water bubbles: they squash a little and bounce back slowly
            // (off for a moment after a shake: blobs roll out and come back later)
            val rr0 = b.r * b.grow
            var sqTX = 0f
            var sqTY = 0f
            if (wallsOff <= 0f) {
                val e = rr0 * 0.55f
                if (b.x < e) { b.vx += (e - b.x) * 7f * dt; sqTX = (e - b.x) / rr0.coerceAtLeast(1f) }
                if (b.x > w - e) { b.vx -= (b.x - (w - e)) * 7f * dt; sqTX = (b.x - (w - e)) / rr0.coerceAtLeast(1f) }
                if (b.y < e) { b.vy += (e - b.y) * 7f * dt; sqTY = (e - b.y) / rr0.coerceAtLeast(1f) }
                if (b.y > h - e) { b.vy -= (b.y - (h - e)) * 7f * dt; sqTY = (b.y - (h - e)) / rr0.coerceAtLeast(1f) }
                // jelly: the squash follows the wall with a slow wobble
                b.sqVX += ((sqTX.coerceAtMost(0.35f) - b.sqX) * 55f - b.sqVX * 4f) * dt
                b.sqVY += ((sqTY.coerceAtMost(0.35f) - b.sqY) * 55f - b.sqVY * 4f) * dt
                b.sqX = (b.sqX + b.sqVX * dt).coerceIn(-0.25f, 0.4f)
                b.sqY = (b.sqY + b.sqVY * dt).coerceIn(-0.25f, 0.4f)
            } else {
                val rr = b.r * b.grow
                if (b.x < -rr || b.x > w + rr || b.y < -rr || b.y > h + rr) {
                    b.alive = false
                    b.respawnIn = rnd(2f, 5f)
                    continue
                }
            }
            b.vx *= damp
            b.vy *= damp
            val sp = hypot(b.vx, b.vy)
            val maxSp = m * 1.8f
            if (sp > maxSp) {
                b.vx *= maxSp / sp
                b.vy *= maxSp / sp
            }
            b.x += b.vx * dt
            b.y += b.vy * dt
        }
        if (wallsOff > 0f) wallsOff -= dt
        stepShapes(dt, m)
        stepBubbles(dt, m)
        stepEchoes(dt, m)
    }

    /** Shaking the phone flings everything — lava rolls off the screen. [dir] in screen units. */
    fun shake(dir: Offset, strength: Float) {
        if (w <= 0f) return
        val m = min(w, h)
        // gentle, like things moving in water
        val k = m * 0.9f * strength
        wallsOff = 3f
        for (b in blobs) {
            if (!b.alive || b.held) continue
            b.vx += dir.x * k * rnd(0.7f, 1.3f)
            b.vy += dir.y * k * rnd(0.7f, 1.3f)
        }
        for (s in shapes) {
            s.vx += dir.x * k
            s.vy += dir.y * k
        }
        for (p in bubbles) {
            p.vx += dir.x * k
            p.vy += dir.y * k
        }
        listener?.invoke(Haptic.SPLASH)
    }

    private fun stepShapes(dt: Float, m: Float) {
        val iter = shapes.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            s.age += dt
            if (s.held) {
                // in the hand it doesn't dissolve
                s.age = min(s.age, max(s.formTime, s.life - 4f))
                stepJoy(s, dt, m) // still happy in the hand
                continue
            }
            stepJoy(s, dt, m)
            // rubber ball: flies, spins, and slowly loses speed (a soft wobble keeps it alive)
            s.vx += sin(s.age * 0.8f + s.wobble) * m * 0.02f * dt
            s.vy += cos(s.age * 0.6f + s.wobble) * m * 0.015f * dt
            val sd = exp(-0.55f * dt)
            s.vx *= sd
            s.vy *= sd
            s.spin *= exp(-0.7f * dt)
            // clouds drift a little with the tilt too
            s.vx += tiltX * m * 0.35f * dt
            s.vy += tiltY * m * 0.35f * dt
            val sp = hypot(s.vx, s.vy)
            val maxSp = m * 6f
            if (sp > maxSp) {
                s.vx *= maxSp / sp
                s.vy *= maxSp / sp
            }
            s.spin = s.spin.coerceIn(-18f, 18f)
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.angle += s.spin * dt
            if (wallsOff > 0f) {
                // after a shake things roll off the screen
                val rr = s.reach * s.scale
                if (s.x < -rr || s.x > w + rr || s.y < -rr || s.y > h + rr) {
                    iter.remove()
                    continue
                }
            } else {
                bounceWalls(s)
            }
            if (!s.dissolved && s.age > s.life - 1.2f) {
                s.dissolved = true
                s.twinkle = 0f
                s.joy = 0f
                for (p in s.parts) {
                    val cx = s.partX(p)
                    val cy = s.partY(p)
                    val perPart = (6 + p[2] * 40).toInt().coerceAtMost((320 / s.parts.size).coerceAtLeast(2))
                    burstBubbles(cx, cy, p[2] * s.scale, perPart, s.hueShift)
                }
            }
            if (s.age >= s.life) iter.remove()
        }
    }

    /** The golden twinkle that invites a touch, and the happy dance after it. */
    private fun stepJoy(s: ShapeBlob, dt: Float, m: Float) {
        if (s.dissolved) return
        if (s.joy > 0f) {
            s.joy = max(0f, s.joy - dt)
            val j = s.joy
            // happy little hops, about one a second, and a wiggle
            val before = (j + dt) * 1.1f
            if (before.toInt() != (j * 1.1f).toInt() && j > 0.6f) {
                s.vy -= m * rnd(0.5f, 0.75f)
                s.spin += rnd(-2.5f, 2.5f)
                listener?.invoke(Haptic.SMALL)
            }
            // confetti keeps falling from it
            if (Random.nextFloat() < dt * 14f * min(1f, j)) confetti(s, 1)
            return
        }
        if (s.twinkle > 0f) {
            s.twinkle = max(0f, s.twinkle - dt)
            return
        }
        s.twinkleTimer -= dt
        if (s.twinkleTimer <= 0f) {
            s.twinkleTimer = rnd(5f, 10f)
            if (Random.nextFloat() < 0.6f) s.twinkle = rnd(6f, 9f)
        }
    }

    /** Colorful confetti from a happy shape. */
    private fun confetti(s: ShapeBlob, count: Int) {
        val m = min(w, h)
        repeat(count) {
            val p = s.parts[Random.nextInt(s.parts.size)]
            val a = rnd(-2.6f, -0.5f) // mostly upwards
            val sp = m * rnd(0.25f, 0.8f)
            bubbles += Particle(
                s.partX(p), s.partY(p), cos(a) * sp, sin(a) * sp,
                r = density * rnd(3f, 7f), maxLife = rnd(1.6f, 3f), hueShift = rnd(0f, 360f),
            ).also { it.gen = -1 } // -1 = confetti: drawn in bright rainbow colors
        }
        trim()
    }

    /** The child caught a twinkling shape: it jumps with joy, smiles, shines in rainbow colors and throws confetti. */
    fun celebrate(s: ShapeBlob) {
        val m = min(w, h)
        val first = s.joy <= 0f
        s.twinkle = 0f
        s.joy = s.joyMax
        // a happy shape stays a while longer
        s.age = min(s.age, max(s.formTime, s.life - s.joyMax - 4f))
        if (!s.held) {
            s.vy = -m * rnd(0.9f, 1.3f)
            s.spin += rnd(-4f, 4f)
        }
        confetti(s, if (first) 45 else 20)
        listener?.invoke(Haptic.BLOOPS)
    }

    /** The screen edges are the frame: shapes bounce off them like rubber balls and start to spin. */
    private fun bounceWalls(s: ShapeBlob) {
        val e = 0.82f // bounciness
        val mu = 0.35f // grip on the wall, which makes it spin
        val inertia = s.gyr2 * s.scale * s.scale
        // walls: (normal x, normal y, wall position along the normal)
        for (wall in 0 until 4) {
            val nx = when (wall) { 0 -> 1f; 1 -> -1f; else -> 0f }
            val ny = when (wall) { 2 -> 1f; 3 -> -1f; else -> 0f }
            var pen = 0f
            var cx = 0f
            var cy = 0f
            for (p in s.parts) {
                val px = s.partX(p)
                val py = s.partY(p)
                val r = p[2] * s.scale
                val d = when (wall) {
                    0 -> r - px
                    1 -> px + r - w
                    2 -> r - py
                    else -> py + r - h
                }
                if (d > pen) {
                    pen = d
                    cx = px - nx * r
                    cy = py - ny * r
                }
            }
            if (pen <= 0f) continue
            s.x += nx * pen
            s.y += ny * pen
            val rx = cx - s.x
            val ry = cy - s.y
            // velocity of the contact point
            val vcx = s.vx - s.spin * ry
            val vcy = s.vy + s.spin * rx
            val vn = vcx * nx + vcy * ny
            if (vn >= 0f) continue
            val rn = rx * ny - ry * nx
            val j = -(1f + e) * vn / (1f + rn * rn / inertia)
            s.vx += j * nx
            s.vy += j * ny
            s.spin += rn * j / inertia
            // friction along the wall turns sliding into spinning
            val tx = -ny
            val ty = nx
            val vt = (s.vx - s.spin * ry) * tx + (s.vy + s.spin * rx) * ty
            val rt = rx * ty - ry * tx
            var jt = -vt / (1f + rt * rt / inertia)
            jt = jt.coerceIn(-mu * j, mu * j)
            s.vx += jt * tx
            s.vy += jt * ty
            s.spin += rt * jt / inertia
            if (j > min(w, h) * 0.6f) listener?.invoke(Haptic.SMALL)
        }
    }

    /** A shape under the finger, or null. */
    fun shapeAt(pos: Offset): ShapeBlob? {
        for (s in shapes.asReversed()) {
            if (s.dissolved) continue
            // a twinkling shape is easy to catch: its little stars count too
            if (s.twinkle > 0f && hypot(s.x - pos.x, s.y - pos.y) < s.reach * s.scale * 1.15f + 8f * density) return s
            val hit = s.parts.any { pt ->
                hypot(s.partX(pt) - pos.x, s.partY(pt) - pos.y) < pt[2] * s.scale * 1.3f + 14f * density
            }
            if (hit) return s
        }
        return null
    }

    // Grabbing a shape: it follows the finger and is thrown with the finger's speed.
    // [grab] returns where the finger holds it (relative to its middle).
    fun grab(s: ShapeBlob, pos: Offset): Offset {
        s.held = true
        s.vx = 0f
        s.vy = 0f
        if (s.twinkle > 0f) celebrate(s) else listener?.invoke(Haptic.SMALL)
        return Offset(pos.x - s.x, pos.y - s.y)
    }

    fun moveGrab(s: ShapeBlob, pos: Offset, off: Offset) {
        s.x = pos.x - off.x
        s.y = pos.y - off.y
        s.spin *= 0.9f
    }

    fun release(s: ShapeBlob, vx: Float, vy: Float, off: Offset) {
        val grabDX = off.x
        val grabDY = off.y
        s.held = false
        val m = min(w, h)
        s.vx = vx.coerceIn(-m * 6f, m * 6f)
        s.vy = vy.coerceIn(-m * 6f, m * 6f)
        // thrown off-center: it spins
        val inertia = s.gyr2 * s.scale * s.scale
        s.spin = ((grabDX * s.vy - grabDY * s.vx) / (inertia + grabDX * grabDX + grabDY * grabDY)).coerceIn(-14f, 14f)
        if (hypot(s.vx, s.vy) > m * 0.5f) listener?.invoke(Haptic.SPLASH)
    }

    private fun stepEchoes(dt: Float, m: Float) {
        if (drawings.isNotEmpty() && clock < echoUntil && echoCount < 10) {
            echoTimer -= dt
            if (echoTimer <= 0f && echoes.size < 5) {
                echoTimer = rnd(2.5f, 5f)
                echoCount++
                val near = Random.nextFloat() * Random.nextFloat() // mostly far away
                val depth = 1f - near
                val dir = if (Random.nextBoolean()) 1f else -1f
                val size = 0.3f + 1.2f * near
                val pick = Random.nextInt(drawings.size)
                val parts = drawings[pick]
                val gap = echoGaps.getOrElse(pick) { 0.5f }
                val reach = parts.maxOf { kotlin.math.abs(it[0]) + it[2] } * 100f * size
                echoes += Echo(
                    parts,
                    x = if (Random.nextFloat() < 0.5f) w * rnd(0.1f, 0.9f) else (if (dir > 0) -reach else w + reach),
                    y = h * rnd(0.12f, 0.8f),
                    scale = 100f * size,
                    depth = depth,
                    vx = dir * m * rnd(0.02f, 0.05f) * (0.4f + near),
                    vy = -m * rnd(0f, 0.015f),
                    spin = rnd(-0.12f, 0.12f),
                    life = rnd(12f, 22f),
                    hueShift = rnd(-40f, 40f),
                    lineGap = gap,
                )
                echoes.sortByDescending { it.depth } // far ones are drawn first
            }
        } else if (clock >= echoUntil) {
            drawings.clear()
            echoGaps.clear()
        }
        val it = echoes.iterator()
        while (it.hasNext()) {
            val e = it.next()
            e.age += dt
            e.x += (e.vx + e.windVx) * dt
            e.windVx *= exp(-0.8f * dt)
            e.y += e.vy * dt
            e.angle += e.spin * dt
            if (e.age >= e.life) it.remove()
        }
    }

    private fun stepBubbles(dt: Float, m: Float) {
        val d = exp(-1.6f * dt)
        val iter = bubbles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                iter.remove()
                continue
            }
            if (p.gen == -1) p.vy += m * 0.35f * dt // confetti falls softly
            else p.vy -= m * 0.1f * dt // buoyancy: droplets float up
            p.vx += sin(t * 3f + p.wobble) * m * 0.04f * dt
            p.vx += tiltX * m * 0.9f * dt
            p.vy += tiltY * m * 0.9f * dt
            p.vx *= d
            p.vy *= d
            p.x += p.vx * dt
            p.y += p.vy * dt
            // little droplets bounce softly off the edges too
            if (wallsOff <= 0f) {
                if (p.x < p.r && p.vx < 0f) p.vx = -p.vx * 0.55f
                if (p.x > w - p.r && p.vx > 0f) p.vx = -p.vx * 0.55f
                if (p.y < p.r && p.vy < 0f) p.vy = -p.vy * 0.55f
                if (p.y > h - p.r && p.vy > 0f) p.vy = -p.vy * 0.55f
            }
        }
    }

    fun tap(pos: Offset) {
        // funny shapes and drawings pop too
        for (s in shapes) {
            if (s.dissolved) continue
            if (s.twinkle > 0f && hypot(s.x - pos.x, s.y - pos.y) < s.reach * s.scale * 1.15f + 8f * density) {
                celebrate(s)
                return
            }
            val hitShape = s.parts.any { pt ->
                hypot(s.partX(pt) - pos.x, s.partY(pt) - pos.y) < pt[2] * s.scale * 1.3f + 10f * density
            }
            if (hitShape && s.joy > 0f) {
                celebrate(s) // still happy: one more jump
                return
            }
            if (hitShape) {
                s.age = max(s.age, s.life - 1.2f)
                listener?.invoke(Haptic.BLOOPS)
                return
            }
        }
        var hit: Blob? = null
        var best = Float.MAX_VALUE
        for (b in blobs) {
            if (!b.alive) continue
            val rel = hypot(b.x - pos.x, b.y - pos.y) / (b.r * b.grow).coerceAtLeast(1f)
            if (rel < best) {
                best = rel
                hit = b
            }
        }
        if (hit != null && best < 0.9f) {
            pop(hit)
            listener?.invoke(Haptic.POP)
        } else {
            // a little tap makes a little bubble
            smallBubble(pos)
            splash(pos, 6, 0.2f)
            listener?.invoke(Haptic.SMALL)
        }
    }

    private fun smallBubble(pos: Offset) {
        val small = blobs.filter { it.spawned && it.alive && it.r < min(w, h) * 0.1f }
        if (small.size >= 10) pop(small.first())
        val b = Blob(pos.x, pos.y, min(w, h) * rnd(0.05f, 0.08f), rnd(-25f, 25f), Random.nextFloat() * 6.283f)
        b.grow = 0.2f
        b.spawned = true
        b.vy = -min(w, h) * 0.08f
        blobs += b
    }

    /** A light shield somewhere (on a creature): lava, shapes and droplets are pushed away. */
    fun repelAt(x: Float, y: Float, r: Float, dt: Float) {
        val m = min(w, h)
        for (b in blobs) {
            if (!b.alive || b.held) continue
            val dx = b.x - x
            val dy = b.y - y
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val touch = r + b.r * b.grow * 0.45f
            if (d < touch) {
                val f = (1f - d / touch) * m * 9f * dt
                b.vx += dx / d * f
                b.vy += dy / d * f
            }
        }
        for (o in shapes) {
            if (o.held) continue
            val dx = o.x - x
            val dy = o.y - y
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val touch = r + o.reach * o.scale * 0.8f
            if (d < touch) {
                val f = (1f - d / touch) * m * 10f * dt
                o.vx += dx / d * f
                o.vy += dy / d * f
            }
        }
        for (p in bubbles) {
            val dx = p.x - x
            val dy = p.y - y
            val d = hypot(dx, dy).coerceAtLeast(1f)
            if (d < r) {
                p.vx += dx / d * m * 6f * dt
                p.vy += dy / d * m * 6f * dt
            }
        }
    }

    /** The wind pushes everything sideways a little; light things more. [force] in px/s². */
    fun wind(force: Float, dt: Float) {
        if (force == 0f) return
        for (b in blobs) if (b.alive && !b.held) b.vx += force * 0.25f * dt
        for (s in shapes) if (!s.held) {
            s.vx += force * 0.8f * dt
            s.spin += force / min(w, h) * 0.4f * dt
        }
        for (p in bubbles) p.vx += force * 1.5f * dt
        for (e in echoes) e.windVx += force * 0.5f * dt * (1.2f - e.depth)
    }

    /** A long press turns the growing bubble into a special shape (star, candle, key, heart...). */
    fun holdToShape(b: Blob, pos: Offset) {
        blobs.remove(b)
        spawnShape(pos, favorite = true)
    }

    /** Double tap: a funny lava shape appears, floats a bit and dissolves. */
    fun spawnShape(pos: Offset, haptic: Boolean = true, favorite: Boolean = false) {
        if (w <= 0f) return
        // stars, candles, keys and hearts come up more often
        var idx = if (favorite || Random.nextFloat() < 0.55f) FAVORITES.random() else Random.nextInt(SHAPES.size)
        if (idx == lastShape) idx = (idx + 1) % SHAPES.size
        lastShape = idx
        val scale = min(w, h) * 0.15f
        val x = pos.x.coerceIn(scale, (w - scale).coerceAtLeast(scale))
        val y = pos.y.coerceIn(scale, (h - scale).coerceAtLeast(scale))
        shapes += ShapeBlob(SHAPES[idx], x, y, scale, rnd(-20f, 20f)).apply {
            vx = min(w, h) * rnd(-0.15f, 0.15f)
            vy = -min(w, h) * rnd(0.05f, 0.15f)
        }
        if (haptic) listener?.invoke(Haptic.CREATE)
        if (shapes.size > 4) shapes.removeAt(0)
    }

    /** Bursts something that was popped (a creature, a cloud) into bubbles. */
    fun burstParts(parts: List<FloatArray>) {
        val per = (150 / parts.size.coerceAtLeast(1)).coerceIn(2, 10)
        for (p in parts) burstBubbles(p[0], p[1], p[2], per, rnd(-20f, 20f))
        listener?.invoke(Haptic.BLOOPS)
    }

    private fun pop(b: Blob) {
        b.alive = false
        b.respawnIn = rnd(3f, 6f)
        burstBubbles(b.x, b.y, b.r * b.grow, 55, b.hueShift, b.vx, b.vy)
    }

    private fun burstBubbles(x: Float, y: Float, radius: Float, count: Int, hue: Float, vx0: Float = 0f, vy0: Float = 0f) {
        val m = min(w, h)
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val dist = sqrt(Random.nextFloat()) * radius * 0.8f
            val sp = m * rnd(0.08f, 0.7f)
            bubbles += Particle(
                x = x + cos(a) * dist,
                y = y + sin(a) * dist,
                vx = cos(a) * sp + vx0,
                vy = sin(a) * sp + vy0,
                r = density * (4f + Random.nextFloat() * Random.nextFloat() * 22f),
                maxLife = rnd(1.8f, 4f),
                hueShift = hue + rnd(-12f, 12f),
            )
        }
        trim()
    }

    private fun splash(pos: Offset, count: Int, power: Float) {
        val m = min(w, h)
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val sp = m * power * rnd(0.2f, 1f)
            bubbles += Particle(
                pos.x, pos.y, cos(a) * sp, sin(a) * sp,
                r = density * rnd(3f, 10f), maxLife = rnd(1.2f, 2.5f), hueShift = rnd(-15f, 15f),
            )
        }
        trim()
    }

    /** Finger pushes nearby blobs and leaves a few droplets behind. */
    fun drag(pos: Offset, delta: Offset) {
        for (b in blobs) {
            if (!b.alive) continue
            val reach = b.r * b.grow * 1.3f
            val d = hypot(b.x - pos.x, b.y - pos.y)
            if (d < reach) {
                val wgt = 1f - d / reach
                b.vx += delta.x * 14f * wgt
                b.vy += delta.y * 14f * wgt
                b.x += delta.x * 0.4f * wgt
                b.y += delta.y * 0.4f * wgt
            }
        }
        if (Random.nextFloat() < 0.3f) {
            bubbles += Particle(
                pos.x, pos.y, delta.x * rnd(2f, 6f), delta.y * rnd(2f, 6f),
                r = density * rnd(3f, 9f), maxLife = rnd(0.9f, 2f), hueShift = rnd(-15f, 15f),
            )
            trim()
        }
    }

    /**
     * Blowing on the microphone (bottom of the phone): things near it fly away,
     * fluttering like cotton wool. [strength] is 0..1.
     */
    fun blow(strength: Float, dt: Float, fromBottom: Float = 1f) {
        if (w <= 0f || strength <= 0.02f) return
        val m = min(w, h)
        val sx = w / 2f
        val sy = -m * 0.1f + (h + m * 0.2f) * fromBottom
        val reach = h * 0.75f
        fun push(x: Float, y: Float, seed: Float, mass: Float): Offset {
            val dx = x - sx
            val dy = y - sy
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val fall = exp(-d / reach)
            val f = strength * fall * m * 9f / mass
            val flutter = sin(t * 7f + seed) * 0.6f
            val lift = if (fromBottom > 0.5f) -0.3f else 0.3f
            return Offset((dx / d + flutter) * f * dt, (dy / d + lift) * f * dt)
        }
        for (b in blobs) {
            if (!b.alive || b.held) continue
            val p = push(b.x, b.y, b.phase, 1f + b.r / m * 2f)
            b.vx += p.x
            b.vy += p.y
        }
        for (p in bubbles) {
            val f = push(p.x, p.y, p.wobble, 0.5f)
            p.vx += f.x
            p.vy += f.y
        }
        // drawings and funny shapes fly away like paper in the wind
        for (s in shapes) {
            val f = push(s.x, s.y, s.wobble, 1.2f)
            s.vx += f.x
            s.vy += f.y
        }
    }

    private fun inkCount() = drawing.size + activeStrokes.values.sumOf { it.size }

    fun startDraw(id: Long, pos: Offset) {
        if (w <= 0f) return
        if (drawing.isEmpty() && activeStrokes.isEmpty()) drawingStartedAt = clock
        activeStrokes[id] = arrayListOf(pos)
    }

    fun moveDraw(id: Long, pos: Offset) {
        val st = activeStrokes[id] ?: return
        val minD = 7f * density
        val last = st.last()
        val d = hypot(pos.x - last.x, pos.y - last.y)
        if (d < minD) return
        val steps = (d / minD).toInt().coerceIn(1, 40)
        for (i in 1..steps) {
            if (inkCount() >= 600) return
            val f = i / steps.toFloat()
            st += Offset(last.x + (pos.x - last.x) * f, last.y + (pos.y - last.y) * f)
        }
    }

    fun endDraw(id: Long) {
        val st = activeStrokes.remove(id) ?: return
        drawing.addAll(st)
        strokeEndedAt = clock
    }

    private fun finishDrawing() {
        if (drawing.isEmpty()) return
        var cx = 0f
        var cy = 0f
        for (p in drawing) {
            cx += p.x
            cy += p.y
        }
        cx /= drawing.size
        cy /= drawing.size
        val unit = 100f
        val stride0 = (drawing.size + 199) / 200
        val r = 12f * density / unit
        val parts = Array((drawing.size + stride0 - 1) / stride0) { i ->
            val p = drawing[i * stride0]
            floatArrayOf((p.x - cx) / unit, (p.y - cy) / unit, r)
        }
        // drawn as a smooth glowing line (a new line starts where the points jump)
        shapes += ShapeBlob(parts, cx, cy, unit, rnd(-15f, 15f), life = 14f, formTime = 0.6f,
            lineGap = 7f * density * stride0 * 2.5f / unit)
        // remember it: the night light will draw it again in the background for a while
        val stride = (parts.size / 80).coerceAtLeast(1)
        drawings += Array((parts.size + stride - 1) / stride) { i -> parts[i * stride].copyOf().also { it[2] = r * 1.15f } }
        echoGaps += 7f * density * stride0 * stride * 2.5f / unit
        if (echoGaps.size > drawings.size) echoGaps.removeAt(0)
        if (drawings.size > 5) {
            drawings.removeAt(0)
            if (echoGaps.size > 4) echoGaps.removeAt(0)
        }
        // at most 10 echoes, within about a minute
        echoUntil = clock + 60f
        echoCount = 0
        echoTimer = rnd(2f, 4f)
        if (shapes.size > 4) shapes.removeAt(0)
        drawing.clear()
        listener?.invoke(Haptic.CREATE)
    }

    /** Long press: a new lava bubble grows under the finger. */
    fun startHold(pos: Offset): Blob? {
        if (w <= 0f) return null
        // keep the lamp from getting crowded
        val userBlobs = blobs.filter { it.spawned && it.alive && it.r >= min(w, h) * 0.1f }
        if (userBlobs.size >= 6) userBlobs.first().let { pop(it) }
        val b = Blob(pos.x, pos.y, min(w, h) * 0.2f, rnd(-25f, 25f), Random.nextFloat() * 6.283f)
        b.grow = 0.5f
        b.spawned = true
        b.held = true
        blobs += b
        listener?.invoke(Haptic.CREATE)
        return b
    }

    fun moveHold(b: Blob, pos: Offset) {
        b.x = pos.x
        b.y = pos.y
    }

    fun endHold(b: Blob, vx: Float, vy: Float) {
        b.held = false
        b.vx = vx.coerceIn(-w * 2f, w * 2f)
        b.vy = vy.coerceIn(-h * 2f, h * 2f)
    }

    private fun trim() {
        while (bubbles.size > 420) bubbles.removeAt(0)
    }
}

// ---------------------------------------------------------------- Sparkles

class Star(
    var x: Float, // normalized 0..1
    var y: Float,
    val phase: Float,
    val speed: Float,
    val size: Float, // dp
    val hueShift: Float,
) {
    var alive = true
    var respawnIn = 0f
    var fadeIn = 1f
    var vx = 0f // normalized units per second (blown by wind)
    var vy = 0f
}

class SparkleSim {
    var listener: ((Haptic) -> Unit)? = null
    val stars = List(150) {
        Star(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 6.283f, rnd(0.5f, 2.5f), rnd(1.5f, 5f), rnd(-30f, 30f))
    }
    val bits = ArrayList<Particle>()
    var w = 0f
    var h = 0f
    var density = 1f
    var t = 0f
        private set
    private val holds = HashMap<Long, Offset>()

    fun ensure(width: Float, height: Float, dens: Float) {
        w = width
        h = height
        density = dens
    }

    fun step(dt: Float, speed: Float, music: Float) {
        val k = speed * (1f + 0.8f * music)
        t += dt * (0.4f + k)
        for (s in stars) {
            if (!s.alive) {
                s.respawnIn -= dt
                if (s.respawnIn <= 0f) revive(s, Random.nextFloat(), Random.nextFloat())
                continue
            }
            if (s.fadeIn < 1f) s.fadeIn = min(1f, s.fadeIn + dt * 0.5f)
            s.y += dt * 0.004f * s.speed * k
            if (s.vx != 0f || s.vy != 0f) {
                s.x += s.vx * dt
                s.y += s.vy * dt
                val sd = exp(-1.5f * dt)
                s.vx *= sd
                s.vy *= sd
                if (s.x < 0f) s.x += 1f
                if (s.x > 1f) s.x -= 1f
                if (s.y < 0f) s.y += 1f
            }
            if (s.y > 1f) s.y -= 1f
        }
        for (hp in holds.values) fountain(hp, dt)

        val m = min(w, h).coerceAtLeast(1f)
        val chainR = 16f * density
        val d = exp(-2.2f * dt)
        val iter = bits.iterator()
        val newBursts = ArrayList<Triple<Offset, Float, Int>>()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                // some glitter settles and becomes a new twinkling star
                if (p.gen > 0 && Random.nextFloat() < 0.12f && w > 0f) {
                    stars.firstOrNull { !it.alive }?.let { revive(it, p.x / w, p.y / h) }
                }
                iter.remove()
                continue
            }
            p.vy += m * 0.05f * dt // drifts down slowly like glitter
            p.vx *= d
            p.vy *= d
            p.x += p.vx * dt
            p.y += p.vy * dt
            // chain reaction: flying glitter pops stars it touches
            if (p.gen in 1..2 && w > 0f) {
                for (s in stars) {
                    if (!s.alive) continue
                    if (hypot(s.x * w - p.x, s.y * h - p.y) < chainR) {
                        s.alive = false
                        s.respawnIn = rnd(3f, 7f)
                        newBursts += Triple(Offset(s.x * w, s.y * h), s.hueShift, p.gen + 1)
                        listener?.invoke(Haptic.SMALL)
                        p.gen = 0
                        break
                    }
                }
            }
        }
        for ((pos, hue, gen) in newBursts) burst(pos, 9, 0.22f, hue, gen)
    }

    private fun revive(s: Star, x: Float, y: Float) {
        s.alive = true
        s.fadeIn = 0f
        s.x = x.coerceIn(0f, 1f)
        s.y = y.coerceIn(0f, 1f)
    }

    private fun popStarsNear(pos: Offset, radius: Float, gen: Int): Int {
        var popped = 0
        for (s in stars) {
            if (!s.alive) continue
            val sx = s.x * w
            val sy = s.y * h
            if (hypot(sx - pos.x, sy - pos.y) < radius) {
                s.alive = false
                s.respawnIn = rnd(3f, 7f)
                burst(Offset(sx, sy), 9, 0.22f, s.hueShift, gen)
                popped++
            }
        }
        return popped
    }

    private fun burst(pos: Offset, count: Int, power: Float, hue: Float, gen: Int = 0) {
        val m = min(w, h).coerceAtLeast(1f)
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val sp = m * power * rnd(0.3f, 1f)
            bits += Particle(
                pos.x, pos.y, cos(a) * sp, sin(a) * sp,
                r = density * rnd(1f, 3.2f), maxLife = rnd(0.9f, 2.2f), hueShift = hue + rnd(-20f, 20f),
            ).also { it.gen = gen }
        }
        while (bits.size > 1000) bits.removeAt(0)
    }

    fun tap(pos: Offset) {
        popStarsNear(pos, 90f * density, 1)
        burst(pos, 40, 0.7f, 0f, 1)
        listener?.invoke(Haptic.POP)
    }

    /** Double tap: a big glitter bang that sets off a chain reaction. */
    fun bigBang(pos: Offset) {
        popStarsNear(pos, 160f * density, 2)
        burst(pos, 140, 1.3f, 0f, 1)
        listener?.invoke(Haptic.BANG)
    }

    fun drag(pos: Offset, delta: Offset) {
        if (popStarsNear(pos, 34f * density, 1) > 0) listener?.invoke(Haptic.SMALL)
        if (Random.nextFloat() < 0.6f) {
            bits += Particle(
                pos.x, pos.y, delta.x * rnd(3f, 8f) + rnd(-40f, 40f), delta.y * rnd(3f, 8f) + rnd(-40f, 40f),
                r = density * rnd(1f, 2.8f), maxLife = rnd(0.6f, 1.4f), hueShift = rnd(-30f, 30f),
            )
        }
    }

    /** Drawing with the finger leaves a line of glitter that slowly drifts and fades. */
    fun drawAt(pos: Offset) {
        repeat(2) {
            bits += Particle(
                pos.x + rnd(-4f, 4f) * density, pos.y + rnd(-4f, 4f) * density, rnd(-8f, 8f), rnd(-8f, 8f),
                r = density * rnd(1.2f, 3f), maxLife = rnd(3.5f, 6f), hueShift = rnd(-30f, 30f),
            )
        }
        while (bits.size > 1000) bits.removeAt(0)
    }

    /** Blowing on the microphone scatters nearby sparkles like dandelion fluff. */
    fun blow(strength: Float, dt: Float, fromBottom: Float = 1f) {
        if (w <= 0f || h <= 0f || strength <= 0.02f) return
        val sx = 0.5f
        val sy = -0.05f + 1.1f * fromBottom
        for (s in stars) {
            if (!s.alive) continue
            val dx = s.x - sx
            val dy = (s.y - sy) * (h / w)
            val d = hypot(dx, dy).coerceAtLeast(0.01f)
            val f = strength * exp(-d / 0.7f) * 2.2f / s.size * 3f
            val flutter = sin(t * 6f + s.phase) * 0.7f
            s.vx += (dx / d + flutter) * f * dt
            s.vy += (dy / d - 0.3f) * f * dt
        }
        val m = min(w, h)
        for (p in bits) {
            val dx = p.x - w * sx
            val dy = p.y - h * sy
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val f = strength * exp(-d / (h * 0.7f)) * m * 8f
            p.vx += (dx / d + sin(t * 8f + p.wobble) * 0.6f) * f * dt
            p.vy += (dy / d - 0.3f) * f * dt
        }
    }

    /** Shaking the phone sends the sparkles tumbling off the screen; new ones fade in later. */
    fun shake(dir: Offset, strength: Float) {
        if (w <= 0f) return
        val m = min(w, h)
        for (s in stars) {
            if (!s.alive || Random.nextFloat() > 0.75f) continue
            s.alive = false
            s.respawnIn = rnd(2f, 6f)
            val sp = m * strength * rnd(0.6f, 1.2f)
            bits += Particle(
                s.x * w, s.y * h, dir.x * sp + rnd(-60f, 60f), dir.y * sp + rnd(-60f, 60f),
                r = density * rnd(1.2f, 3f), maxLife = rnd(0.8f, 1.6f), hueShift = s.hueShift,
            )
        }
        for (p in bits) {
            p.vx += dir.x * m * 0.8f * strength
            p.vy += dir.y * m * 0.8f * strength
        }
        while (bits.size > 1000) bits.removeAt(0)
        listener?.invoke(Haptic.SMALL)
    }

    /** Long press: a glitter fountain under the finger. */
    fun startHold(id: Long, pos: Offset) {
        holds[id] = pos
        listener?.invoke(Haptic.CREATE)
    }

    fun moveHold(id: Long, pos: Offset) {
        if (id in holds) holds[id] = pos
    }

    fun endHold(id: Long) {
        holds.remove(id)
    }

    private fun fountain(pos: Offset, dt: Float) {
        val m = min(w, h).coerceAtLeast(1f)
        val n = (dt * 90f).toInt().coerceAtLeast(1)
        repeat(n) {
            val a = -1.571f + rnd(-0.6f, 0.6f) // mostly upwards
            val sp = m * rnd(0.4f, 1.1f)
            bits += Particle(
                pos.x, pos.y, cos(a) * sp, sin(a) * sp,
                r = density * rnd(1f, 3f), maxLife = rnd(1f, 2.4f), hueShift = rnd(-40f, 40f),
            )
        }
        while (bits.size > 1000) bits.removeAt(0)
    }

    /** Small burst at a random place — used on strong beats. */
    fun beatBurst() {
        if (w <= 0f) return
        burst(Offset(Random.nextFloat() * w, Random.nextFloat() * h), 18, 0.35f, rnd(-30f, 30f))
    }
}
