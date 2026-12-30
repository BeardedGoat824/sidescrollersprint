package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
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
import java.util.concurrent.ExecutorService


@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xhdpi")
/** The acts, tickets, costumes and sharing. Apart from the other tests so that both can run at once. */
class ShowTest : AppTest() {

    @Test fun `every act has its own scenery and song`() {
        startAs("goat")
        for (act in Act.entries) {
            game.startRun(act)
            passTime(400)
            screenshot("act${act.ordinal + 1}_title")
            var shots = 0
            // A picture whenever something new is near the goat.
            val seen = mutableSetOf<Kind>()
            play {
                val near = engine.obstacles.find { !it.passed && it.middle - engine.playerX in 0f..60f }
                if (near != null && (near.kind != Kind.JACK || near.popped == 1f) && seen.add(near.kind)) screenshot("act${act.ordinal + 1}_${near.kind.name.lowercase()}").also { shots++ }
                engine.score >= act.from + 12
            }
            assertEquals("still going in $act", Phase.RUNNING, engine.phase)
            assertTrue("$act has $shots pictures", shots > 0)
        }
    }

    @Test fun `the curtain falls between two acts and the song changes behind it`() {
        startAs("goat")
        val songs = mutableListOf(playing!!)
        val changed = mutableListOf<Act>()
        val listener = game.onAct
        game.onAct = {
            changed += it
            listener(it)
        }
        for (act in listOf(Act.MIRRORS, Act.STRONGMAN, Act.BIG_TOP)) {
            game.startRun(act)
            changed.clear()
            play { changed.isNotEmpty() }
            assertEquals(listOf(act.next), changed)
            if (act == Act.STRONGMAN) assertTrue("a prize for the strongman", engine.tickets >= GameEngine.STRONGMAN_PRIZE)
            play { engine.obstacles.isNotEmpty() }
            songs += playing!!
            if (act == Act.STRONGMAN) screenshot("curtain_open")
        }
        assertEquals("no song for the big top here, so the strongman's carries on", listOf("act3-a", "act4-a", "act6_record-a"), songs.drop(1))
    }

    @Test fun `pausing while a song fades out stays paused`() {
        startAs("goat")
        activity.music.playAct(Act.MIRRORS)
        passTime(100)
        activity.onBackPressedDispatcher.onBackPressed()
        passTime(1000)
        assertEquals("pause-a", playing)
        assertEquals("act2-a", activity.music.main.song)
        assertEquals(1f, activity.music.main.volume)
    }

    private fun give(tickets: Int) {
        RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("tickets", tickets).commit()
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        passTime(32)
    }

    private fun text(id: Int) = (view(id) as TextView).text.toString()
    private fun costumeButton(costume: Costume) = view(R.id.costumes).findViewWithTag<View>(costume).findViewById<TextView>(R.id.costume_button)

    @Test fun `costumes cost tickets, once`() {
        give(100)
        assertEquals("100 TICKETS", text(R.id.menu_tickets))
        view(R.id.wardrobe_open).performClick()
        assertEquals("WEARING", costumeButton(Costume.RINGLEADER).text)
        assertEquals("BUY", costumeButton(Costume.JESTER).text)
        assertEquals("200 MORE", costumeButton(Costume.KING).text)
        assertFalse(costumeButton(Costume.KING).isEnabled)
        screenshot("costumes")
        costumeButton(Costume.JESTER).performClick()
        assertEquals("60 TICKETS", text(R.id.wardrobe_tickets))
        assertEquals("WEARING", costumeButton(Costume.JESTER).text)
        costumeButton(Costume.RINGLEADER).performClick()
        assertEquals("WEAR", costumeButton(Costume.JESTER).text)
        costumeButton(Costume.JESTER).performClick()
        assertEquals("already paid for", "60 TICKETS", text(R.id.wardrobe_tickets))
        activity.onBackPressedDispatcher.onBackPressed()
        assertFalse(view(R.id.wardrobe).isVisible)
        assertFalse(activity.isFinishing)
        screenshot("menu_jester")

        startAs("goat")
        Thread.sleep(1000) // it changes in the background
        passTime(1500)
        screenshot("playing_jester")
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals("remembered", Costume.JESTER, game.costume)
        assertEquals("60 TICKETS", text(R.id.menu_tickets))
    }

