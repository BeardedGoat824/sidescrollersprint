package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.media3.common.Player
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/** Plays the real app on a simulated phone. Saves pictures to app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xhdpi")
class MainActivityTest {

    private lateinit var activity: MainActivity
    private val controller by lazy { Robolectric.buildActivity(MainActivity::class.java) }
    private val game get() = activity.findViewById<GameView>(R.id.game)
    private val engine get() = game.engine

    @Before fun launch() {
        // Refresh the simulated screen at 60 Hz, in step with the test's own clock.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        // Nothing listens here, so the tests never touch the real leaderboard.
        MainActivity.leaderboard = Leaderboard("http://127.0.0.1:9")
        // Pretend songs: a simulated phone can't play them, but the app still picks and starts them.
        MainActivity.songs = { listOf("menu-a", "run-a", "run-b", "run-c", "crash-a", "record-a", "pause-a", "about-a").map { "file:///none/$it.mp3".toUri() } }
        RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).edit().clear().commit()
        activity = controller.setup().get()
        passTime(32)
    }

    private fun view(id: Int): View = activity.findViewById(id)

    /** Moves time along one screen refresh at a time; a single long jump would draw only one frame. */
    private fun passTime(ms: Long) = repeat((ms / 16).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
    }

    private fun tap() {
        val now = SystemClock.uptimeMillis()
        game.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 400f, 900f, 0))
        game.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 400f, 900f, 0))
    }
    private fun screenshot(name: String) {
        passTime(32) // let the latest changes be laid out
        val root = view(R.id.root)
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun startAs(name: String) {
        activity.findViewById<EditText>(R.id.name).setText(name)
        view(R.id.start).performClick()
    }

    @Test fun `play, jump, crash and restart`() {
        screenshot("menu")
        startAs("goat")
        assertFalse(view(R.id.menu).isVisible)
        passTime(1300)
        assertTrue(engine.grounded)
        tap()
        passTime(150)
        assertFalse(engine.grounded)
        screenshot("playing")

        passTime(500)
        screenshot("playing_later")
        passTime(8000)
        assertEquals(Phase.GAME_OVER, engine.phase)
        assertTrue(view(R.id.game_over_panel).isVisible)
        screenshot("game_over")

        passTime(600)
        view(R.id.retry).performClick()
        assertEquals(Phase.RUNNING, engine.phase)
        assertFalse(view(R.id.game_over_panel).isVisible)
        assertTrue(view(R.id.pause).isVisible)
    }

    @Test fun `a frantic tap at the crash does not restart`() {
        startAs("goat")
        while (engine.phase == Phase.RUNNING) passTime(16)
        view(R.id.retry).performClick()
        assertEquals(Phase.GAME_OVER, engine.phase)
    }

    @Test fun `leaving the app pauses the run`() {
        startAs("goat")
        passTime(500)
        controller.pause()
        assertEquals(Phase.PAUSED, engine.phase)
        controller.resume()
        assertTrue(view(R.id.pause_panel).isVisible)
        screenshot("paused")
        view(R.id.resume).performClick()
        assertEquals("3", activity.findViewById<TextView>(R.id.countdown).text.toString())
        assertEquals(Phase.PAUSED, engine.phase)
        screenshot("countdown")
        passTime(1600)
        assertFalse(view(R.id.countdown).isVisible)
        assertEquals(Phase.RUNNING, engine.phase)
    }

    @Test fun `leaving during the countdown stays paused`() {
        startAs("goat")
        passTime(500)
        activity.onBackPressedDispatcher.onBackPressed()
        view(R.id.resume).performClick()
        controller.pause()
        controller.resume()
        passTime(3000)
        assertEquals(Phase.PAUSED, engine.phase)
        assertTrue(view(R.id.pause_panel).isVisible)
    }

    @Test fun `sound choice is remembered`() {
        view(R.id.sound).performClick()
        val again = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(again.getString(R.string.sound_off), again.findViewById<View>(R.id.sound).contentDescription)
    }

    private val Player.song get() = currentMediaItem?.localConfiguration?.uri?.lastPathSegment?.removeSuffix(".mp3")
    private val Player.repeats get() = repeatMode == Player.REPEAT_MODE_ONE

    /** The song that should be coming out of the speaker, or null for silence. */
    private val playing: String?
        get() = listOf(activity.music.main, activity.music.interlude).filter { it.playWhenReady }
            .also { assertTrue("never two songs at once", it.size < 2) }.singleOrNull()?.song

    private fun crash() {
        while (engine.phase == Phase.RUNNING) passTime(16)
    }

    @Test fun `each screen has its own song`() {
        val main = activity.music.main
        assertEquals("menu-a", playing)
        assertTrue(main.repeats)
        view(R.id.about_open).performClick()
        assertEquals("about-a", playing)
        view(R.id.about_close).performClick()
        assertEquals("menu-a", playing)
        view(R.id.about_open).performClick()
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("the back button works too", "menu-a", playing)

        startAs("goat")
        val runs = mutableListOf(playing)
        repeat(3) {
            assertTrue(main.repeats)
            crash()
            assertEquals("crash-a", playing)
            assertFalse("the crash song plays once", main.repeats)
            passTime(600)
            view(R.id.retry).performClick()
            runs += playing
        }
        assertEquals("every song gets a turn", setOf("run-a", "run-b", "run-c"), runs.take(3).toSet())
        assertEquals("then they start over", runs[0], runs[3])

        activity.onBackPressedDispatcher.onBackPressed()
        view(R.id.pause_menu).performClick()
        assertEquals("menu-a", playing)
    }

    @Test fun `a pause has its own song, then the run's song carries on`() {
        startAs("goat")
        passTime(500)
        val run = playing
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("pause-a", playing)
        assertEquals("the run's song waits", run, activity.music.main.song)
        view(R.id.sound).performClick()
        assertEquals(null, playing)
        view(R.id.sound).performClick()
        assertEquals("pause-a", playing)

        view(R.id.resume).performClick()
        passTime(1000)
        assertEquals("silent during the countdown", null, playing)
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals("paused again", "pause-a", playing)
        view(R.id.resume).performClick()
        passTime(1600)
        assertEquals(Phase.RUNNING, engine.phase)
        assertEquals(run, playing)
    }

    @Test fun `music stops when leaving the app`() {
        controller.pause()
        assertEquals(null, playing)
        controller.resume()
        assertEquals("menu-a", playing)

        startAs("goat")
        passTime(500)
        controller.pause()
        assertEquals(null, playing)
        controller.resume()
        assertEquals("the run is paused after coming back", "pause-a", playing)
    }

    @Test fun `the sound button silences the music everywhere`() {
        view(R.id.sound).performClick()
        assertEquals(null, playing)
        view(R.id.about_open).performClick()
        assertEquals(null, playing)
        view(R.id.about_close).performClick()
        startAs("goat")
        assertEquals(null, playing)
        crash()
        assertEquals(null, playing)
        view(R.id.sound).performClick()
        assertEquals("crash-a", playing)
    }

    @Test fun `works without any songs`() {
        MainActivity.songs = { emptyList() }
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        startAs("goat")
        crash()
        assertEquals(null, activity.music.main.song)
        assertTrue(view(R.id.game_over_panel).isVisible)
    }

    @Test fun `back button pauses, then goes to the menu`() {
        startAs("goat")
        passTime(500)
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals(Phase.PAUSED, engine.phase)
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(view(R.id.menu).isVisible)
        assertFalse(activity.isFinishing)
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test fun `keyboard works`() {
        startAs("goat")
        passTime(1300)
        activity.onKeyDown(KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE))
        passTime(50)
        assertFalse(engine.grounded)
        activity.onKeyDown(KeyEvent.KEYCODE_P, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_P))
        assertEquals(Phase.PAUSED, engine.phase)
    }

    @Test fun `high score and name are remembered`() {
        startAs("goat")
        // A simple bot: jump just before each block, stop after five points.
        while (engine.phase == Phase.RUNNING) {
            val next = engine.obstacles.firstOrNull { it.x + it.w > engine.playerX - 25 }
            if (engine.score < 5 && next != null && (next.x + next.w / 2 - engine.playerX) / engine.speed < 0.4f) tap()
            passTime(16)
        }
        assertEquals(5, engine.score)
        assertTrue(view(R.id.new_record).isVisible)
        assertEquals("a new high score has its own song", "record-a", playing)
        assertFalse(activity.music.main.repeats)
        screenshot("crash")
        passTime(600)
        screenshot("new_record")

        val again = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals("GOAT", again.findViewById<EditText>(R.id.name).text.toString())
        assertEquals("BEST: 5", again.findViewById<TextView>(R.id.top_score).text.toString())
    }

    @Test fun `about screen`() {
        view(R.id.about_open).performClick()
        screenshot("about")
        view(R.id.about_close).performClick()
        assertFalse(view(R.id.about).isVisible)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `fits a small phone`() {
        screenshot("menu_small")
        startAs("goat")
        passTime(1500)
        screenshot("playing_small")
        while (engine.phase == Phase.RUNNING) passTime(16)
        passTime(600)
        screenshot("game_over_small")
        val headline = view(R.id.game_over_headline) as TextView
        assertTrue(headline.layout.getLineWidth(0) <= headline.width)
    }

    @Test fun `leaderboard fills in when online`() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody(
                """{"A":{"name":"BILLY GOAT","score":41},"B":{"name":"NANNY","score":57},"C":{"name":"KID","score":12},
                    "GOAT":{"name":"GOAT","score":9},"E":{"name":"WWWWWWWWWWWW","score":3}}""",
            )
        }
        MainActivity.leaderboard = Leaderboard("http://127.0.0.1:${server.port}")
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val rows = view(R.id.menu).findViewById<LinearLayout>(R.id.leaderboard_rows)
        repeat(100) {
            if (rows.childCount < 2) Thread.sleep(20)
            passTime(16)
        }
        assertEquals("NANNY", rows.getChildAt(0).findViewById<TextView>(R.id.row_name).text.toString())
        assertEquals("1", rows.getChildAt(0).findViewById<TextView>(R.id.row_rank).text.toString())
        assertEquals("41", rows.getChildAt(1).findViewById<TextView>(R.id.row_score).text.toString())
        screenshot("menu_online")

        startAs("goat")
        while (engine.phase == Phase.RUNNING) passTime(16)
        repeat(100) {
            if (!ownRow().isActivated) Thread.sleep(20)
            passTime(16)
        }
        assertTrue("own row is highlighted", ownRow().isActivated)
        screenshot("game_over_online")
        server.shutdown()
    }

    private fun ownRow() = view(R.id.game_over_panel).findViewById<LinearLayout>(R.id.leaderboard_rows).getChildAt(3)

    @Test @Config(qualifiers = "w800dp-h1280dp-port-mdpi")
    fun `fits an upright tablet`() {
        screenshot("menu_tablet")
        startAs("goat")
        passTime(1500)
        screenshot("playing_tablet")
    }

    /** Android 16 lets people turn tablets sideways even if an app asks to stay upright. */
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun `fits a sideways tablet`() {
        screenshot("menu_tablet_side")
        startAs("goat")
        passTime(1500)
        screenshot("playing_tablet_side")
        while (engine.phase == Phase.RUNNING) passTime(16)
        passTime(600)
        screenshot("game_over_tablet_side")
    }
}
