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
 * different one each run) or "crash-". Without a song for a screen, that screen is silent.
 */
class Music(context: Context, songs: List<Uri>) {
    internal val player = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_GAME).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true, // steps aside for phone calls and other apps
        )
        .setHandleAudioBecomingNoisy(true) // stops when headphones are pulled out
        .build()

    private val menu = songs.find { it.isFor("menu") }
    private val runs = songs.filter { it.isFor("run") }.shuffled()
    private val crash = songs.find { it.isFor("crash") }
    private var runsPlayed = 0

    var muted = false
        set(value) {
            field = value
            update()
        }

    /** The run is paused, so its song waits too. */
    private var held = false
    private var inBackground = false

    fun playMenu() = play(menu, loop = true)

    fun playRun() = play(if (runs.isEmpty()) null else runs[runsPlayed++ % runs.size], loop = true)

    fun playCrash() = play(crash, loop = false)

    fun hold() {
        held = true
        update()
    }

    fun carryOn() {
        held = false
        update()
    }

    fun leaveApp() {
        inBackground = true
        update()
    }

    fun returnToApp() {
        inBackground = false
        update()
    }

    fun release() = player.release()

    private fun play(song: Uri?, loop: Boolean) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        if (song == null) {
            player.clearMediaItems()
        } else {
            player.setMediaItem(MediaItem.fromUri(song))
            player.prepare()
        }
        carryOn()
    }

    private fun update() {
        player.playWhenReady = !muted && !held && !inBackground
    }

    private fun Uri.isFor(screen: String) = lastPathSegment.orEmpty().startsWith("$screen-")

    companion object {
        /** The songs packed into the app, if any: they are kept out of git. */
        fun bundledSongs(context: Context): List<Uri> =
            context.assets.list("music").orEmpty().map { "asset:///music/$it".toUri() }
    }
}
