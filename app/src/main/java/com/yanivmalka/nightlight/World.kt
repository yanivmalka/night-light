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

/**
 * Something in the background city: 0 tree, 1 house, 2 building (crane), 3 stone tower (workers).
 * For buildings [built] counts half-floor panels; for towers it counts stones.
 */
class WorldItem(val kind: Int, var x: Float, val width: Float, val height: Float, val floors: Int) {
    var grow = 0f
    var built = 0
    val seed = Random.nextInt(1000)
    val target get() = if (kind == 2) floors * 2 else floors
}

class Crane(var x: Float, var homeX: Float, val target: WorldItem, val fromLeft: Boolean) {
    var state = 0 // 0 driving in, 1 working, 2 driving away
    var hookT = 0f // 0..1 one lift cycle: down to truck, up, across, down onto the building
    var carrying = false
}

/** Delivery truck bringing building panels for the crane. */
class Truck(var x: Float, var parkX: Float, val dir: Float) {
    var state = 0 // 0 arriving, 1 parked, 2 leaving
    var load = 3
}

/** A little construction worker with a hard hat. */
class Worker(var x: Float, var dir: Float, val speed: Float, var minX: Float, var maxX: Float) {
    var step = Random.nextFloat() * 6.283f
    var leaving = false
    var job = 0 // 0 wander, 1 walk to stone pile, 2 carry stone to tower, 3 go climb
    var carrying = false
    var lift = 0f // height above ground while climbing
    var waving = false
}

/** Workers build a stone tower by hand, one climbs it, waves, and climbs down. */
class TowerJob(val item: WorldItem, var pileX: Float) {
    val crew = ArrayList<Worker>()
    var climbState = 0 // 0 building, 1 climbing up, 2 waving on top, 3 climbing down, 4 done
    var climbT = 0f
}

class WorldSim {
    var w = 0f
    var h = 0f
    var density = 1f
    val swimmers = ArrayList<Swimmer>()
    val items = ArrayList<WorldItem>()
    val workers = ArrayList<Worker>()
    var crane: Crane? = null
    var truck: Truck? = null
    var tower: TowerJob? = null
    private var clock = 0f
    private var swimTimer = 5f
    private var buildTimer = 3f
    private var lastTouch = -1000f

