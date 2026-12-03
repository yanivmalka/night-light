package com.yanivmalka.nightlight

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.abs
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
class CreatureTemplate(val parts: Array<FloatArray>, val kind: Int, val scaleMul: Float, val foot: Float = 0f)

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
)

class Swimmer(
    val t: CreatureTemplate,
    var x: Float,
    var y: Float,
    val scale: Float,
    val dir: Float,
    val speed: Float,
    val bob: Float,
)

/** Something growing in the background world: 0 tree, 1 house, 2 building (built by a crane). */
class WorldItem(val kind: Int, val x: Float, val width: Float, val height: Float, val floors: Int) {
    var grow = 0f
    var built = 0
    val seed = Random.nextInt(1000)
}

class Crane(var x: Float, val homeX: Float, val target: WorldItem, val fromLeft: Boolean) {
    var state = 0 // 0 driving in, 1 lifting floors, 2 driving away
    var hookT = 0f
}

/** A little construction worker with a hard hat, walking around the site. */
class Worker(var x: Float, var dir: Float, val speed: Float, val minX: Float, val maxX: Float) {
    var step = Random.nextFloat() * 6.283f
    var leaving = false
}

class WorldSim {
    val workers = ArrayList<Worker>()
    /** How present the dream world is (0..1): grows while you play, fades like a dream when you stop. */
    var presence = 0f
        private set
    private var lastTouch = -1000f
    var enabled = true

    /** Call on any touch: keeps the dream world alive. */
    fun touched() {
        lastTouch = clock
    }

    var w = 0f
    var h = 0f
    var density = 1f
    val swimmers = ArrayList<Swimmer>()
    val items = ArrayList<WorldItem>()
    var crane: Crane? = null
    private var clock = 0f
    private var swimTimer = 5f
    private var buildTimer = 3f

    val groundY get() = h * 0.9f

    fun ensure(width: Float, height: Float, dens: Float) {
        density = dens
        if (width != w || height != h) {
            w = width
            h = height
            items.clear()
            swimmers.clear()
            workers.clear()
            crane = null
        }
    }

    private fun clearWorld() {
        items.clear()
        workers.clear()
        crane = null
    }

    fun step(dt: Float, creatures: Boolean, building: Boolean) {
        if (w <= 0f) return
        clock += dt
        val m = min(w, h)

        // creatures passing by
        if (creatures) {
            swimTimer -= dt
            if (swimTimer <= 0f) {
                swimTimer = rr(14f, 28f)
                spawnCreature(building)
            }
        }
        val iter = swimmers.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            if (s.t.kind == 2) {
                s.y -= s.speed * 0.5f * dt
                s.x += sin(clock * 0.5f + s.bob) * m * 0.01f * dt
                if (s.y < -s.scale * 2f) iter.remove()
            } else {
                s.x += s.dir * s.speed * dt
                if (s.x < -s.scale * 2.5f || s.x > w + s.scale * 2.5f) iter.remove()
            }
        }

        // the dream world: appears while you play, fades away ~1 minute after the last touch
        val alive = enabled && building && clock - lastTouch < 60f
        presence = if (alive) min(1f, presence + dt / 3f) else max(0f, presence - dt / 15f)
        if (presence <= 0f && !alive && (items.isNotEmpty() || crane != null)) clearWorld()