    @Test fun `tickets are kept after a crash, after quitting and after leaving the app`() {
        fun saved() = RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).getInt("tickets", 0)
        startAs("goat")
        play { engine.tickets >= 2 }
        val first = engine.tickets
        controller.pause()
        assertEquals("before Android can close the app", first, saved())
        controller.resume()
        view(R.id.pause_menu).performClick()
        assertEquals("not twice", first, saved())
        assertEquals(activity.resources.getQuantityString(R.plurals.tickets, first, first), text(R.id.menu_tickets))

        startAs("goat")
        play { engine.tickets >= 1 }
        crash()
        assertEquals(first + engine.tickets, saved())
    }

    @Test fun `sharing sends a picture of the score`() {
        startAs("goat")
        play { engine.score >= 4 }
        crash()
        passTime(600)
        // A slow connection must not hold it up, nor a second tap open it twice.
        val network = MainActivity::class.java.getDeclaredField("network").run {
            isAccessible = true
            get(activity) as ExecutorService
        }
        network.execute { Thread.sleep(20_000) }
        repeat(2) { view(R.id.share).performClick() }
        var chooser: Intent? = null
        await("the share screen") { shadowOf(activity).nextStartedActivity.also { chooser = it } != null }
        repeat(20) {
            Thread.sleep(20)
            passTime(16)
        }
        assertNull("only one", shadowOf(activity).nextStartedActivity)
        network.shutdownNow()
        val send = chooser!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("image/png", send.type)
        assertTrue(send.getStringExtra(Intent.EXTRA_TEXT)!!.contains("I scored ${engine.score} "))
        val picture = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("com.beardedgoat.sidescrollersprint.share", picture.authority)
        val sent = activity.contentResolver.openInputStream(picture)!!.use { BitmapFactory.decodeStream(it) }
        assertEquals(1080, sent.width)
        for ((act, costume) in Act.entries.zip(Costume.entries)) {
            save(ShareCard(act.from + 7, act, costume, "BILLY GOAT").paint(activity), "share_${act.ordinal + 1}")
        }
        save(ShareCard(7, Act.MIDWAY, Costume.JESTER, null).paint(activity), "share_no_name")
    }

    @Test fun `holding the screen jumps higher than tapping it`() {
        fun height(play: () -> Unit): Float {
            game.startRun()
            passTime(1000)
            val ground = engine.playerY
            var top = ground
            play()
            repeat(35) {
                passTime(16)
                top = minOf(top, engine.playerY)
            }
            touch(MotionEvent.ACTION_UP)
            return ground - top
        }
        startAs("goat")
        val hop = height { tap() }
        val jump = height { touch(MotionEvent.ACTION_DOWN) }
        assertTrue("hop $hop, jump $jump", hop in 65f..90f && jump > 115f)
    }

    /** Touches with several thumbs: each one's number, and how far to the right it is. */
    private fun thumbs(action: Int, vararg at: Pair<Int, Float>) {
        val now = SystemClock.uptimeMillis()
        val ids = at.map { (id, _) -> MotionEvent.PointerProperties().apply { this.id = id } }.toTypedArray()
        val places = at.map { (_, x) -> MotionEvent.PointerCoords().apply { this.x = game.width * x; y = game.height * 0.88f } }.toTypedArray()
        game.dispatchTouchEvent(MotionEvent.obtain(now, now, action, at.size, ids, places, 0, 0, 1f, 1f, 0, 0, 0, 0))
    }

    private val secondDown = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
    private val secondUp = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    private fun passEmptyTrack(ms: Int) = repeat(ms / 16) {
        engine.obstacles.clear()
        passTime(16)
    }

    /** How high the goat gets in the next 0.6 seconds. */
    private fun height(): Float {
        var top = engine.playerY
        repeat(38) {
            passEmptyTrack(16)
            top = minOf(top, engine.playerY)
        }
        return engine.floorY - GameEngine.PLAYER_RADIUS - top
    }

    @Test fun `a second finger that brushes the screen does not cut a jump short`() {
        startAs("goat")
        passEmptyTrack(1000)
        val thumb = 0 to 0.75f
        val other = 1 to 0.9f
        thumbs(MotionEvent.ACTION_DOWN, thumb)
        passEmptyTrack(32)
        thumbs(secondDown, thumb, other)
        passEmptyTrack(32)
        thumbs(secondUp, thumb, other)
        height().let { assertTrue("a full jump, but it was $it", it > 115) }
        thumbs(MotionEvent.ACTION_UP, thumb)
    }

    @Test fun `a finger that rests on the screen does not turn hops into jumps`() {
        startAs("goat")
        passEmptyTrack(1000)
        val resting = 0 to 0.9f
        val thumb = 1 to 0.7f
        thumbs(MotionEvent.ACTION_DOWN, resting)
        passEmptyTrack(1200)
        assertTrue(engine.grounded)
        thumbs(secondDown, resting, thumb)
        passEmptyTrack(32)
        thumbs(secondUp, resting, thumb)
        height().let { assertTrue("a hop, but it was $it", it in 65f..90f) }
        // Even if Android never says that the resting finger is gone.
        passEmptyTrack(500)
        thumbs(MotionEvent.ACTION_DOWN, resting)
        passEmptyTrack(32)
        thumbs(MotionEvent.ACTION_UP, resting)
        height().let { assertTrue("a hop, but it was $it", it in 65f..90f) }
    }

    @Test fun `a thumb that waits on jump during the countdown jumps`() {
        startAs("goat")
        passEmptyTrack(1000)
        activity.onBackPressedDispatcher.onBackPressed()
        view(R.id.resume).performClick()
        passTime(500)
        touch(MotionEvent.ACTION_DOWN)
        passTime(1100)
        assertEquals(Phase.RUNNING, engine.phase)
        assertFalse(engine.grounded)
        touch(MotionEvent.ACTION_UP)
    }

    @Test fun `the first hint goes away with any jump`() {
        fun hint() = GameView::class.java.getDeclaredMethod("hint").run {
            isAccessible = true
            invoke(game)
        }
        startAs("goat")
        while (engine.floorY - GameEngine.PLAYER_RADIUS - engine.playerY > 20) passTime(16)
        tap() // a moment before it lands
        assertFalse(engine.grounded)
        passTime(1000)
        assertNull(hint())
        game.startRun()
        passEmptyTrack(1200)
        assertEquals(activity.getString(R.string.hint_hop), hint())
    }

    @Test fun `one button slides, the other jumps, and two thumbs can use both`() {
        startAs("goat")
        passEmptyTrack(1000)
        val slide = 0 to 0.25f
        val jump = 1 to 0.75f
        thumbs(MotionEvent.ACTION_DOWN, slide)
        passEmptyTrack(100)
        assertTrue("slides", engine.sliding)
        thumbs(secondDown, slide, jump)
        passEmptyTrack(32)
        assertFalse("the other thumb jumps", engine.sliding || engine.grounded)
        thumbs(secondUp, slide, jump)
        passEmptyTrack(700)
        assertTrue("slides on, because that thumb never let go", engine.grounded && engine.sliding)
        thumbs(MotionEvent.ACTION_UP, slide)
        passEmptyTrack(600)
        assertFalse("and then gets up", engine.sliding)
        assertEquals(Phase.RUNNING, engine.phase)
    }

    @Test fun `a thumb that stays on slide during a pause still slides after it`() {
        startAs("goat")
        passTime(1000)
        touchSlide(MotionEvent.ACTION_DOWN)
        passTime(100)
        engine.pause()
        passTime(500)
        game.resumeRun()
        passTime(700)
        assertTrue(engine.phase == Phase.RUNNING && engine.sliding)
        touchSlide(MotionEvent.ACTION_UP)
        passTime(32)
        assertFalse(engine.sliding)
    }

    @Test fun `the down key slides`() {
        startAs("goat")
        passTime(1000)
        activity.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        passTime(700)
        assertTrue("for as long as it is down", engine.sliding)
        activity.onKeyUp(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN))
        passTime(32)
        assertFalse(engine.sliding)
    }
}
