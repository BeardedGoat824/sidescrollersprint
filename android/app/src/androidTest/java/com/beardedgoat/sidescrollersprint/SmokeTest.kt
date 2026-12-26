package com.beardedgoat.sidescrollersprint

import android.content.Context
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
        val nowhere = "http://127.0.0.1:9" // stay off the real leaderboard
        MainActivity.leaderboards = { Leaderboard(Account({ null }, {}, nowhere, nowhere), nowhere) }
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

    /** All the pictures of all the acts must fit in a real phone's memory. */
    @Test fun showsEveryAct() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var game: GameView
            scenario.onActivity { game = it.findViewById(R.id.game) }
            for (act in Act.entries) {
                onMain { game.startRun(act) }
                waitFor("$act to start", game.engine) { game.engine.phase == Phase.RUNNING && game.engine.grounded }
            }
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
    private fun tone(name: String = "act1-tone.mp3"): Uri {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.cacheDir, name)
        instrumentation.context.assets.open("run-tone.mp3").use { from -> file.outputStream().use { from.copyTo(it) } }
        return file.toUri()
    }

    @Test fun musicPlaysAndRepeats() {
        val tone = tone()
        val repeats = CountDownLatch(3)
        lateinit var music: Music
        onMain {
            music = Music(InstrumentationRegistry.getInstrumentation().targetContext, listOf(tone))
            music.main.addListener(object : Player.Listener {
                override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) repeats.countDown()
                }
            })
            music.playAct(Act.MIDWAY)
        }
        val repeated = repeats.await(30, TimeUnit.SECONDS)
        onMain { music.release() }
        assertTrue("the song started over three times", repeated)
    }

    /** Between two acts the old song fades out and the next one starts, at full volume. */
    @Test fun songChangesWithTheAct() {
        lateinit var music: Music
        val songs = listOf(tone(), tone("act2-tone.mp3"))
        onMain {
            music = Music(InstrumentationRegistry.getInstrumentation().targetContext, songs)
            music.playAct(Act.MIDWAY)
            music.playAct(Act.MIRRORS)
        }
        var right = false
        for (attempt in 1..100) {
            onMain {
                val song = music.main.currentMediaItem?.localConfiguration?.uri?.lastPathSegment
                right = song == "act2-tone.mp3" && music.main.isPlaying && music.main.volume == 1f
            }
            if (right) break
            Thread.sleep(100)
        }
        onMain { music.release() }
        assertTrue("the second act's song plays", right)
    }

    /** The two players must not cut each other off: Android tells the last one that started to have the sound. */
    @Test fun pauseSongTakesTurnsWithTheRunSong() {
        val songs = listOf(tone(), tone("pause-tone.mp3"))
        lateinit var music: Music
        onMain { music = Music(InstrumentationRegistry.getInstrumentation().targetContext, songs) }
        fun expect(what: String, playing: Player, silent: Player) {
            repeat(2) { // still true a second later
                var right = false
                for (attempt in 1..100) {
                    onMain { right = playing.isPlaying && !silent.isPlaying }
                    if (right) break
                    Thread.sleep(100)
                }
                assertTrue(what, right)
                Thread.sleep(1000)
            }
            onMain { assertTrue("$what, and it stays that way", playing.isPlaying && !silent.isPlaying) }
        }
        onMain { music.playAct(Act.MIDWAY) }
        expect("run song", music.main, music.interlude)
        onMain { music.playPause() }
        expect("pause song", music.interlude, music.main)
        onMain { music.carryOn() }
        expect("run song again", music.main, music.interlude)
        onMain { music.release() }
    }

    /**
     * Plays a smooth one-second tone, made with tools/make-loop.py, four times in a row and looks
     * at the sound that comes out. It must stay just as smooth where one copy meets the next, and
     * every copy must last exactly one second.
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
            player.setMediaItems(List(4) { tone })
            player.prepare()
            player.play()
        }
        val finished = ended.await(30, TimeUnit.SECONDS)
        onMain { player.release() }
        assertTrue("played to the end", finished)

        // Stereo, so every second number is the left ear.
        val samples = ByteBuffer.wrap(heard.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
            .let { sound -> IntArray(sound.remaining() / 2) { sound[it * 2].toInt() } }
        assertTrue("${samples.size} samples", samples.size >= 4 * 48_000)
        // The player leaves a little extra after the very last copy, so stop at four seconds.
        val fourSeconds = samples.copyOf(4 * 48_000)

        // Any two samples of a steady tone predict the next. One sample too few at a join misses by
        // hundreds, a gap by thousands.
        val step = 2 * cos(2 * PI * 440 / 48_000)
        val misses = (2 until fourSeconds.size).map {
            abs(fourSeconds[it] - step * fourSeconds[it - 1] + fourSeconds[it - 2]).toInt()
        }
        val drift = (0 until 3 * 48_000).maxOf { abs(fourSeconds[it] - fourSeconds[it + 48_000]) }
        val result = "least smooth at sample ${misses.indexOf(misses.max()) + 2}, off by ${misses.max()}; " +
            "copies differ by up to $drift"
        Log.i("SongJoin", result)
        assertTrue(result, misses.max() < 100)
        assertTrue(result, drift < 100)
    }
}
