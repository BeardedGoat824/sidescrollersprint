package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * The soundtrack. The start of a song's file name says where it plays: "menu-", "act1-" to "act6-"
 * (an act with several songs plays a different one each run), "crash-", "record-" (a crash with a
 * new high score), "pause-" or "about-" (How to Play). "act6_record-" plays in both places. A
 * screen without a song is silent, and in an act without one the song before carries on.
 */
class Music(context: Context, songs: List<Uri>) {
    internal val main = player(context)

    /** For the pause and How to Play screens, so the menu or run song can wait and then carry on. */
    internal val interlude = player(context)

    private val menu = songs.find { it.isFor("menu") }
    private val acts = Act.entries.map { act -> songs.filter { it.isFor("act${act.ordinal + 1}") }.shuffled() }
    private val crash = songs.find { it.isFor("crash") }
    private val record = songs.find { it.isFor("record") } ?: crash
    private val pause = songs.find { it.isFor("pause") }
    private val about = songs.find { it.isFor("about") }
    private var runsPlayed = 0
    private val fading = Handler(Looper.getMainLooper())

    var muted = false
        set(value) {
            field = value
            update()
        }

    /** The player whose turn it is, or null for silence. */
    private var turn: Player? = null
        set(value) {
            field = value
            update()
        }
    private var inBackground = false

    fun playMenu() = main.play(menu, loop = true)

    /** Starts the song of [act]: at once for the first act of a run, else after fading out the one before. */
    fun playAct(act: Act) {
        if (act == Act.MIDWAY) runsPlayed++
        val songs = acts[act.ordinal]
        val song = if (songs.isEmpty()) null else songs[runsPlayed % songs.size]
        if (act == Act.MIDWAY) main.play(song, loop = true) else if (song != null) fadeTo(song)
    }

    private fun fadeTo(song: Uri) {
        fading.removeCallbacksAndMessages(null)
        for (step in 1..FADE_STEPS) fading.postDelayed({
            if (step < FADE_STEPS) {
                main.volume = 1 - step.toFloat() / FADE_STEPS
            } else {
                // The game may have been paused by now, so this changes the song but not whose turn it is.
                main.load(song, loop = true)
                update()
            }
        }, step * FADE_MS / FADE_STEPS)
    }

    fun playCrash(isRecord: Boolean) = main.play(if (isRecord) record else crash, loop = false)

    fun playPause() = interlude.play(pause, loop = true)

    fun playAbout() = interlude.play(about, loop = true)

    fun silence() {
        turn = null
    }

    /** Goes back to the menu or run song, right where it stopped. */
    fun carryOn() {
        turn = main
    }

    fun leaveApp() {
        inBackground = true
        update()
    }

    fun returnToApp() {
        inBackground = false
        update()
    }

    fun release() {
        fading.removeCallbacksAndMessages(null)
        main.release()
        interlude.release()
    }

    private fun player(context: Context) = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_GAME).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true, // steps aside for phone calls and other apps
        )
        .setHandleAudioBecomingNoisy(true) // stops when headphones are pulled out
        .build()

    private fun Player.play(song: Uri?, loop: Boolean) {
        if (this === main) fading.removeCallbacksAndMessages(null)
        load(song, loop)
        turn = this
    }

    private fun Player.load(song: Uri?, loop: Boolean) {
        volume = 1f
        repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        if (song == null) {
            clearMediaItems()
        } else {
            setMediaItem(MediaItem.fromUri(song))
            prepare()
        }
    }

    private fun update() {
        val playing = if (muted || inBackground) null else turn
        // Stop one before starting the other: they never play together.
        for (player in listOf(main, interlude)) if (player !== playing) player.pause()
        playing?.play()
    }

    private fun Uri.isFor(screen: String) = screen in lastPathSegment.orEmpty().substringBefore('-').split('_')

    companion object {
        private const val FADE_MS = 400L
        private const val FADE_STEPS = 8

        /** The songs packed into the app, if any: they are kept out of git. */
        fun bundledSongs(context: Context): List<Uri> =
            context.assets.list("music").orEmpty().map { "asset:///music/$it".toUri() }
    }
}
