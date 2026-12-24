package com.beardedgoat.sidescrollersprint

import android.media.SoundPool
import android.view.View
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs on a real or emulated phone: checks that the app starts, plays and makes sound. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    @Test fun playsARunFromStartToCrash() {
        MainActivity.leaderboard = Leaderboard("http://127.0.0.1:9") // stay off the real leaderboard
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            val engine = activity.findViewById<GameView>(R.id.game).engine
            onMain { activity.findViewById<View>(R.id.start).performClick() }
            waitFor("landing", engine) { engine.grounded && engine.phase == Phase.RUNNING }
            waitFor("the crash", engine) { engine.phase == Phase.GAME_OVER }
            onMain { assertTrue(activity.findViewById<View>(R.id.game_over_panel).isVisible) }
        }
    }

    /**
     * Runs [work] between two frames. Not ActivityScenario.onActivity: that first waits for the app
     * to be idle, and on a slow emulator a running game is never idle until it is over.
     */
    private fun onMain(work: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(work)

    /** Emulators can be slow, so this waits patiently instead of for a fixed time. */
    private fun waitFor(what: String, engine: GameEngine, condition: () -> Boolean) {
        var done = false
        var state = ""
        repeat(300) {
            onMain {
                done = condition()
                state = "${engine.phase}, grounded ${engine.grounded}, speed ${engine.speed}, blocks ${engine.obstacles.size}"
            }
            if (done) return
            Thread.sleep(100)
        }
        fail("Gave up waiting for $what: $state")
    }

    @Test fun soundFilesLoad() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pool = SoundPool.Builder().build()
        val loaded = CountDownLatch(2)
        pool.setOnLoadCompleteListener { _, _, status -> if (status == 0) loaded.countDown() }
        pool.load(context, R.raw.jump, 1)
        pool.load(context, R.raw.gameover, 1)
        assertTrue(loaded.await(10, TimeUnit.SECONDS))
        pool.release()
    }
}
