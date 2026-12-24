package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.media.SoundPool
import android.net.Uri
import android.util.Log
import android.view.View
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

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

    /** A one-second tone from the test's own files; the real songs aren't on GitHub. */
    private fun tone(): Uri {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.cacheDir, "run-tone.mp3")
        instrumentation.context.assets.open(file.name).use { from -> file.outputStream().use { from.copyTo(it) } }
        return file.toUri()
    }

    @Test fun musicPlaysAndRepeats() {
        val tone = tone()
        val repeats = CountDownLatch(3)
        lateinit var music: Music
        onMain {
            music = Music(InstrumentationRegistry.getInstrumentation().targetContext, listOf(tone))
            music.player.addListener(object : Player.Listener {
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) repeats.countDown()
                }
            })
            music.playRun()
        }
        val repeated = repeats.await(30, TimeUnit.SECONDS)
        onMain { music.release() }
        assertTrue("the song started over three times", repeated)
    }

    /**
     * Plays a smooth 440 Hz tone three times in a row and looks at the sound that comes out. It
     * must have the exact length and stay just as smooth where one copy meets the next.
     */
    @OptIn(UnstableApi::class)
    @Test fun songsJoinWithoutAGap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tone = MediaItem.fromUri(tone())
        val heard = ByteArrayOutputStream()
        val recorder = TeeAudioProcessor(object : TeeAudioProcessor.AudioBufferSink {
            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) = Unit
            override fun handleBuffer(buffer: ByteBuffer) {
                heard.write(ByteArray(buffer.remaining()).also(buffer::get))
            }
        })
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean) =
                DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(recorder)).build()
        }
        val ended = CountDownLatch(1)
        lateinit var player: ExoPlayer
        onMain {
            player = ExoPlayer.Builder(context, renderers).build()
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) ended.countDown()
                }
            })
            player.setMediaItems(listOf(tone, tone, tone))
            player.prepare()
            player.play()
        }
        val finished = ended.await(30, TimeUnit.SECONDS)
        onMain { player.release() }
        assertTrue("played to the end", finished)

        val samples = ByteBuffer.wrap(heard.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
            .let { sound -> IntArray(sound.remaining()) { sound[it].toInt() } }
        // Any two samples of a steady tone predict the next. One sample too few at a join misses by
        // about 330, a gap by thousands; a clean join by under 100.
        val step = 2 * cos(2 * PI * 440 / 48_000)
        val worst = (2 until samples.size).maxBy { abs(samples[it] - step * samples[it - 1] + samples[it - 2]) }
        val miss = abs(samples[worst] - step * samples[worst - 1] + samples[worst - 2])
        val result = "${samples.size} samples, least smooth at $worst (off by ${miss.toInt()})"
        Log.i("SongJoin", result)
        assertEquals(result, 3 * 48_000, samples.size)
        assertTrue(result, miss < 200)
    }

    @Test fun soundFileLoads() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pool = SoundPool.Builder().build()
        val loaded = CountDownLatch(1)
        pool.setOnLoadCompleteListener { _, _, status -> if (status == 0) loaded.countDown() }
        pool.load(context, R.raw.gameover, 1)
        assertTrue(loaded.await(10, TimeUnit.SECONDS))
        pool.release()
    }
}
