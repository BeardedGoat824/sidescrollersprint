package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * The soundtrack. The start of a song's file name says where it plays: "menu-", "run-" (a
 * different one each run), "crash-", "record-" (a crash with a new high score), "pause-" or
 * "about-" (How to Play). Without a song for a screen, that screen is silent.
 */
class Music(context: Context, songs: List<Uri>) {
    internal val main = player(context)

    /** For the pause and How to Play screens, so the menu or run song can wait and then carry on. */
    internal val interlude = player(context)

    private val menu = songs.find { it.isFor("menu") }
    private val runs = songs.filter { it.isFor("run") }.shuffled()
    private val crash = songs.find { it.isFor("crash") }
    private val record = songs.find { it.isFor("record") } ?: crash
    private val pause = songs.find { it.isFor("pause") }
    private val about = songs.find { it.isFor("about") }
    private var runsPlayed = 0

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

    fun playRun() = main.play(if (runs.isEmpty()) null else runs[runsPlayed++ % runs.size], loop = true)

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
        repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        if (song == null) {
            clearMediaItems()
        } else {
            setMediaItem(MediaItem.fromUri(song))
            prepare()
        }
        turn = this
    }

    private fun update() {
        val playing = if (muted || inBackground) null else turn
        // Stop one before starting the other: they never play together.
        for (player in listOf(main, interlude)) if (player !== playing) player.pause()
        playing?.play()
    }

    private fun Uri.isFor(screen: String) = lastPathSegment.orEmpty().startsWith("$screen-")

    companion object {
        /** The songs packed into the app, if any: they are kept out of git. */
        fun bundledSongs(context: Context): List<Uri> =
            context.assets.list("music").orEmpty().map { "asset:///music/$it".toUri() }
    }
}
