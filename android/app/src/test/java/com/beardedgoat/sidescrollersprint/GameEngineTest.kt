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

    /** Jumps when the next block is close enough, like a decent player. */
    private fun autopilot() {
        val next = engine.obstacles.firstOrNull { it.x + it.w > engine.playerX - 25 } ?: return
        val secondsAway = (next.x + next.w / 2 - engine.playerX) / engine.speed
        if (secondsAway < 0.4f) engine.jump()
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
            assertEquals("$width wide", 1.95f, seconds, 0.15f)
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

    @Test fun `cannot jump again in mid air`() {
        var jumps = 0
        engine.onJump = { jumps++ }
        engine.start()
        engine.jump() // still falling in
        assertEquals(0, jumps)
        run(1f)
        engine.jump()
        engine.update(1f / 60)
        engine.jump()
        assertEquals(1, jumps)
    }

    @Test fun `a good player can survive to top speed`() = survives(width = 800f, playerX = 80f, topSpeed = GameEngine.MAX_SPEED)

    @Test fun `an upright phone is slower but just as fair`() = survives(width = 540f, playerX = 100f, topSpeed = 440 / GameEngine.MIN_SIGHT)

    private fun survives(width: Float, playerX: Float, topSpeed: Float) {
        for (seed in 1..20) {
            val engine = GameEngine(Random(seed))
            engine.resize(width, 900f, playerX)
            engine.start()
            repeat(60 * 90) {
                val next = engine.obstacles.firstOrNull { it.x + it.w > engine.playerX - 25 }
                if (next != null && (next.x + next.w / 2 - engine.playerX) / engine.speed < 0.4f) engine.jump()
                engine.update(1f / 60)
            }
            assertEquals("seed $seed", Phase.RUNNING, engine.phase)
            assertEquals(topSpeed, engine.speed, 0.01f)
            assertTrue("score ${engine.score}", engine.score > 40)
        }
    }

    @Test fun `each block scores once`() {
        engine.start()
        run(20f, eachFrame = ::autopilot)
        val stillAhead = engine.obstacles.count { !it.passed }
        assertEquals(Phase.RUNNING, engine.phase)
        assertTrue(engine.score in 8..20)
        assertTrue(stillAhead <= 2)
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
