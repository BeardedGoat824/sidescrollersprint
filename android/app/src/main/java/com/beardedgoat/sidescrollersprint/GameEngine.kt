package com.beardedgoat.sidescrollersprint

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The rules of the game with no Android code in them, so they can be unit tested.
 *
 * Distances are in "world units" (one CSS pixel in the web version). [floorY] is the ground.
 */
class GameEngine(private val random: Random = Random.Default) {

    enum class Phase { IDLE, RUNNING, PAUSED, GAME_OVER }

    /**
     * Something to dodge. [x] is its left edge. What parts of it are solid is up to [distance].
     * [size] is how many times its normal size it is; only a [Kind.HOOP] has more than one.
     */
    class Obstacle(val kind: Kind, var x: Float, val w: Float, val fullHeight: Float, val colorIndex: Int, val size: Float = 1f) {
        var passed = false

        /** How near the goat has come to it so far, for [Kind.near]. */
        var closest = Float.MAX_VALUE

        /** How far a [Kind.JACK] is out of its box, from 0 to 1. */
        var popped = 0f

        /** Seconds since it appeared. */
        var age = 0f

        val h get() = if (kind == Kind.JACK) JACK_SHUT + (fullHeight - JACK_SHUT) * popped else fullHeight

        /** Where a [Kind.TRAPEZE] or a [Kind.BLADE] has swung to, sideways. */
        val swing get() = if (kind == Kind.TRAPEZE || kind == Kind.BLADE) SWING * sin(age * 3.2f + colorIndex) else 0f
        val middle get() = x + w / 2
    }

    /** Free admission. Collect them in mid air. */
    class Ticket(var x: Float, var y: Float, val pace: Float)

    class Particle(var x: Float, var y: Float, val vx: Float, val vy: Float, val size: Float, val color: Int, val decay: Float) {
        var life = 1f
    }

    var onJump: () -> Unit = {}
    var onSlide: () -> Unit = {}
    var onTicket: () -> Unit = {}
    var onNearMiss: () -> Unit = {}
    var onAct: (Act) -> Unit = {}
    var onGameOver: (score: Int) -> Unit = {}

    var phase = Phase.IDLE
        private set
    var act = Act.MIDWAY
        private set
    var score = 0
        private set

    /** Tickets collected in this run. */
    var tickets = 0
        private set

    /** How fast the track moves right now. */
    val speed get() = pace * slowdown

    /** How fast the run has become. The track is slower than this while weights roll along it. */
    private var pace = START_SPEED
    private var slowdown = 1f

    /** Top speed. Lower on narrow screens, so an obstacle is always in sight for [MIN_SIGHT] seconds. */
    var maxSpeed = MAX_SPEED
        private set

    /** How far the scenery has scrolled, wrapped to a length at which every layer repeats. */
    var scroll = 0f
        private set

    var width = 800f
        private set
    var floorY = 350f
        private set
    var playerX = 80f
        private set
    var playerY = floorY - DROP_HEIGHT
        private set
    var velocityY = 0f
        private set
    var grounded = false
        private set

    /** Is the goat on its back, low enough to get under a [Kind.BLADE]? Only ever on the ground. */
    var sliding = false
        private set

    val obstacles = ArrayList<Obstacle>()
    val ticketsInSight = ArrayList<Ticket>()
    val particles = ArrayList<Particle>()

    private var trailTimer = 0f
    private var spawnTimer = 0f
    private var nextSpawnTime = 0f

    /** Has nothing turned up in this act yet? */
    private var opening = true

    /** Has this run had a [Kind.BLADE] yet? */
    private var metBlade = false

    /** Is the finger down? Letting go early makes a jump a hop. */
    private var holding = false
    private var jumping = false
    private var airTime = 0f

    /** Seconds for which a tap just before landing still counts. */
    private var earlyTap = 0f

    /** Is the slide button down? Letting go ends a slide, but not at once. */
    private var stayingLow = false
    private var slideTime = 0f

    /** On its way down to slide as soon as it lands. */
    private var diving = false

    /** The screen can change in the middle of a run, on a phone that folds. Everything keeps its height above the ground. */
    fun resize(width: Float, floorY: Float, playerX: Float) {
        val down = floorY - this.floorY
        playerY += down
        for (t in ticketsInSight) t.y += down
        for (p in particles) p.y += down
        this.width = width
        this.floorY = floorY
        this.playerX = playerX
        maxSpeed = ((width - playerX) / MIN_SIGHT).coerceIn(START_SPEED, MAX_SPEED)
        pace = min(pace, maxSpeed)
    }

