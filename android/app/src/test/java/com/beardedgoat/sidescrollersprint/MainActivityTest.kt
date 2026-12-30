package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.test.platform.app.InstrumentationRegistry
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Plays the real app on a simulated phone. Saves pictures to app/build/screenshots. */

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xhdpi")
class MainActivityTest : AppTest() {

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
        assertEquals("every song gets a turn", setOf("act1-a", "act1-b", "act1-c"), runs.take(3).toSet())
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
        activity.onKeyUp(KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE))
        activity.onKeyDown(KeyEvent.KEYCODE_P, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_P))
        assertEquals(Phase.PAUSED, engine.phase)
    }

    /** Every key goes the way it does on a real phone, to the button that has the focus first. */
    private fun press(key: Int) = listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).map { activity.dispatchKeyEvent(KeyEvent(it, key)) }.first()

    @Test fun `a controller can use every button of the crash screen`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        startAs("goat")
        crash()
        assertTrue("ready for one more ride", view(R.id.retry).isFocused)
        passTime(600)
        view(R.id.game_over_menu).requestFocus()
        assertFalse("up moves to another button", press(KeyEvent.KEYCODE_DPAD_UP))
        assertFalse("Android makes a click of it", press(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(Phase.GAME_OVER, engine.phase)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        passTime(16)
        assertTrue(view(R.id.menu).isVisible)

        startAs("goat")
        crash()
        passTime(600)
        press(KeyEvent.KEYCODE_SPACE)
        passTime(16)
        assertEquals("one more ride", Phase.RUNNING, engine.phase)
        assertTrue("a key for the goat is for nobody else", press(KeyEvent.KEYCODE_DPAD_DOWN))
    }

    /** Keys and screen readers go to every button that is shown, also to those behind something else. */
    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `only the buttons of the screen in front can be reached`() {
        val menu = listOf(R.id.name, R.id.start, R.id.wardrobe_open, R.id.about_open)
        val screens = mapOf(R.id.wardrobe_open to R.id.wardrobe_close, R.id.about_open to R.id.about_close)
        for ((open, close) in screens) {
            view(open).performClick()
            passTime(32)
            for (id in menu) assertFalse(view(id).isShown)
            assertTrue(view(close).isShown && view(R.id.sound).isShown)
            val panel = view(close).parent as View
            assertTrue("the sound button is next to the panel, not on it", panel.top >= view(R.id.sound).bottom)
            assertTrue("all of the panel is on the screen", panel.bottom < (panel.parent as View).height)
            assertEquals("the sound button is in front", view(R.id.hud), (view(R.id.root) as ViewGroup).children.last())
            assertFalse(game.isFocusable)
            view(close).performClick()
            for (id in menu) assertTrue(view(id).isShown)
            view(open).performClick()
            game.startRun() // however that would happen
            activity.onBackPressedDispatcher.onBackPressed()
        }
        activity.onBackPressedDispatcher.onBackPressed()
        startAs("goat")
        assertTrue(game.isFocused)
        for (id in listOf(R.id.wardrobe, R.id.about, R.id.menu)) assertFalse(view(id).isShown)
    }

    @Test @Config(qualifiers = "w673dp-h841dp-port-xhdpi")
    fun `folding and unfolding the phone keeps everything on the screen`() {
        fun fold(width: Int, height: Int) {
            activity.window.decorView.run {
                measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                layout(0, 0, width, height)
                viewTreeObserver.dispatchOnPreDraw() // as before every frame on a phone
            }
        }
        fun check(name: String, vararg buttons: Int) {
            for ((width, height) in listOf(1346 to 1682, 748 to 1682, 1346 to 1682)) {
                fold(width, height)
                for (id in buttons) {
                    val left = IntArray(2).also(view(id)::getLocationInWindow)[0]
                    assertTrue("$name, $width wide: from $left, ${view(id).width} wide", left >= 0 && left + view(id).width <= width && view(id).width in 250..880)
                    assertTrue("$name: in the middle", id == R.id.game_over_menu || abs(left + view(id).width / 2 - width / 2) < 3)
                }
                if (width == 748) save(picture(), "folded_$name")
            }
        }
        check("menu", R.id.start, R.id.wardrobe_open)
        view(R.id.wardrobe_open).performClick()
        check("costumes", R.id.wardrobe_close)
        view(R.id.wardrobe_close).performClick()
        view(R.id.about_open).performClick()
        check("about", R.id.about_close)
        view(R.id.about_close).performClick()
        startAs("goat")
        crash()
        passTime(600)
        check("game_over", R.id.retry, R.id.game_over_menu)
    }

    @Test fun `nothing hides under Android's bars or the camera when sharing the screen`() {
        activity.window.decorView.dispatchApplyWindowInsets(
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 60, 0, 96))
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(80, 0, 0, 0))
                .build().toWindowInsets(),
        )
        assertEquals(listOf(80, 60, 96), view(R.id.hud).run { listOf(paddingLeft, paddingTop, paddingBottom) })
        assertEquals(Insets.of(80, 60, 0, 96), game.insets)
        startAs("goat")
        passTime(1500)
        screenshot("playing_shared_screen")
    }

    @Test fun `high score and name are remembered`() {
        startAs("goat")
        play { engine.score >= 5 }
        val score = engine.score
        crash()
        assertEquals(score, engine.score)
        assertTrue(view(R.id.new_record).isVisible)
        assertEquals("a new high score has its own song", "act6_record-a", playing)
        assertFalse(activity.music.main.repeats)
        screenshot("crash")
        passTime(600)
        screenshot("new_record")

        val again = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals("GOAT", again.findViewById<EditText>(R.id.name).text.toString())
        assertEquals("BEST: $score", again.findViewById<TextView>(R.id.top_score).text.toString())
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
        view(R.id.wardrobe_open).performClick()
        screenshot("costumes_small")
        assertTrue("the close button is on screen", view(R.id.wardrobe_close).let { it.height > 60 && IntArray(2).also(it::getLocationOnScreen)[1] + it.height < 1280 })
        view(R.id.wardrobe_close).performClick()
        startAs("goat")
        passTime(1500)
        screenshot("playing_small")
        while (engine.phase == Phase.RUNNING) passTime(16)
        passTime(600)
        screenshot("game_over_small")
        val headline = view(R.id.game_over_headline) as TextView
        assertTrue(headline.layout.getLineWidth(0) <= headline.width)
    }

    /** What the crash screen says about the leaderboard, or null for nothing. */
    private val note get() = (view(R.id.board_note) as TextView).takeIf { it.isVisible }?.text?.toString()

    @Test fun `a score made offline is sent later`() {
        val sent = mutableListOf<String>()
        var online = false
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (!online) return MockResponse().setResponseCode(503)
                if (request.method == "PUT") sent += request.path + request.body.readUtf8()
                return MockResponse().setBody(if ("token" in request.path!!) """{"user_id":"me","id_token":"pass","refresh_token":"key","expires_in":"3600"}""" else "null")
            }
        }
        useLeaderboard("http://127.0.0.1:${server.port}")
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        startAs("mr. goat")
        assertEquals("the same as on the leaderboard", "MR GOAT", game.playerName)
        play { engine.score >= 2 }
        crash()
        await("the message") { note == activity.getString(R.string.score_waiting) }
        passTime(600)
        screenshot("score_waiting")
        val score = engine.score

        online = true
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get() // opened again later
        await("the score to be sent") { sent.isNotEmpty() }
        assertTrue(sent.single().startsWith("/carnival/MR%20GOAT.json?auth=pass") && sent.single().contains(""""score":$score,"""))
        server.shutdown()
    }

    @Test fun `a score that the board refuses is not blamed on the connection`() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = when {
                request.method == "PUT" -> MockResponse().setResponseCode(401)
                "token" in request.path!! -> MockResponse().setBody("""{"user_id":"me","id_token":"pass","refresh_token":"key","expires_in":"3600"}""")
                else -> MockResponse().setBody("null")
            }
        }
        useLeaderboard("http://127.0.0.1:${server.port}")
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        startAs("goat")
        play { engine.score >= 1 }
        crash()
        await("the message") { note == activity.getString(R.string.score_refused) }
        server.shutdown()
    }

    @Test fun `without a stage name nothing is sent`() {
        startAs(" ")
        play { engine.score >= 1 }
        crash()
        await("the message") { note == activity.getString(R.string.no_name) }
        assertFalse(RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).contains("unsentScores"))
    }

    @Test fun `a tap meant as a jump does not leave the crash screen`() {
        for (button in listOf(R.id.game_over_menu, R.id.share, R.id.retry)) {
            game.startRun()
            crash()
            passTime(64)
            view(button).performClick()
            passTime(64)
            assertEquals(Phase.GAME_OVER, engine.phase)
            assertNull(shadowOf(activity).nextStartedActivity)
        }
        passTime(600)
        view(R.id.game_over_menu).performClick()
        assertTrue(view(R.id.menu).isVisible)
    }

    @Test fun `pulling down the notifications pauses the run`() {
        startAs("goat")
        passTime(300)
        activity.onWindowFocusChanged(false)
        assertEquals(Phase.PAUSED, engine.phase)
        activity.onWindowFocusChanged(true)
        passTime(300)
        assertEquals("until the player is ready", Phase.PAUSED, engine.phase)
        assertTrue(view(R.id.pause_panel).isVisible)
    }

    /** Every word on the screens, for people who set their phone to large letters. */
    @Test @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `large letters fit on a small phone`() {
        RuntimeEnvironment.setFontScale(2f)
        RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("tickets", 1234).putInt("highScore", 1234).commit()
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun check(name: String, close: Int?) {
            screenshot("large_$name")
            fun words(view: View): List<TextView> = when {
                !view.isShown -> emptyList()
                view is TextView -> listOf(view)
                view is ViewGroup -> view.children.flatMap(::words).toList()
                else -> emptyList()
            }
            for (text in words(view(R.id.root))) {
                val shown = text.layout
                val last = shown.lineCount - 1
                assertEquals("$name: all of \"${text.text}\"", text.text.length, shown.getLineEnd(last))
                assertTrue("$name: \"${text.text}\" is too wide", (0..last).all { shown.getLineMax(it) <= shown.width + 1 })
                if (text.text.length < 20 && text.id != R.id.name) assertEquals("$name: \"${text.text}\" on one line", 0, last)
            }
            if (close != null) {
                val bottom = IntArray(2).also(view(close)::getLocationOnScreen)[1] + view(close).height
                assertTrue("$name can be closed", view(close).height > 60 && bottom <= 1280)
                view(close).performClick()
            }
        }
        check("menu", null)
        view(R.id.wardrobe_open).performClick()
        check("costumes", R.id.wardrobe_close)
        view(R.id.about_open).performClick()
        check("about", R.id.about_close)
        startAs("goat")
        game.startRun(Act.BIG_TOP)
        crash()
        passTime(600)
        check("game_over", null)
    }

    private var owner = "me"

    @Test fun `leaderboard fills in when online`() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody(
                if ("token" in request.path!!) """{"user_id":"me","id_token":"pass","refresh_token":"key","expires_in":"3600"}"""
                else if ("/GOAT" in request.path!!) """{"name":"GOAT","score":9,"uid":"$owner"}"""
                else """{"A":{"name":"BILLY GOAT","score":41},"B":{"name":"NANNY","score":57},"C":{"name":"KID","score":12},
                    "GOAT":{"name":"GOAT","score":9},"E":{"name":"WWWWWWWWWWWW","score":3}}""",
            )
        }
        useLeaderboard("http://127.0.0.1:${server.port}")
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
        await("own row to be highlighted") { ownRow().isActivated }
        assertFalse(view(R.id.board_note).isVisible)
        screenshot("game_over_online")

        // The same again, but now the name is somebody else's.
        owner = "somebody else"
        passTime(600)
        view(R.id.retry).performClick()
        play { engine.score >= 1 }
        crash()
        await("the message about the name") { note == activity.getString(R.string.name_taken) }
        assertFalse("somebody else's row", ownRow().isActivated)
        passTime(600)
        screenshot("name_taken")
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