        // the world slowly builds itself
        if (alive && presence > 0.3f) {
            buildTimer -= dt
            if (buildTimer <= 0f) {
                buildTimer = rr(12f, 24f)
                addSomething()
            }
        }
        for (it in items) {
            when (it.kind) {
                0 -> it.grow = min(1f, it.grow + dt / 10f)
                1 -> it.grow = min(1f, it.grow + dt / 5f)
                else -> it.grow = 1f
            }
        }
        crane?.let { c ->
            val sp = w * 0.06f
            when (c.state) {
                0 -> {
                    val d = c.homeX - c.x
                    if (abs(d) < sp * dt) {
                        c.x = c.homeX
                        c.state = 1
                    } else {
                        c.x += sp * dt * (if (d > 0) 1f else -1f)
                    }
                }
                1 -> {
                    c.hookT += dt / 3.5f
                    if (workers.isEmpty()) {
                        val t = c.target
                        repeat(Random.nextInt(2, 4)) {
                            workers += Worker(
                                rr(t.x - w * 0.05f, t.x + t.width + w * 0.05f),
                                if (Random.nextBoolean()) 1f else -1f,
                                w * rr(0.015f, 0.03f),
                                t.x - w * 0.08f,
                                t.x + t.width + w * 0.08f,
                            )
                        }
                    }
                    if (c.hookT >= 1f) {
                        c.hookT = 0f
                        c.target.built++
                        if (c.target.built >= c.target.floors) {
                            c.state = 2
                            workers.forEach { it.leaving = true }
                        }
                    }
                }
                else -> {
                    c.x += sp * dt * (if (c.fromLeft) -1f else 1f)
                    if (c.x < -w * 0.3f || c.x > w * 1.3f) crane = null
                }
            }
        }
        val wi = workers.iterator()
        while (wi.hasNext()) {
            val k = wi.next()
            k.x += k.dir * k.speed * dt
            k.step += dt * 8f
            if (k.leaving) {
                if (k.x < -w * 0.1f || k.x > w * 1.1f) wi.remove()
            } else {
                if (k.x < k.minX) k.dir = 1f
                if (k.x > k.maxX) k.dir = -1f
                if (Random.nextFloat() < dt * 0.15f) k.dir = -k.dir
            }
        }
    }

    private fun spawnCreature(onGround: Boolean) {
        val m = min(w, h)
        val t = CREATURES[Random.nextInt(CREATURES.size)]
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
        repeat(14) {
            val x = rr(w * 0.03f, w * 0.97f - width)
            val ok = items.none { o -> x < o.x + o.width + w * 0.02f && o.x < x + width + w * 0.02f }
            if (ok) return x
        }
        return null
    }

    private fun addSomething() {
        if (items.size >= 14) return
        val wantBuilding = crane == null && items.count { it.kind == 2 } < 3 && Random.nextFloat() < 0.45f
        if (wantBuilding) {
            val bw = w * rr(0.11f, 0.16f)
            val x = freeX(bw) ?: return
            val floors = Random.nextInt(4, 10)
            val item = WorldItem(2, x, bw, h * 0.035f * floors, floors)
            items += item
            val fromLeft = x > w / 2f
            val home = (if (fromLeft) x - w * 0.06f else x + bw + w * 0.06f)
            crane = Crane(if (fromLeft) -w * 0.25f else w * 1.25f, home, item, fromLeft)
        } else if (Random.nextFloat() < 0.6f) {
            val size = h * rr(0.1f, 0.18f)
            val x = freeX(size * 0.6f) ?: return
            items += WorldItem(0, x, size * 0.6f, size, 0)
        } else {
            val hw = w * rr(0.1f, 0.14f)
            val x = freeX(hw) ?: return
            items += WorldItem(1, x, hw, hw * 0.75f, 0)
        }
    }
}

private val SIL = Color(0xFF07060C)
private val WINDOW = Color(0xFFFFD27A)