    /** Starts a run. Tests start at a later [act]. */
    fun start(act: Act = Act.MIDWAY) {
        this.act = act
        score = act.from
        tickets = 0
        pace = START_SPEED
        slowdown = 1f
        clear()
        playerY = floorY - DROP_HEIGHT
        velocityY = 0f
        grounded = false
        jumping = false
        holding = false
        earlyTap = 0f
        sliding = false
        stayingLow = false
        diving = false
        trailTimer = 0f
        spawnTimer = 0f
        opening = true
        metBlade = act != Act.MIDWAY
        // Narrow screens hold the first block back, so it never arrives sooner than on wide ones.
        nextSpawnTime = max(0f, FIRST_BLOCK - (width + OUT_OF_SIGHT - playerX) / START_SPEED)
        phase = Phase.RUNNING
        onAct(act)
    }

    private fun clear() {
        obstacles.clear()
        ticketsInSight.clear()
        particles.clear()
    }

    fun pause() {
        if (phase != Phase.RUNNING) return
        phase = Phase.PAUSED
        // The finger may be gone after a pause, so the slide gets some time to finish under a blade.
        stayingLow = false
        slideTime = 0f
    }

    fun resume() {
        if (phase == Phase.PAUSED) phase = Phase.RUNNING
    }

    /** Leaves the run and goes back to the menu. */
    fun quit() {
        phase = Phase.IDLE
        clear()
    }

    /** Finger down. The goat jumps as high as it can until [release]. */
    fun jump() {
        if (phase != Phase.RUNNING) return
        holding = true
        if (grounded) takeOff() else earlyTap = EARLY_TAP
    }

    /** Finger up: a jump that is still on its way up becomes a hop. But a pause never cuts one short. */
    fun release() {
        if (phase != Phase.PAUSED) holding = false
    }

    /** Finger down on slide. The goat stays low until [standUp]. In mid air it dives to the ground first. */
    fun slide() {
        if (phase != Phase.RUNNING) return
        stayingLow = true
        earlyTap = 0f
        if (grounded) {
            lieDown()
        } else {
            diving = true
            jumping = false
            velocityY = max(velocityY, DIVE_SPEED)
        }
    }

    /** Finger up: the goat gets up, unless it has only just gone down. */
    fun standUp() {
        stayingLow = false
    }

    private fun lieDown() {
        sliding = true
        diving = false
        slideTime = 0f
        burst(playerX + 25, floorY - 4, 8, BONE)
        onSlide()
    }

    private fun takeOff() {
        velocityY = -JUMP_FORCE
        grounded = false
        sliding = false
        diving = false
        jumping = true
        airTime = 0f
        earlyTap = 0f
        burst(playerX, playerY + PLAYER_RADIUS, 8, POISON)
        onJump()
    }

    /** Moves the game forward by [seconds]. Long hitches are capped so nothing teleports. */
    fun update(seconds: Float) {
        val dt = min(seconds, MAX_STEP)
        when (phase) {
            Phase.RUNNING -> run(dt)
            Phase.IDLE -> scroll = (scroll + MENU_SPEED * dt) % SCROLL_PERIOD
            Phase.GAME_OVER -> updateParticles(dt)
            Phase.PAUSED -> {}
        }
    }

    private fun run(dt: Float) {
        scroll = (scroll + speed * dt) % SCROLL_PERIOD
        updatePlayer(dt)
        speedUp(dt)
        maybeSpawn(dt)
        if (updateObstacles(dt)) {
            phase = Phase.GAME_OVER
            burst(playerX, playerY, 24, BLOOD, force = 5f)
            burst(playerX, playerY, 12, BONE, force = 5f)
            onGameOver(score)
            return
        }
        updateTickets(dt)
        updateParticles(dt)
    }

    private fun speedUp(dt: Float) {
        // Quickly at first, then slowly for a long time. Every screen takes as long as the others.
        val range = maxSpeed - START_SPEED
        val rate = SPEED_INCREASE * range / (MAX_SPEED - START_SPEED)
        pace = min(maxSpeed, pace + dt * if (pace < START_SPEED + range * QUICK_PART) rate else rate * SLOW_RATE)
        val target = if (act == Act.STRONGMAN) 1 / WEIGHT_PACE else 1f
        slowdown += (target - slowdown).coerceIn(-dt / 2, dt / 2)
    }

