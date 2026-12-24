package com.beardedgoat.sidescrollersprint

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * The rules of the game with no Android code in them, so they can be unit tested.
 * Ported from the web version with the same tuning numbers, except that upright phones show less
 * of the track ahead and so get a lower top speed.
 *
 * Distances are in "world units" (one CSS pixel in the web version). [floorY] is the ground.
 */
class GameEngine(private val random: Random = Random.Default) {

    enum class Phase { IDLE, RUNNING, PAUSED, GAME_OVER }

    class Obstacle(var x: Float, val w: Float, val h: Float, val colorIndex: Int) {
        var passed = false
    }

    class Particle(var x: Float, var y: Float, val vx: Float, val vy: Float, val size: Float, val color: Int, val decay: Float) {
        var life = 1f
    }

    var onJump: () -> Unit = {}
    var onGameOver: (score: Int) -> Unit = {}

    var phase = Phase.IDLE
        private set
    var score = 0
        private set
    var speed = START_SPEED
        private set

    /** Top speed. Lower on narrow screens, so a block is always in sight for [MIN_SIGHT] seconds. */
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

    val obstacles = ArrayList<Obstacle>()
    val particles = ArrayList<Particle>()

    private var trailTimer = 0f
    private var spawnTimer = 0f
    private var nextSpawnTime = 0f

    fun resize(width: Float, floorY: Float, playerX: Float) {
        this.width = width
        this.floorY = floorY
        this.playerX = playerX
        maxSpeed = ((width - playerX) / MIN_SIGHT).coerceIn(START_SPEED, MAX_SPEED)
        if (grounded) playerY = floorY - PLAYER_RADIUS
    }

    fun start() {
        score = 0
        speed = START_SPEED
        obstacles.clear()
        particles.clear()
        playerY = floorY - DROP_HEIGHT
        velocityY = 0f
        grounded = false
        trailTimer = 0f
        spawnTimer = 0f
        // Narrow screens hold the first block back, so it never arrives sooner than on wide ones.
        nextSpawnTime = max(0f, FIRST_BLOCK - (width - playerX) / START_SPEED)
        phase = Phase.RUNNING
    }

    fun pause() {
        if (phase == Phase.RUNNING) phase = Phase.PAUSED
    }

    fun resume() {
        if (phase == Phase.PAUSED) phase = Phase.RUNNING
    }

    /** Leaves the run and goes back to the menu. */
    fun quit() {
        phase = Phase.IDLE
        obstacles.clear()
        particles.clear()
    }

    fun jump() {
        if (phase != Phase.RUNNING || !grounded) return
        velocityY = -JUMP_FORCE
        grounded = false
        burst(playerX, playerY + PLAYER_RADIUS, 8, CYAN)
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
        // Every screen takes the same time to reach its top speed.
        val increase = SPEED_INCREASE * (maxSpeed - START_SPEED) / (MAX_SPEED - START_SPEED)
        speed = min(maxSpeed, speed + increase * dt)
        maybeSpawn(dt)
        if (updateObstacles(dt)) {
            phase = Phase.GAME_OVER
            burst(playerX, playerY, 24, PINK, force = 5f)
            burst(playerX, playerY, 12, WHITE, force = 5f)
            onGameOver(score)
            return
        }
        updateParticles(dt)
    }

    private fun updatePlayer(dt: Float) {
        // Exact for constant gravity, so jumps are the same height at 60, 90 and 120 Hz.
        playerY += velocityY * dt + GRAVITY * dt * dt / 2
        velocityY += GRAVITY * dt

        trailTimer += dt
        if (trailTimer > 0.05f) {
            burst(playerX - 10, playerY + 10, 1, CYAN)
            trailTimer = 0f
        }

        val floor = floorY - PLAYER_RADIUS
        if (playerY >= floor) {
            playerY = floor
            velocityY = 0f
            if (!grounded) burst(playerX, playerY + PLAYER_RADIUS, 5, WHITE)
            grounded = true
        } else {
            grounded = false
        }
    }

    private fun maybeSpawn(dt: Float) {
        spawnTimer += dt
        if (spawnTimer < nextSpawnTime) return
        val last = obstacles.lastOrNull()
        if (last != null && width - (last.x + last.w) <= MIN_GAP) return
        obstacles += Obstacle(
            x = width,
            w = 30 + random.nextFloat() * 20,
            h = 40 + random.nextFloat() * 40,
            colorIndex = random.nextInt(OBSTACLE_COLORS.size),
        )
        spawnTimer = 0f
        nextSpawnTime = SPAWN_MIN + random.nextFloat() * (SPAWN_MAX - SPAWN_MIN)
    }

    /** Returns true if the player hit something. */
    private fun updateObstacles(dt: Float): Boolean {
        val iterator = obstacles.iterator()
        while (iterator.hasNext()) {
            val o = iterator.next()
            o.x -= speed * dt
            if (hits(o)) return true
            if (!o.passed && o.x + o.w < playerX - PLAYER_RADIUS) {
                o.passed = true
                score++
                burst(playerX, playerY - 40, 5, YELLOW)
            }
            if (o.x + o.w < 0) iterator.remove()
        }
        return false
    }

    /** Circle against rectangle, with the circle shrunk a little so near misses are forgiven. */
    private fun hits(o: Obstacle): Boolean {
        val r = PLAYER_RADIUS - HIT_PADDING
        val distX = abs(playerX - o.x - o.w / 2)
        val distY = abs(playerY - (floorY - o.h) - o.h / 2)
        if (distX > o.w / 2 + r || distY > o.h / 2 + r) return false
        if (distX <= o.w / 2 || distY <= o.h / 2) return true
        val dx = distX - o.w / 2
        val dy = distY - o.h / 2
        return dx * dx + dy * dy <= r * r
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
        const val JUMP_FORCE = 600f
        const val START_SPEED = 350f
        const val MAX_SPEED = 1000f
        const val SPEED_INCREASE = 15f
        const val MIN_SIGHT = 0.72f
        const val MENU_SPEED = 120f
        const val FIRST_BLOCK = 2.05f
        const val SPAWN_MIN = 1.0f
        const val SPAWN_MAX = 2.2f
        const val MIN_GAP = 250f

        const val PLAYER_RADIUS = 35f
        const val DROP_HEIGHT = 200f
        const val HIT_PADDING = 10f

        const val MAX_STEP = 0.05f
        const val SCROLL_PERIOD = 28800f

        const val CYAN = 0xFF00F3FF.toInt()
        const val PINK = 0xFFFF00FF.toInt()
        const val PURPLE = 0xFFBC13FE.toInt()
        const val YELLOW = 0xFFFFE600.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val ORANGE = 0xFFFF7A1A.toInt()

        /** Not purple: that is the colour of the track, and blocks have to stand out. */
        val OBSTACLE_COLORS = intArrayOf(PINK, CYAN, ORANGE, YELLOW)
    }
}
