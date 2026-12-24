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
            scenario.onActivity { it.findViewById<View>(R.id.start).performClick() }
            scenario.waitFor("landing") { it.engine.grounded && it.engine.phase == Phase.RUNNING }
            scenario.waitFor("the crash") { it.engine.phase == Phase.GAME_OVER }
            scenario.onActivity { assertTrue(it.findViewById<View>(R.id.game_over_panel).isVisible) }
        }
    }

    /** Emulators can be slow, so this waits patiently instead of for a fixed time. */
    private fun ActivityScenario<MainActivity>.waitFor(what: String, condition: (GameView) -> Boolean) {
        var done = false
        repeat(300) {
            onActivity { done = condition(it.findViewById(R.id.game)) }
            if (done) return
            Thread.sleep(100)
        }
        fail("Gave up waiting for $what")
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