    private fun updatePlayer(dt: Float) {
        // Letting go cuts the jump short, but never below a hop that clears a box.
        airTime += dt
        if (jumping && !holding && airTime >= SHORTEST_HOLD && velocityY < -HOP_FORCE) velocityY = -HOP_FORCE

        // Exact for constant gravity, so jumps are the same height at 60, 90 and 120 Hz.
        playerY += velocityY * dt + GRAVITY * dt * dt / 2
        velocityY += GRAVITY * dt

        trailTimer += dt
        if (trailTimer > 0.05f) {
            burst(playerX - 10, playerY + 10, 1, POISON)
            if (sliding) burst(playerX + 30, floorY - 3, 2, EMBER) // sparks from the hooves
            trailTimer = 0f
        }

        val floor = floorY - PLAYER_RADIUS
        if (playerY >= floor) {
            playerY = floor
            velocityY = 0f
            if (!grounded) burst(playerX, playerY + PLAYER_RADIUS, 5, BONE)
            grounded = true
            jumping = false
            slideTime += dt
            when {
                earlyTap > 0 -> takeOff()
                !sliding -> if (diving || stayingLow) lieDown()
                !stayingLow && slideTime >= SHORTEST_SLIDE -> sliding = false
            }
        } else {
            grounded = false
        }
        earlyTap = max(0f, earlyTap - dt)
    }

    // ---- What comes next ----

    private fun maybeSpawn(dt: Float) {
        spawnTimer += dt
        val next = act.next
        if (next != null && score >= next.from) {
            // Let the track empty, then change the scenery.
            if (obstacles.isNotEmpty()) return
            if (act == Act.STRONGMAN) tickets += STRONGMAN_PRIZE
            act = next
            opening = true
            ticketsInSight.clear()
            spawnTimer = 0f
            nextSpawnTime = CHANGE_TIME
            onAct(next)
            return
        }
        if (spawnTimer < nextSpawnTime) return
        val last = obstacles.lastOrNull()
        if (last != null && width + OUT_OF_SIGHT - (last.x + last.w) <= MIN_GAP) return
        val extra = spawn(pickKind())
        spawnTimer = 0f
        nextSpawnTime = extra + between(act.gaps.start, act.gaps.endInclusive) * finale()
    }

    /** The last act never stops getting tighter, down to a limit that can still be done. */
    private fun finale() = if (act.next != null) 1f else max(TIGHTEST, 1 - (score - act.from) / 100f * (1 - TIGHTEST))

    private fun pickKind(): Kind {
        // Every act opens with what is new in it. The first one is only boxes for a while, to find your feet.
        if (opening || score < WARM_UP) return act.kinds.first().also { opening = false }
        // Learn to jump first, and then to slide.
        if (!metBlade) return if (score >= FIRST_BLADE) Kind.BLADE.also { metBlade = true } else (act.kinds.toList() - Kind.BLADE).random(random)
        return act.kinds[random.nextInt(act.kinds.size)]
    }

    private fun between(low: Float, high: Float) = low + random.nextFloat() * (high - low)

    /** Puts a [kind] just past the right edge. Returns the extra seconds to wait after a wide one. */
    private fun spawn(kind: Kind): Float {
        val edge = width + OUT_OF_SIGHT
        val color = random.nextInt(OBSTACLE_COLORS.size)
        when (kind) {
            Kind.TWINS -> {
                val h = between(40f, 50f)
                val apart = speed * TWIN_GAP
                obstacles += Obstacle(Kind.BOX, edge, 36f, h, color)
                obstacles += Obstacle(Kind.BOX, edge + 36 + apart, 36f, h, color)
                if (random.nextFloat() < TICKET_CHANCE) for (i in -1..1) ticket(edge + 36 + apart / 2 + i * 45, 105f - i * i * 14)
                return (36 + apart) / speed
            }
            Kind.BOX -> {
                // Small ones first: a slow box is under the goat for longer, so it is harder to clear.
                val growth = if (maxSpeed > START_SPEED) (pace - START_SPEED) / (maxSpeed - START_SPEED) else 0f
                obstacles += Obstacle(kind, edge, between(30f, 32 + 12 * growth), between(40f, 42 + 10 * growth), color)
            }
            Kind.CLOWN -> obstacles += Obstacle(kind, edge, between(34f, 46f), between(68f, 80f), color)
            Kind.JACK -> obstacles += Obstacle(kind, edge, 40f, 80f, color)
            Kind.TRAPEZE -> obstacles += Obstacle(kind, edge + SWING, 44f, 0f, color)
            Kind.BLADE -> obstacles += Obstacle(kind, edge + SWING, 52f, 0f, color)
            Kind.HOOP -> obstacles += Obstacle(kind, edge, 26f, HOOP_BOTTOM, color, act.rings)
            Kind.WEIGHT -> obstacles += Obstacle(kind, edge, 52f, 52f, color)
        }
        if (random.nextFloat() < TICKET_CHANCE) {
            val rise = when (kind) {
                Kind.TRAPEZE -> 0f // on the ground, under it
                Kind.BLADE -> -14f // even lower
                Kind.HOOP -> 58 * act.rings // in the middle of the ring
                Kind.BOX -> between(70f, 110f)
                else -> 108f
            }
            ticket(obstacles.last().middle, rise, if (kind == Kind.WEIGHT) WEIGHT_PACE else 1f)
        }
        return 0f
    }

