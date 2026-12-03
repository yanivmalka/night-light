package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A short-lived particle: a tiny bubble (lava) or a glitter bit (sparkles). */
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
}

private fun rnd(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

// ---------------------------------------------------------------- Lava

class Blob(var x: Float, var y: Float, var r: Float, val hueShift: Float, val phase: Float) {
    var vx = 0f
    var vy = 0f
    var alive = true
    var respawnIn = 0f
    var grow = 1f
}

class LavaSim {
    val blobs = ArrayList<Blob>()
    val bubbles = ArrayList<Particle>()
    var w = 0f
    var h = 0f
    var density = 1f
    private var t = 0f

    fun ensure(width: Float, height: Float, dens: Float) {
        if (width <= 0f || height <= 0f) return
        density = dens
        if (blobs.isEmpty() || width != w || height != h) {
            w = width
            h = height
            blobs.clear()
            bubbles.clear()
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
        val m = min(w, h)
        val damp = exp(-0.9f * dt)
        for (b in blobs) {
            if (!b.alive) {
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
            // soft walls
            if (b.x < 0f) b.vx += -b.x * 2.5f * dt
            if (b.x > w) b.vx -= (b.x - w) * 2.5f * dt
            if (b.y < 0f) b.vy += -b.y * 2.5f * dt
            if (b.y > h) b.vy -= (b.y - h) * 2.5f * dt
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
        stepBubbles(dt, m)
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
            p.vy -= m * 0.12f * dt // buoyancy: bubbles float up
            p.vx += sin(t * 4f + p.wobble) * m * 0.04f * dt
            p.vx *= d
            p.vy *= d
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
    }

    fun tap(pos: Offset) {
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
        if (hit != null && best < 0.9f) pop(hit) else splash(pos, 14, 0.25f)
    }

    private fun pop(b: Blob) {
        b.alive = false
        b.respawnIn = rnd(3f, 6f)
        val m = min(w, h)
        repeat(80) {
            val a = Random.nextFloat() * 6.283f
            val dist = sqrt(Random.nextFloat()) * b.r * b.grow * 0.85f
            val sp = m * rnd(0.1f, 0.9f)
            val life = rnd(1.5f, 3.5f)
            bubbles += Particle(
                x = b.x + cos(a) * dist,
                y = b.y + sin(a) * dist,
                vx = cos(a) * sp + b.vx,
                vy = sin(a) * sp + b.vy,
                r = density * (1.5f + Random.nextFloat() * Random.nextFloat() * 13f),
                maxLife = life,
                hueShift = b.hueShift + rnd(-12f, 12f),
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
                r = density * rnd(1.5f, 6f), maxLife = rnd(1f, 2.2f), hueShift = rnd(-15f, 15f),
            )
        }
        trim()
    }

    /** Finger pushes nearby blobs and leaves a few bubbles behind. */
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
        if (Random.nextFloat() < 0.35f) {
            bubbles += Particle(
                pos.x, pos.y, delta.x * rnd(2f, 6f), delta.y * rnd(2f, 6f),
                r = density * rnd(1.5f, 5f), maxLife = rnd(0.8f, 1.8f), hueShift = rnd(-15f, 15f),
            )
            trim()
        }
    }

    private fun trim() {
        while (bubbles.size > 700) bubbles.removeAt(0)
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
}

class SparkleSim {
    val stars = List(150) {
        Star(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 6.283f, rnd(0.5f, 2.5f), rnd(1.5f, 5f), rnd(-30f, 30f))
    }
    val bits = ArrayList<Particle>()
    var w = 0f
    var h = 0f
    var density = 1f
    var t = 0f
        private set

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
                if (s.respawnIn <= 0f) {
                    s.alive = true
                    s.fadeIn = 0f
                    s.x = Random.nextFloat()
                    s.y = Random.nextFloat()
                }
                continue
            }
            if (s.fadeIn < 1f) s.fadeIn = min(1f, s.fadeIn + dt * 0.5f)
            s.y += dt * 0.004f * s.speed * k
            if (s.y > 1f) s.y -= 1f
        }
        val m = min(w, h).coerceAtLeast(1f)
        val d = exp(-2.2f * dt)
        val iter = bits.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                iter.remove()
                continue
            }
            p.vy += m * 0.05f * dt // drifts down slowly like glitter
            p.vx *= d
            p.vy *= d
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
    }

    private fun popStarsNear(pos: Offset, radius: Float) {
        for (s in stars) {
            if (!s.alive) continue
            val sx = s.x * w
            val sy = s.y * h
            if (hypot(sx - pos.x, sy - pos.y) < radius) {
                s.alive = false
                s.respawnIn = rnd(3f, 7f)
                burst(Offset(sx, sy), 8, 0.18f, s.hueShift)
            }
        }
    }

    private fun burst(pos: Offset, count: Int, power: Float, hue: Float) {
        val m = min(w, h).coerceAtLeast(1f)
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val sp = m * power * rnd(0.3f, 1f)
            bits += Particle(
                pos.x, pos.y, cos(a) * sp, sin(a) * sp,
                r = density * rnd(1f, 3.2f), maxLife = rnd(0.8f, 2f), hueShift = hue + rnd(-20f, 20f),
            )
        }
        while (bits.size > 900) bits.removeAt(0)
    }

    fun tap(pos: Offset) {
        popStarsNear(pos, 90f * density)
        burst(pos, 45, 0.7f, 0f)
    }

    fun drag(pos: Offset, delta: Offset) {
        popStarsNear(pos, 34f * density)
        if (Random.nextFloat() < 0.6f) {
            bits += Particle(
                pos.x, pos.y, delta.x * rnd(3f, 8f) + rnd(-40f, 40f), delta.y * rnd(3f, 8f) + rnd(-40f, 40f),
                r = density * rnd(1f, 2.8f), maxLife = rnd(0.6f, 1.4f), hueShift = rnd(-30f, 30f),
            )
        }
    }

    /** Small burst at a random place — used on strong beats. */
    fun beatBurst() {
        if (w <= 0f) return
        burst(Offset(Random.nextFloat() * w, Random.nextFloat() * h), 18, 0.35f, rnd(-30f, 30f))
    }
}
