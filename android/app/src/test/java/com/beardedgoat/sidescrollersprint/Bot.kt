package com.beardedgoat.sidescrollersprint

import com.beardedgoat.sidescrollersprint.GameEngine.Companion.WEIGHT_PACE
import com.beardedgoat.sidescrollersprint.GameEngine.Obstacle

/** Plays like a decent person who knows every obstacle. Call [play] before each frame. */
class Bot(
    private val engine: GameEngine,
    private val press: () -> Unit = engine::jump,
    private val letGo: () -> Unit = engine::release,
    private val slide: () -> Unit = {
        engine.slide()
        engine.standUp()
    },
) {

    /** Seconds by which every jump and slide is late, to see how forgiving the game is. */
    var late = 0f

    fun play() {
        if (!engine.grounded) return
        val next = engine.obstacles.firstOrNull { !it.passed && it.middle > engine.playerX - 20 } ?: return
        when (next.kind) {
            Kind.TRAPEZE -> {}
            Kind.BLADE -> if (!engine.sliding && seconds(next.middle, 1f) < 0.28f - late) slide()
            Kind.BOX -> twinOf(next).let { twin ->
                if (twin == null) hop(next) else if (seconds((next.middle + twin.middle) / 2, 1f) < 0.4f - late) press()
            }
            Kind.HOOP -> hop(next)
            else -> if (seconds(next.middle, if (next.kind == Kind.WEIGHT) WEIGHT_PACE else 1f) < 0.4f - late) press()
        }
    }

    private fun hop(o: Obstacle) {
        if (seconds(o.middle, 1f) < 0.28f - late) {
            press()
            letGo()
        }
    }

    private fun twinOf(o: Obstacle) = engine.obstacles.getOrNull(engine.obstacles.indexOf(o) + 1)
        ?.takeIf { it.kind == Kind.BOX && it.middle - o.middle < engine.speed * 0.4f }

    private fun seconds(x: Float, pace: Float) = (x - engine.playerX) / (engine.speed * pace)
}