    /** City camera: zooms out as the city grows (1 = normal, smaller = see more). */
    var scale = 1f
        private set
    private var targetScale = 1f
    /** Logical width of the city at the current zoom. */
    val cityW get() = if (scale > 0f) w / scale else w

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
            swimmers.clear()
            clearWorld()
        }
    }

    private fun clearWorld() {
        items.clear()
        workers.clear()
        crane = null
        truck = null
        tower = null
        scale = 1f
        targetScale = 1f
    }

    fun step(dt: Float, creatures: Boolean, building: Boolean) {
        if (w <= 0f) return
        clock += dt
        stepCreatures(dt, creatures, building)

        // the dream world: appears while you play, fades away ~1 minute after the last touch
        val alive = building && clock - lastTouch < 60f
        presence = if (alive) min(1f, presence + dt / 3f) else max(0f, presence - dt / 15f)
        if (presence <= 0f && !alive && items.isNotEmpty()) clearWorld()
        if (presence <= 0f) return

        // zoom out smoothly, keeping the city centered
        if (scale != targetScale) {
            val oldW = cityW
            val ns = scale + (targetScale - scale) * min(1f, dt * 0.6f)
            scale = if (abs(ns - targetScale) < 0.001f) targetScale else ns
            shiftAll((cityW - oldW) / 2f)
        }

        if (alive && presence > 0.3f) {
            buildTimer -= dt
            if (buildTimer <= 0f) {
                buildTimer = rr(7f, 14f)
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
        stepCrane(dt)
        stepTruck(dt)
        stepTower(dt)
        stepWorkers(dt)
    }

    private fun shiftAll(d: Float) {
        if (d == 0f) return
        items.forEach { it.x += d }
        workers.forEach {
            it.x += d
            it.minX += d
            it.maxX += d
        }
        crane?.let {
            it.x += d
            it.homeX += d
        }
        truck?.let {
            it.x += d
            it.parkX += d
        }
        tower?.let { it.pileX += d }
    }

    private fun stepCreatures(dt: Float, creatures: Boolean, building: Boolean) {
        val m = min(w, h)
        if (creatures) {
            swimTimer -= dt
            if (swimTimer <= 0f) {
                swimTimer = rr(14f, 28f)
                spawnCreature(building && presence > 0.3f)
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
    }

    private fun stepCrane(dt: Float) {
        val c = crane ?: return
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
                val t = truck
                if (t == null) {
                    // order a delivery: the truck parks on the far side of the building
                    val tLen = c.target.width * 1.1f
                    val parkLeft = c.homeX > c.target.x
                    val park = if (parkLeft) c.target.x - tLen * 0.55f else c.target.x + c.target.width + tLen * 0.55f
                    val dir = if (parkLeft) 1f else -1f
                    truck = Truck(if (parkLeft) -tLen else cityW + tLen, park, dir)
                    return
                }
                val canPick = t.state == 1 && t.load > 0
                if (c.carrying || (c.hookT < 0.25f && canPick) || c.hookT >= 0.25f) {
                    c.hookT += dt / 5f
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
                        workers.filter { it.job == 0 }.forEach { it.leaving = true }
                        if (t.state != 2) t.state = 2
                    }
                }
                if (t.state == 1 && t.load == 0 && !c.carrying && c.hookT < 0.25f) t.state = 2
            }
            else -> {
                c.x += sp * dt * (if (c.fromLeft) -1f else 1f)
                if (c.x < -cityW * 0.3f || c.x > cityW * 1.3f) crane = null
            }
        }
    }

    private fun stepTruck(dt: Float) {
        val t = truck ?: return
        val sp = cityW * 0.1f
        when (t.state) {
            0 -> {
                val d = t.parkX - t.x
                if (abs(d) < sp * dt) {
                    t.x = t.parkX
                    t.state = 1
                } else {
                    t.x += sp * dt * (if (d > 0) 1f else -1f)
                }
            }
            1 -> {}
            else -> {
                t.x += sp * dt * t.dir
                if (t.x < -cityW * 0.3f || t.x > cityW * 1.3f) truck = null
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
                else -> null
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
                if (k.x < -cityW * 0.1f || k.x > cityW * 1.1f) wi.remove()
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
        val cw = cityW
        repeat(18) {
            val x = rr(cw * 0.02f, cw * 0.98f - width)
            val ok = items.none { o -> x < o.x + o.width + cw * 0.03f && o.x < x + width + cw * 0.03f }
            if (ok) return x
        }
        return null
    }

    /** No room left? Zoom the city out so the neighborhood can keep growing. */
    private fun makeRoom() {
        if (targetScale > 0.3f) targetScale = max(0.3f, targetScale * 0.8f)
    }

    private fun addSomething() {
        if (items.size >= 60) return
        val r = Random.nextFloat()
        when {
            crane == null && r < 0.35f -> {
                val bw = w * rr(0.11f, 0.16f)
                val x = freeX(bw) ?: return makeRoom()
                val floors = Random.nextInt(4, 10)
                val item = WorldItem(2, x, bw, floorH * floors, floors)
                items += item
                val fromLeft = x > cityW / 2f
                val home = if (fromLeft) x - w * 0.07f else x + bw + w * 0.07f
                crane = Crane(if (fromLeft) -w * 0.25f else cityW + w * 0.25f, home, item, fromLeft)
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
                        if (fromLeft) -w * 0.05f * (i + 1) else cityW + w * 0.05f * (i + 1),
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
            r < 0.8f -> {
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

    // the city, zoomed out as it grows (scaled around the ground line)
    val sc = world.scale
    withTransform({
        scale(sc, sc, pivot = Offset(w / 2f, gy))
        translate(-(world.cityW - w) / 2f, 0f)
    }) {
        drawCity(world, gy)
    }

    drawContext.canvas.restore()
}

private fun DrawScope.drawCity(world: WorldSim, gy: Float) {
    val w = world.w
    val h = world.h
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
            2 -> { // building, half-floor panel by panel
                val floorH = it.height / it.floors
                val full = it.built / 2
                val half = it.built % 2
                val bh = floorH * full
                if (bh > 0f) drawRect(SIL, topLeft = Offset(it.x, gy - bh), size = Size(it.width, bh + 2f))
                if (half == 1) {
                    drawRect(SIL, topLeft = Offset(it.x, gy - bh - floorH), size = Size(it.width / 2f, floorH + 1f))
                }
                val cols = 3
                val ww = it.width / (cols * 2 + 1)
                for (f in 0 until full) {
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
            else -> { // hand-built stone tower with a little lantern on top
                val sh = world.stoneH
                for (i in 0 until it.built) {
                    val off = if (i % 2 == 0) 0f else it.width * 0.06f
                    drawRect(SIL, topLeft = Offset(it.x + off, gy - sh * (i + 1)), size = Size(it.width * 0.94f, sh * 0.9f))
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
        var i = 0
        var row = 0
        while (i < left) {
            val inRow = max(1, 3 - row)
            for (j in 0 until inRow) {
                if (i >= left) break
                drawRect(SIL, topLeft = Offset(tj.pileX - sw * inRow / 2f + j * sw, gy - sh * (row + 1)), size = Size(sw * 0.9f, sh * 0.85f))
                i++
            }
            row++
        }
    }

    // delivery truck
    world.truck?.let { t ->
        val len = (world.crane?.target?.width ?: w * 0.13f) * 1.1f
        val th = len * 0.35f
        val back = t.x - len / 2f
        val cabRight = t.dir > 0
        val cabW = len * 0.28f
        val cabX = if (cabRight) back + len - cabW else back
        drawRect(SIL, topLeft = Offset(back, gy - th * 0.55f), size = Size(len, th * 0.3f))
        drawRect(SIL, topLeft = Offset(cabX, gy - th), size = Size(cabW, th * 0.75f))
        drawRect(WINDOW.copy(alpha = 0.6f), topLeft = Offset(cabX + cabW * 0.25f, gy - th * 0.9f), size = Size(cabW * 0.5f, th * 0.25f))
        val bedX = if (cabRight) back else back + cabW
        val bedW = len - cabW
        val pw = bedW / 3.2f
        for (i in 0 until t.load) {
            drawRect(SIL, topLeft = Offset(bedX + pw * 0.1f + i * pw * 1.05f, gy - th * 0.55f - th * 0.35f), size = Size(pw, th * 0.33f))
        }
        drawCircle(SIL, radius = th * 0.17f, center = Offset(back + len * 0.18f, gy - th * 0.12f))
        drawCircle(SIL, radius = th * 0.17f, center = Offset(back + len * 0.82f, gy - th * 0.12f))
    }

    // the crane
    world.crane?.let { c ->
        val target = c.target
        val mastTop = min(gy - h * 0.45f, gy - target.height - h * 0.08f)
        val mastW = max(4f, w * 0.018f)
        val lw = max(2f, w * 0.004f)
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
        val toward = if (target.x + target.width / 2f < c.x) -1f else 1f
        val truckX = world.truck?.parkX ?: (target.x + target.width / 2f)
        val farX = if (toward < 0) min(target.x, truckX - target.width * 0.6f) else max(target.x + target.width, truckX + target.width * 0.6f)
        drawLine(SIL, Offset(c.x - toward * w * 0.06f, mastTop), Offset(farX, mastTop), lw * 1.8f)
        drawRect(SIL, topLeft = Offset(c.x - toward * w * 0.06f - mastW * 0.6f, mastTop), size = Size(mastW * 1.2f, mastW * 1.2f))
        drawLine(SIL, Offset(c.x, mastTop - mastW * 2f), Offset(farX, mastTop), lw)
        drawLine(SIL, Offset(c.x, mastTop - mastW * 2f), Offset(c.x - toward * w * 0.06f, mastTop), lw)

        if (c.state == 1) {
            // hook path: down to the truck, lift, slide across, lower onto the building
            val floorH = target.height / target.floors
            val panelW = target.width / 2f
            val t = c.hookT
            val topY = mastTop + mastW * 2f
            val tr = world.truck
            val bedY = gy - (tr?.let { (target.width * 1.1f) * 0.35f * 0.55f } ?: 0f) - floorH * 0.2f
            val full = target.built / 2
            val roofY = gy - floorH * full
            val placeX = target.x + (if (target.built % 2 == 0) panelW / 2f else panelW * 1.5f)
            val pickX = tr?.x ?: placeX
            val hx: Float
            val hy: Float
            when {
                t < 0.25f -> { hx = pickX; hy = topY + (bedY - topY) * (t / 0.25f) }
                t < 0.5f -> { hx = pickX; hy = bedY + (topY - bedY) * ((t - 0.25f) / 0.25f) }
                t < 0.75f -> { hx = pickX + (placeX - pickX) * ((t - 0.5f) / 0.25f); hy = topY }
                else -> { hx = placeX; hy = topY + (roofY - topY) * ((t - 0.75f) / 0.25f) }
            }
            val cableEnd = if (c.carrying) hy - floorH else hy
            drawLine(SIL, Offset(hx, mastTop), Offset(hx, cableEnd), lw * 0.8f)
            drawRect(SIL, topLeft = Offset(hx - mastW * 0.4f, mastTop - lw), size = Size(mastW * 0.8f, lw * 3f))
            if (c.carrying) {
                drawRect(SIL, topLeft = Offset(hx - panelW / 2f, hy - floorH), size = Size(panelW, floorH))
            } else {
                drawCircle(SIL, radius = lw * 2f, center = Offset(hx, hy))
            }
        }
    }

    // workers with hard hats
    val wh = h * 0.045f
    val lw = max(2f, wh * 0.09f)
    for (k in world.workers) {
        val feet = gy - k.lift
        val hip = feet - wh * 0.45f
        val neck = feet - wh * 0.8f
        val swing = if (k.lift > 0f) wh * 0.08f else sin(k.step) * wh * 0.15f
        drawLine(SIL, Offset(k.x, hip), Offset(k.x + swing, feet), lw)
        drawLine(SIL, Offset(k.x, hip), Offset(k.x - swing, feet), lw)
        drawLine(SIL, Offset(k.x, hip), Offset(k.x, neck), lw * 1.4f)
        when {
            k.waving -> {
                val wave = sin(k.step * 1.5f + world.presence) * wh * 0.15f
                drawLine(SIL, Offset(k.x, neck + wh * 0.05f), Offset(k.x + wh * 0.25f + wave, neck - wh * 0.3f), lw)
                drawLine(SIL, Offset(k.x, neck + wh * 0.05f), Offset(k.x - wh * 0.25f - wave, neck - wh * 0.3f), lw)
                k.step += 0.15f
            }
            k.carrying -> {
                drawLine(SIL, Offset(k.x, neck + wh * 0.05f), Offset(k.x - wh * 0.12f, neck - wh * 0.32f), lw)
                drawLine(SIL, Offset(k.x, neck + wh * 0.05f), Offset(k.x + wh * 0.12f, neck - wh * 0.32f), lw)
                drawRect(SIL, topLeft = Offset(k.x - wh * 0.2f, neck - wh * 0.5f), size = Size(wh * 0.4f, wh * 0.18f))
            }
            else -> drawLine(SIL, Offset(k.x, neck + wh * 0.08f), Offset(k.x + k.dir * wh * 0.25f, hip - wh * 0.05f), lw)
        }
        drawCircle(SIL, radius = wh * 0.11f, center = Offset(k.x, neck - wh * 0.1f))
        drawCircle(WINDOW.copy(alpha = 0.9f), radius = wh * 0.12f, center = Offset(k.x, neck - wh * 0.16f))
        drawRect(WINDOW.copy(alpha = 0.9f), topLeft = Offset(k.x - wh * 0.16f, neck - wh * 0.17f), size = Size(wh * 0.32f, wh * 0.04f))
    }
}