/** [clarity] 0..1 — the world becomes clearer as you zoom (dive) into it. */
fun DrawScope.drawWorld(world: WorldSim, glow: Color, clarity: Float) {
    val w = size.width
    val h = size.height
    val gy = world.groundY

    // creatures (dark silhouettes against the glowing lava)
    for (s in world.swimmers) {
        val bobY = sin(s.x / (w * 0.08f) + s.bob) * s.scale * 0.08f
        for (pt in s.t.parts) {
            val cx = s.x + pt[0] * s.scale * s.dir
            val cy = s.y + bobY + pt[1] * s.scale
            val r = pt[2] * s.scale
            if (pt[3] > 0f) {
                drawCircle(
                    Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), center = Offset(cx, cy), radius = r * 3f),
                    radius = r * 3f, center = Offset(cx, cy),
                )
                drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.6f, center = Offset(cx, cy))
            } else {
                drawCircle(SIL.copy(alpha = 0.78f), radius = r, center = Offset(cx, cy))
            }
        }
    }

    val a = (world.presence * (0.5f + 0.5f * clarity)).coerceIn(0f, 1f)
    if (a <= 0.01f) return
    // draw the world in its own layer so it fades in/out as one, like a dream
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = a })

    // ground
    drawRect(SIL.copy(alpha = 0.92f), topLeft = Offset(0f, gy), size = Size(w, h - gy))
    drawCircle(SIL.copy(alpha = 0.92f), radius = w * 0.35f, center = Offset(w * 0.2f, gy + w * 0.3f))
    drawCircle(SIL.copy(alpha = 0.92f), radius = w * 0.4f, center = Offset(w * 0.85f, gy + w * 0.36f))

    for (it in world.items) {
        when (it.kind) {
            0 -> { // tree
                val g = it.grow
                val trunkW = it.width * 0.16f
                val trunkH = it.height * 0.45f * g
                val cx = it.x + it.width / 2f
                drawRect(SIL, topLeft = Offset(cx - trunkW / 2f, gy - trunkH), size = Size(trunkW, trunkH + 2f))
                val cr = it.width * 0.42f * g
                if (cr > 1f) {
                    val top = gy - trunkH
                    drawCircle(SIL, radius = cr, center = Offset(cx, top - cr * 0.6f))
                    drawCircle(SIL, radius = cr * 0.8f, center = Offset(cx - cr * 0.7f, top - cr * 0.1f))
                    drawCircle(SIL, radius = cr * 0.8f, center = Offset(cx + cr * 0.7f, top - cr * 0.1f))
                }
            }
            1 -> { // house
                val g = it.grow
                val bh = it.height * 0.6f * g
                drawRect(SIL, topLeft = Offset(it.x, gy - bh), size = Size(it.width, bh + 2f))
                val roof = Path().apply {
                    moveTo(it.x - it.width * 0.08f, gy - bh)
                    lineTo(it.x + it.width / 2f, gy - bh - it.height * 0.45f * g)
                    lineTo(it.x + it.width * 1.08f, gy - bh)
                    close()
                }
                drawPath(roof, SIL)
                if (g >= 1f) {
                    val ws = it.width * 0.2f
                    drawRect(WINDOW.copy(alpha = 0.85f), topLeft = Offset(it.x + it.width * 0.2f, gy - bh * 0.7f), size = Size(ws, ws))
                    if (it.seed % 2 == 0) {
                        drawRect(WINDOW.copy(alpha = 0.7f), topLeft = Offset(it.x + it.width * 0.6f, gy - bh * 0.7f), size = Size(ws, ws))
                    }
                }
            }
            else -> { // building, floor by floor
                val floorH = it.height / it.floors
                val bh = floorH * it.built
                if (bh > 0f) {
                    drawRect(SIL, topLeft = Offset(it.x, gy - bh), size = Size(it.width, bh + 2f))
                    val cols = 3
                    val ww = it.width / (cols * 2 + 1)
                    for (f in 0 until it.built) {
                        for (c in 0 until cols) {
                            if ((it.seed + f * 7 + c * 13) % 3 == 0) continue
                            drawRect(
                                WINDOW.copy(alpha = 0.75f),
                                topLeft = Offset(it.x + ww * (1 + c * 2), gy - floorH * (f + 1) + floorH * 0.3f),
                                size = Size(ww, floorH * 0.4f),
                            )
                        }
                    }
                }
            }
        }
    }

    // the crane
    world.crane?.let { c ->
        val target = c.target
        val maxTop = gy - target.height - h * 0.08f
        val mastTop = min(gy - h * 0.45f, maxTop)
        val mastW = max(4f, w * 0.018f)
        val lw = max(2f, w * 0.004f)
        // mast with lattice
        drawRect(SIL, topLeft = Offset(c.x - mastW / 2f, mastTop), size = Size(lw, gy - mastTop))
        drawRect(SIL, topLeft = Offset(c.x + mastW / 2f - lw, mastTop), size = Size(lw, gy - mastTop))
        var y = gy
        var left = true
        while (y > mastTop) {
            val ny = y - mastW
            drawLine(SIL, Offset(c.x + (if (left) -mastW / 2f else mastW / 2f), y), Offset(c.x + (if (left) mastW / 2f else -mastW / 2f), ny), lw)
            y = ny
            left = !left
        }
        // jib towards the building, short counter-jib behind
        val toward = if (target.x + target.width / 2f < c.x) -1f else 1f
        val tipX = target.x + target.width / 2f + toward * target.width * 0.3f
        drawLine(SIL, Offset(c.x - toward * w * 0.06f, mastTop), Offset(tipX, mastTop), lw * 1.8f)
        drawRect(SIL, topLeft = Offset(c.x - toward * w * 0.06f - mastW * 0.6f, mastTop), size = Size(mastW * 1.2f, mastW * 1.2f))
        drawLine(SIL, Offset(c.x, mastTop - mastW * 2f), Offset(tipX, mastTop), lw)
        drawLine(SIL, Offset(c.x, mastTop - mastW * 2f), Offset(c.x - toward * w * 0.06f, mastTop), lw)
        // cable + hanging floor block, lowered onto the building
        if (c.state == 1) {
            val hookX = target.x + target.width / 2f
            val floorH = target.height / target.floors
            val roofY = gy - floorH * target.built
            val blockBottom = mastTop + mastW * 2f + (roofY - mastTop - mastW * 2f) * c.hookT
            drawLine(SIL, Offset(hookX, mastTop), Offset(hookX, blockBottom - floorH), lw * 0.8f)
            drawRect(SIL, topLeft = Offset(target.x, blockBottom - floorH), size = Size(target.width, floorH))
        }
    }

    // workers with hard hats
    val wh = h * 0.045f
    val lw = max(2f, wh * 0.09f)
    for (k in world.workers) {
        val feet = gy
        val hip = feet - wh * 0.45f
        val neck = feet - wh * 0.8f
        val swing = sin(k.step) * wh * 0.15f
        drawLine(SIL, Offset(k.x, hip), Offset(k.x + swing, feet), lw)
        drawLine(SIL, Offset(k.x, hip), Offset(k.x - swing, feet), lw)
        drawLine(SIL, Offset(k.x, hip), Offset(k.x, neck), lw * 1.4f)
        drawLine(SIL, Offset(k.x, neck + wh * 0.08f), Offset(k.x + k.dir * wh * 0.25f, hip - wh * 0.05f), lw)
        drawCircle(SIL, radius = wh * 0.11f, center = Offset(k.x, neck - wh * 0.1f))
        drawCircle(WINDOW.copy(alpha = 0.9f), radius = wh * 0.12f, center = Offset(k.x, neck - wh * 0.16f))
        drawRect(WINDOW.copy(alpha = 0.9f), topLeft = Offset(k.x - wh * 0.16f, neck - wh * 0.17f), size = Size(wh * 0.32f, wh * 0.04f))
    }

    drawContext.canvas.restore()
}
