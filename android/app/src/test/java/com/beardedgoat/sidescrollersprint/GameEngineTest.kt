package com.beardedgoat.sidescrollersprint

import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PLAYER_RADIUS
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {
    private val engine = GameEngine(Random(1))
    private val ground get() = engine.floorY - PLAYER_RADIUS

    private fun run(seconds: Float, fps: Int = 60, eachFrame: () -> Unit = {}) {
        repeat((seconds * fps).toInt()) {
            eachFrame()
            engine.update(1f / fps)
        }
    }

    @Test fun `the first block takes two seconds to arrive on any screen`() {
        for ((width, playerX) in listOf(800f to 80f, 540f to 100f)) {
            engine.resize(width, 900f, playerX)
            engine.start()
            var seconds = 0f
            while (engine.phase == Phase.RUNNING) {
                engine.update(1f / 60)
                seconds += 1f / 60
            }
            assertEquals("$width wide", 2.05f, seconds, 0.15f)
        }
    }

    @Test fun `player drops in and lands on the ground`() {
        engine.start()
        run(1f)
        assertTrue(engine.grounded)
        assertEquals(ground, engine.playerY, 0.01f)
    }

    @Test fun `doing nothing ends in a crash with no points`() {
        var reported = -1
        engine.onGameOver = { reported = it }
        engine.start()
        run(5f)
        assertEquals(Phase.GAME_OVER, engine.phase)
        assertEquals(0, reported)
    }

    @Test fun `jump is the same height at every refresh rate`() {
        for (fps in listOf(30, 60, 90, 120)) {
            engine.start()
            run(1f, fps)
            engine.jump()
            var top = engine.playerY
            run(0.8f, fps) { top = minOf(top, engine.playerY) }
            assertEquals("at $fps fps", 120f, ground - top, 1.5f)
        }
    }

    /** How high a jump gets if the finger comes up after [hold] seconds. */
    private fun height(hold: Float, fps: Int = 60): Float {
        engine.start()
        run(1f, fps)
        engine.jump()
        var top = engine.playerY
        run(hold, fps) { top = minOf(top, engine.playerY) }
        engine.release()
        run(0.8f, fps) { top = minOf(top, engine.playerY) }
        return ground - top
    }

    @Test fun `a quick tap is a hop and a long press a full jump`() {
        for (fps in listOf(30, 60, 90, 120)) {
            assertEquals("quickest tap at $fps fps", 70f, height(0f, fps), 9f)
            assertEquals("slow tap at $fps fps", 87f, height(0.11f, fps), 9f)
            assertEquals("long press at $fps fps", 120f, height(0.4f, fps), 1.5f)
        }
        assertTrue("the longer, the higher", height(0.05f) < height(0.13f) && height(0.13f) < height(0.2f))
    }

    @Test fun `cannot jump again in mid air`() {
        var jumps = 0
        engine.onJump = { jumps++ }
        engine.start()
        engine.jump() // still falling in, and far from the ground
        run(1f)
        assertEquals(0, jumps)
        engine.jump()
        engine.update(1f / 60)
        engine.jump()
        run(0.7f)
        assertEquals(1, jumps)
    }

    @Test fun `a tap just before landing still counts`() {
        for ((early, counts) in listOf(0.03f to true, 0.1f to true, 0.2f to false)) {
            var jumps = 0
            engine.start()
            run(1f)
            engine.jump()
            engine.onJump = { jumps++ }
            run(0.8f - early)
            assertFalse(engine.grounded)
            engine.jump()
            engine.release()
            run(0.25f)
            assertEquals("$early seconds early", if (counts) 1 else 0, jumps)
        }
    }

    /** Plays with the [Bot] until it crashes or reaches [goal]. */
    private fun play(engine: GameEngine, from: Act = Act.MIDWAY, goal: Int, late: Float = 0f, eachFrame: () -> Unit = {}) {
        val bot = Bot(engine).also { it.late = late }
        engine.start(from)
        while (engine.phase == Phase.RUNNING && engine.score < goal) {
            bot.play()
            engine.update(1f / 60)
            eachFrame()
        }
    }

    private fun phone(seed: Int) = GameEngine(Random(seed)).apply { resize(540f, 900f, 100f) }
    private fun tablet(seed: Int) = GameEngine(Random(seed)).apply { resize(800f, 900f, 80f) }

    @Test fun `every act can be survived, to the end and long after`() {
        for (seed in 1..30) for ((engine, top) in listOf(phone(seed) to 440 / GameEngine.MIN_SIGHT, tablet(seed) to GameEngine.MAX_SPEED)) {
            val acts = mutableListOf<Act>()
            val met = mutableSetOf<Kind>()
            engine.onAct = {
                assertTrue("the track is empty when the scenery changes", engine.obstacles.isEmpty())
                acts += it
            }
            play(engine, goal = 400) { engine.obstacles.forEach { met += it.kind } }
            assertEquals("seed $seed, ${engine.act} at ${engine.score}", Phase.RUNNING, engine.phase)
            assertEquals(Act.entries, acts)
            assertEquals("everything turned up", Kind.entries.toSet() - Kind.TWINS, met)
            assertEquals(top, engine.speed, 0.01f)
        }
    }

    @Test fun `every act opens with what is new in it`() {
        for (seed in 1..40) {
            val engine = phone(seed)
            var opening: Act? = null
            engine.onAct = { opening = it }
            play(engine, goal = Act.RINGMASTER.from + 5) {
                val act = opening
                if (act != null && engine.obstacles.isNotEmpty()) {
                    val met = if (engine.obstacles.size == 2) Kind.TWINS else engine.obstacles.single().kind
                    assertEquals("seed $seed, $act at ${engine.score}", act.kinds.first(), met)
                    opening = null
                }
            }
            assertEquals(Act.RINGMASTER, engine.act)
        }
    }

    @Test fun `there is room for a small mistake`() {
        for (late in listOf(-0.05f, 0.05f)) for (act in Act.entries) for (seed in 1..10) {
            val engine = phone(seed)
            play(engine, from = act, goal = act.from + 40, late = late)
            assertEquals("$late late, seed $seed, ${engine.act} at ${engine.score}", Phase.RUNNING, engine.phase)
        }
    }

    @Test fun `it keeps getting harder`() {
        fun secondsFor(from: Int, points: Int): Float = (1..20).map { seed ->
            val engine = phone(seed)
            play(engine, goal = from)
            var frames = 0
            val bot = Bot(engine)
            while (engine.score < from + points) {
                bot.play()
                engine.update(1f / 60)
                assertEquals(Phase.RUNNING, engine.phase)
                frames++
            }
            frames / 60f
        }.average().toFloat()
        val pace = listOf(5, 130, 180, 230).map { secondsFor(it, 30) }
        assertEquals("each stretch is quicker than the one before: $pace", pace.sortedDescending(), pace)
        assertTrue("$pace", pace.last() < pace.first() * 0.75f)
    }

    @Test fun `obstacles are always in sight for long enough`() {
        val engine = phone(3)
        val seen = HashMap<GameEngine.Obstacle, Float>()
        val bot = Bot(engine)
        engine.start()
        while (engine.score < 200) {
            bot.play()
            engine.update(1f / 60)
            for (o in engine.obstacles) if (o.x > engine.playerX && o.x < engine.width) seen[o] = (seen[o] ?: 0f) + 1f / 60
            for (o in engine.obstacles) if (o.passed) seen.remove(o)?.let { assertTrue("${o.kind} for $it", it > 0.68f) }
        }
    }

    @Test fun `a jack stays shut until just before you get there`() {
        val engine = phone(2)
        engine.start(Act.GHOST_TRAIN)
        while (engine.obstacles.isEmpty()) engine.update(1f / 60)
        val jack = engine.obstacles.single()
        assertEquals(Kind.JACK, jack.kind)
        while ((jack.middle - engine.playerX) / engine.speed > 0.62f) engine.update(1f / 60)
        assertEquals(GameEngine.JACK_SHUT, jack.h, 0f)
        run(engine, 0.2f)
        assertEquals("all the way out in time to react", jack.fullHeight, jack.h, 0f)
        assertTrue((jack.middle - engine.playerX) / engine.speed > 0.35f)
    }

    private fun run(engine: GameEngine, seconds: Float) = repeat((seconds * 60).toInt()) { engine.update(1f / 60) }

    @Test fun `jumping into a trapeze is a crash and staying down is a point`() {
        for (jump in listOf(false, true)) {
            val engine = phone(5)
            engine.start(Act.BIG_TOP)
            while (engine.obstacles.isEmpty()) engine.update(1f / 60)
            val trapeze = engine.obstacles.first()
            assertEquals(Kind.TRAPEZE, trapeze.kind)
            while (!trapeze.passed && engine.phase == Phase.RUNNING) {
                if (jump && (trapeze.middle - engine.playerX) / engine.speed < 0.3f) engine.jump()
                engine.update(1f / 60)
            }
            assertEquals(if (jump) Phase.GAME_OVER else Phase.RUNNING, engine.phase)
            assertEquals(Act.BIG_TOP.from + if (jump) 0 else 1, engine.score)
        }
    }

    @Test fun `a tap on slide is a short slide and holding it stays low`() {
        for ((hold, still) in listOf(0f to false, 1.2f to true)) {
            engine.start()
            run(1f)
            engine.slide()
            if (hold == 0f) engine.standUp()
            assertTrue(engine.sliding)
            run(GameEngine.SHORTEST_SLIDE - 0.05f)
            assertTrue("long enough for a blade", engine.sliding)
            run(0.1f)
            assertEquals(still, engine.sliding)
            engine.standUp()
            run(0.05f)
            assertFalse("gets up when the finger does", engine.sliding)
        }
    }

    @Test fun `slide in mid air dives to the ground, and a jump ends a slide`() {
        engine.start()
        run(1f)
        engine.jump()
        run(0.4f)
        assertEquals("at the top", 120f, ground - engine.playerY, 3f)
        engine.slide()
        engine.standUp()
        assertFalse("not while it is in the air", engine.sliding)
        run(0.15f)
        assertTrue(engine.grounded && engine.sliding)
        engine.jump()
        engine.update(1f / 60)
        assertFalse(engine.grounded || engine.sliding)
        run(1f)
        assertFalse("back on its feet", engine.sliding)
    }

    /** Up to the first blade, then [act] in every frame with the seconds until the blade is over the goat. */
    private fun meetBlade(seed: Int, act: GameEngine.(Float) -> Unit): GameEngine {
        val engine = phone(seed)
        val bot = Bot(engine)
        engine.start()
        while (engine.obstacles.singleOrNull { !it.passed }?.kind != Kind.BLADE) {
            bot.play()
            engine.update(1f / 60)
        }
        val blade = engine.obstacles.single { !it.passed }
        while (!blade.passed && engine.phase == Phase.RUNNING) {
            engine.act((blade.middle - engine.playerX) / engine.speed)
            engine.update(1f / 60)
        }
        return engine
    }

    @Test fun `only a slide gets past a blade`() {
        for (seed in 1..10) {
            assertEquals("running", Phase.GAME_OVER, meetBlade(seed) {}.phase)
            for (early in 1..12) {
                assertEquals("full jump", Phase.GAME_OVER, meetBlade(seed) { if (it < early * 0.05f) jump() }.phase)
                assertEquals("hop", Phase.GAME_OVER, meetBlade(seed) { if (it < early * 0.05f) jump().also { release() } }.phase)
            }
            assertEquals("tap", Phase.RUNNING, meetBlade(seed) { if (it < 0.3f && !sliding) slide().also { standUp() } }.phase)
            assertEquals("hold", Phase.RUNNING, meetBlade(seed) { if (it < 0.9f && !sliding) slide() }.phase)
        }
    }

    @Test fun `a pause under a blade is not a crash`() {
        for (seed in 1..10) {
            var paused = false
            val engine = meetBlade(seed) {
                if (it < 0.8f && !sliding && !paused) slide()
                if (it < 0.12f && !paused) {
                    paused = true
                    pause()
                    standUp() // the finger comes up to press resume
                    resume()
                }
            }
            assertTrue(paused)
            assertEquals("seed $seed", Phase.RUNNING, engine.phase)
        }
    }

    @Test fun `the first blade comes once you can jump, but still in the first act`() {
        for (seed in 1..40) {
            val engine = phone(seed)
            var first = -1
            play(engine, goal = Act.MIRRORS.from) { if (first < 0 && engine.obstacles.any { it.kind == Kind.BLADE }) first = engine.score }
            assertTrue("seed $seed: at $first", first in GameEngine.FIRST_BLADE..GameEngine.FIRST_BLADE + 4)
        }
    }

    @Test fun `the rings start big and are small in the last act`() {
        val sizes = mutableMapOf<Act, MutableSet<Float>>()
        for (seed in 1..10) phone(seed).let { engine ->
            play(engine, goal = 200) { engine.obstacles.filter { it.kind == Kind.HOOP }.forEach { sizes.getOrPut(engine.act) { mutableSetOf() } += it.size } }
        }
        assertEquals(mapOf(Act.BIG_TOP to setOf(1.3f), Act.RINGMASTER to setOf(1f)), sizes)
    }

    /** How far a picture and its glow reach to both sides of the middle of what it shows. */
    private fun halfWidth(o: GameEngine.Obstacle) = when (o.kind) {
        Kind.HOOP -> (Scenery.HOOP_WIDTH / 2 + Scenery.MARGIN) * o.size
        Kind.BLADE -> Scenery.BLADE_WIDTH / 2 + Scenery.MARGIN + GameEngine.SWING
        Kind.TRAPEZE -> Scenery.TRAPEZE_WIDTH / 2 + Scenery.MARGIN + GameEngine.SWING
        else -> o.w / 2 + Scenery.MARGIN * 1.5f
    }

    @Test fun `nothing pops up or vanishes in plain sight`() {
        for (seed in 1..5) {
            val engine = phone(seed)
            val known = HashMap<GameEngine.Obstacle, Float>()
            play(engine, goal = 200) {
                val frame = engine.speed * GameEngine.WEIGHT_PACE / 60
                for (o in engine.obstacles) if (o !in known) assertTrue("${o.kind} appears at ${o.middle}", o.middle - halfWidth(o) > engine.width - frame)
                for ((o, middle) in known) if (o !in engine.obstacles) assertTrue("${o.kind} vanishes at $middle", middle + halfWidth(o) < frame)
                known.clear()
                engine.obstacles.associateWithTo(known) { it.middle }
            }
            assertEquals(Phase.RUNNING, engine.phase)
        }
    }

    @Test fun `folding the phone in mid air changes nothing about the jump`() {
        val engine = phone(4)
        val bot = Bot(engine)
        engine.start(Act.RINGMASTER)
        while (engine.grounded || engine.ticketsInSight.isEmpty()) {
            bot.play()
            engine.update(1f / 60)
        }
        fun height() = engine.floorY - engine.playerY
        fun tickets() = engine.ticketsInSight.map { engine.floorY - it.y }
        val before = height() to tickets()
        engine.resize(900f, 640f, 100f)
        assertEquals(before.first, height(), 0.01f)
        before.second.zip(tickets()).forEach { (then, now) -> assertEquals(then, now, 0.01f) }
        assertFalse(engine.grounded)
        run(engine, 1f)
        engine.resize(540f, 900f, 100f)
        assertEquals("on the ground", PLAYER_RADIUS, height(), 0.01f)
    }

    @Test fun `a smaller screen slows the run down at once`() {
        val engine = tablet(1)
        play(engine, goal = 300)
        assertEquals(GameEngine.MAX_SPEED, engine.speed, 0.01f)
        engine.resize(540f, 900f, 100f)
        assertEquals(engine.maxSpeed, engine.speed, 0.01f)
        engine.resize(200f, 900f, 100f) // too narrow for any speed: nothing may break
        engine.start()
        run(engine, 1f)
        assertTrue(engine.obstacles.all { it.w > 0 && it.h > 0 })
    }

    @Test fun `a pause does not cut a jump short`() {
        engine.start()
        run(1f)
        engine.jump()
        run(0.05f)
        engine.pause()
        engine.release() // the finger comes up to press resume
        engine.resume()
        var top = engine.playerY
        run(0.7f) { top = minOf(top, engine.playerY) }
        assertEquals(120f, ground - top, 1.5f)
    }

    @Test fun `a full jump fits through a big ring but not through a small one`() {
        for ((act, end) in listOf(Act.BIG_TOP to Phase.RUNNING, Act.RINGMASTER to Phase.GAME_OVER)) for (seed in 1..60) {
            val engine = phone(seed)
            val bot = Bot(engine)
            engine.start(act)
            // Up to the first ring that comes alone.
            while (engine.obstacles.singleOrNull { !it.passed }?.kind != Kind.HOOP) {
                bot.play()
                engine.update(1f / 60)
            }
            val ring = engine.obstacles.single { !it.passed }
            while (!ring.passed && engine.phase == Phase.RUNNING) {
                if (engine.grounded && (ring.middle - engine.playerX) / engine.speed < 0.4f) engine.jump()
                engine.update(1f / 60)
            }
            assertEquals("$act, seed $seed", end, engine.phase)
        }
    }

    @Test fun `near misses are worth a point more, but don't come for free`() {
        var close = 0
        var points = 0
        for (seed in 1..20) for (late in listOf(-0.12f, -0.06f, 0f, 0.06f, 0.1f)) {
            val engine = phone(seed)
            var here = 0
            var passed = 0
            engine.onNearMiss = { here++ }
            val bot = Bot(engine).also { it.late = late }
            engine.start()
            while (engine.phase == Phase.RUNNING && engine.score < 60) {
                bot.play()
                engine.update(1f / 60)
                passed = engine.score - here
            }
            close += here
            points += passed
        }
        assertTrue("$close of $points", close > points / 50 && close < points / 4)
    }

    @Test fun `tickets can be reached and are counted`() {
        var counted = 0
        engine.onTicket = { counted++ }
        engine.resize(540f, 900f, 100f)
        play(engine, goal = 100)
        assertEquals(counted + GameEngine.STRONGMAN_PRIZE, engine.tickets)
        assertTrue("$counted tickets", counted in 15..80)
        engine.start()
        assertEquals("a new run starts at none", 0, engine.tickets)
    }

    @Test fun `each block scores once`() {
        play(engine, goal = 20)
        assertEquals(Phase.RUNNING, engine.phase)
        assertTrue(engine.score in 20..21)
        assertTrue(engine.obstacles.count { !it.passed } <= 2)
    }

    @Test fun `the scenery moves behind the menu but nothing else does`() {
        run(1f)
        assertEquals(GameEngine.MENU_SPEED, engine.scroll, 0.1f)
        assertTrue(engine.obstacles.isEmpty())
        assertEquals(Phase.IDLE, engine.phase)
    }

    @Test fun `paused game does not move`() {
        engine.start()
        run(1f)
        engine.pause()
        val x = engine.obstacles.first().x
        run(1f)
        assertEquals(x, engine.obstacles.first().x, 0f)
        engine.jump()
        assertTrue(engine.grounded)
        engine.resume()
        run(0.1f)
        assertTrue(engine.obstacles.first().x < x)
    }

    @Test fun `a long hitch does not teleport anything`() {
        engine.start()
        engine.update(1f / 60)
        val x = engine.obstacles.first().x
        engine.update(10f)
        assertTrue(x - engine.obstacles.first().x < 20)
    }

    @Test fun `restart clears the old run`() {
        engine.start()
        run(5f)
        engine.start()
        assertEquals(Phase.RUNNING, engine.phase)
        assertEquals(GameEngine.START_SPEED, engine.speed, 0f)
        assertTrue(engine.obstacles.isEmpty())
        assertFalse(engine.grounded)
    }
}