    /** A ticket that the goat reaches when it is [rise] above the ground. */
    private fun ticket(x: Float, rise: Float, pace: Float = 1f) {
        ticketsInSight += Ticket(x, floorY - PLAYER_RADIUS - rise, pace)
    }

    // ---- Moving and hitting ----

    /** Returns true if the player hit something. */
    private fun updateObstacles(dt: Float): Boolean {
        val iterator = obstacles.iterator()
        while (iterator.hasNext()) {
            val o = iterator.next()
            o.age += dt
            o.x -= speed * dt * if (o.kind == Kind.WEIGHT) WEIGHT_PACE else 1f
            if (o.kind == Kind.JACK && (o.middle - playerX) / speed < JACK_WARNING) o.popped = min(1f, o.popped + dt / JACK_TIME)

            o.closest = min(o.closest, distance(o) - hitRadius)
            if (o.closest <= 0) return true
            if (!o.passed && o.x + o.w + o.swing < playerX - PLAYER_RADIUS) {
                o.passed = true
                score++
                burst(playerX, playerY - 40, 5, GOLD)
                if (o.closest < o.kind.near) {
                    score++
                    burst(playerX, playerY, 12, POISON, force = 3f)
                    onNearMiss()
                }
            }
            if (o.x + o.w < -OUT_OF_SIGHT) iterator.remove()
        }
        return false
    }

    // The goat is a circle, a little smaller than it looks, so near misses are forgiven. While it
    // slides the circle is smaller, close to the ground and stretched to both sides by [reach].
    private val hitRadius get() = if (sliding) SLIDE_RADIUS else HIT_RADIUS
    private val hitY get() = if (sliding) floorY - SLIDE_RISE else playerY
    private val reach get() = if (sliding) SLIDE_REACH else 0f

    /** From the middle of that circle to the nearest solid part of [o]. */
    private fun distance(o: Obstacle): Float = when (o.kind) {
        Kind.WEIGHT -> max(0f, hypot(max(0f, abs(o.middle - playerX) - reach), floorY - o.h / 2 - hitY) - o.h / 2)
        Kind.BLADE -> min(
            toBlock(o.x + o.swing, o.w, floorY - BLADE_TOP, floorY - BLADE_BOTTOM),
            toBlock(o.middle + o.swing - POLE / 2, POLE, -1000f, floorY - BLADE_TOP),
        )
        Kind.TRAPEZE -> toBlock(o.x + o.swing, o.w, -1000f, floorY - TRAPEZE_BOTTOM)
        // A big one is only higher, so that a hop clears its bottom as easily.
        Kind.HOOP -> min(
            toBlock(o.x, o.w, floorY - HOOP_BOTTOM, floorY),
            toBlock(o.x, o.w, -1000f, floorY - HOOP_TOP * o.size),
        )
        else -> toBlock(o.x, o.w, floorY - o.h, floorY)
    }

    private fun toBlock(x: Float, w: Float, top: Float, bottom: Float) = hypot(
        max(0f, max(x - playerX, playerX - x - w) - reach),
        max(0f, max(top - hitY, hitY - bottom)),
    )

