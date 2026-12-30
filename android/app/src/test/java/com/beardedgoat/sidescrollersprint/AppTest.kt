package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import androidx.core.net.toUri
import androidx.media3.common.Player
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration


/** Starts the real app on a simulated phone, and helps to play it. Saves pictures to app/build/screenshots. */
abstract class AppTest {

    protected lateinit var activity: MainActivity
    protected val controller by lazy { Robolectric.buildActivity(MainActivity::class.java) }
    protected val game get() = activity.findViewById<GameView>(R.id.game)
    protected val engine get() = game.engine

    @Before fun launch() {
        // Refresh the simulated screen at 60 Hz, in step with the test's own clock.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        // Nothing listens here, so the tests never touch the real leaderboard.
        useLeaderboard("http://127.0.0.1:9")
        // Pretend songs: a simulated phone can't play them, but the app still picks and starts them.
        MainActivity.songs = { listOf("menu-a", "act1-a", "act1-b", "act1-c", "act2-a", "act3-a", "act4-a", "act6_record-a", "crash-a", "pause-a", "about-a").map { "file:///none/$it.mp3".toUri() } }
        RuntimeEnvironment.getApplication().getSharedPreferences("game", Context.MODE_PRIVATE).edit().clear().commit()
        activity = controller.setup().get()
        passTime(32)
    }

    protected fun view(id: Int): View = activity.findViewById(id)

    /** Moves time along one screen refresh at a time; a single long jump would draw only one frame. */
    protected fun passTime(ms: Long) = repeat((ms / 16).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
    }

    protected fun useLeaderboard(address: String) {
        MainActivity.leaderboards = { Leaderboard(Account({ "key" }, {}, "$address/signUp", "$address/token"), address) }
    }

    protected fun touch(action: Int, x: Float = 400f, y: Float = 900f) {
        val now = SystemClock.uptimeMillis()
        game.dispatchTouchEvent(MotionEvent.obtain(now, now, action, x, y, 0))
    }

    protected fun touchSlide(action: Int) = touch(action, game.width * 0.25f, game.height * 0.88f)

    protected fun tap() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP)
    }

    /** Plays by touching the screen until [enough]. */
    protected fun play(enough: () -> Boolean) {
        val bot = Bot(engine, press = {
            touch(MotionEvent.ACTION_UP)
            touch(MotionEvent.ACTION_DOWN)
        }, letGo = { touch(MotionEvent.ACTION_UP) }, slide = {
            touch(MotionEvent.ACTION_UP)
            touchSlide(MotionEvent.ACTION_DOWN)
            touchSlide(MotionEvent.ACTION_UP)
        })
        while (engine.phase == Phase.RUNNING && !enough()) {
            bot.play()
            passTime(16)
        }
        touch(MotionEvent.ACTION_UP)
    }

    /** Waits for background work, such as an answer from the leaderboard. */
    protected fun await(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
            passTime(16)
        }
        throw AssertionError("still waiting for $what")
    }

    protected fun screenshot(name: String) {
        passTime(32) // let the latest changes be laid out
        save(picture(), name)
    }

    protected fun picture(): Bitmap = view(R.id.root).let { root ->
        Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }

    protected fun save(picture: Bitmap, name: String) {
        File("build/screenshots").apply { mkdirs() }.resolve("$name.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    protected fun startAs(name: String) {
        activity.findViewById<EditText>(R.id.name).setText(name)
        view(R.id.start).performClick()
    }

    protected val Player.song get() = currentMediaItem?.localConfiguration?.uri?.lastPathSegment?.removeSuffix(".mp3")
    protected val Player.repeats get() = repeatMode == Player.REPEAT_MODE_ONE

    /** The song that should be coming out of the speaker, or null for silence. */
    protected val playing: String?
        get() = listOf(activity.music.main, activity.music.interlude).filter { it.playWhenReady }
            .also { assertTrue("never two songs at once", it.size < 2) }.singleOrNull()?.song

    protected fun crash() {
        while (engine.phase == Phase.RUNNING) passTime(16)
    }
}
