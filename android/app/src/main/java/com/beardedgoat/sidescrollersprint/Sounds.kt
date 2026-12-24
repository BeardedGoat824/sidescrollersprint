package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

class Sounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val gameOver = pool.load(context, R.raw.gameover, 1)
    var muted = false
    private var gameOverStream = 0

    fun playGameOver() {
        if (muted) return
        pool.stop(gameOverStream)
        gameOverStream = pool.play(gameOver, 1f, 1f, 1, 0, 1f)
    }

    fun pause() = pool.autoPause()
    fun resume() = pool.autoResume()
    fun release() = pool.release()
}