    private fun updateTickets(dt: Float) {
        val iterator = ticketsInSight.iterator()
        while (iterator.hasNext()) {
            val t = iterator.next()
            t.x -= speed * dt * t.pace
            if (hypot(t.x - playerX, t.y - playerY) < TICKET_REACH) {
                iterator.remove()
                tickets++
                burst(t.x, t.y, 8, GOLD, force = 2f)
                onTicket()
            } else if (t.x < -OUT_OF_SIGHT) {
                iterator.remove()
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= p.decay * dt
            if (p.life <= 0) iterator.remove()
        }
    }

    private fun burst(x: Float, y: Float, count: Int, color: Int, force: Float = 1f) {
        repeat(count) {
            // The web version moved these once per frame at 60 fps; here they are per second.
            particles += Particle(
                x = x,
                y = y,
                vx = ((random.nextFloat() * 2 - 1) * force - speed * 0.005f) * 60,
                vy = (random.nextFloat() * 2 - 1) * force * 60,
                size = random.nextFloat() * 5 + 2,
                color = color,
                decay = (random.nextFloat() * 0.03f + 0.01f) * 60,
            )
        }
    }

    companion object {
        const val GRAVITY = 1500f

        /** A full jump is 120 high and takes 0.8 seconds. */
        const val JUMP_FORCE = 600f

        /** What is left of it after letting go: a quick tap gives a hop about 80 to 90 high. */
        const val HOP_FORCE = 300f
        const val SHORTEST_HOLD = 0.09f
        const val EARLY_TAP = 0.12f

        /** A tap on slide keeps the goat down for this long, enough to get under a blade. */
        const val SHORTEST_SLIDE = 0.55f

        /** From the top of a jump to the ground in about a tenth of a second. */
        const val DIVE_SPEED = 1000f

        const val START_SPEED = 350f
        const val MAX_SPEED = 1000f
        const val SPEED_INCREASE = 15f

        /** After this part of the way to the top speed, it speeds up at only [SLOW_RATE] of the rate. */
        const val QUICK_PART = 0.7f
        const val SLOW_RATE = 0.2f
        const val MIN_SIGHT = 0.72f
        const val MENU_SPEED = 120f

        /**
         * Things come and go this far past the edges. Most look wider than their solid part: a big ring
         * and its glow stick out by 73 on both sides.
         */
        const val OUT_OF_SIGHT = 100f

        const val FIRST_BLOCK = 2.05f
        const val MIN_GAP = 250f

        /** Only boxes up to this score. */
        const val WARM_UP = 3

        /** The first blade comes at this score. */
        const val FIRST_BLADE = 10

        /** Time to change the scenery between two acts, before the next obstacle appears. */
        const val CHANGE_TIME = 2.1f

        /** How much closer together everything gets in the end. */
        const val TIGHTEST = 0.8f

        /** Twins are this many seconds apart. */
        const val TWIN_GAP = 0.2f

        const val JACK_SHUT = 46f
        const val JACK_WARNING = 0.6f
        const val JACK_TIME = 0.12f
        const val SWING = 20f
        const val TRAPEZE_BOTTOM = 104f
        const val BLADE_BOTTOM = 48f
        const val BLADE_TOP = 132f

        /** How thick the pole is that a blade hangs from. */
        const val POLE = 12f
        const val HOOP_BOTTOM = 32f
        const val HOOP_TOP = 162f

        /** Weights roll at this many times the speed of the track. */
        const val WEIGHT_PACE = 1.25f

        /** Tickets for getting past the strongman. */
        const val STRONGMAN_PRIZE = 10
        const val TICKET_CHANCE = 0.45f
        const val TICKET_REACH = 46f

        const val PLAYER_RADIUS = 35f
        const val HIT_RADIUS = 25f
        const val SLIDE_RADIUS = 13f
        const val SLIDE_RISE = 17f
        const val SLIDE_REACH = 14f
        const val DROP_HEIGHT = 200f

        const val MAX_STEP = 0.05f
        const val SCROLL_PERIOD = 28800f

        const val POISON = 0xFFA8FF3E.toInt()
        const val BLOOD = 0xFFFF2A3C.toInt()
        const val GOLD = 0xFFFFC247.toInt()
        const val BONE = 0xFFF4E7CB.toInt()
        const val EMBER = 0xFFFF7A1A.toInt()
        const val VIOLET = 0xFFC45CFF.toInt()

        /** The colour of sliding: the button, and what to slide under. */
        const val ICE = 0xFF7FE9FF.toInt()

        /** Not green: that is the goat's colour. */
        val OBSTACLE_COLORS = intArrayOf(BLOOD, EMBER, GOLD, VIOLET)
    }
}
