package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

class Sounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val jump = pool.load(context, R.raw.jump, 1)
    private val gameOver = pool.load(context, R.raw.gameover, 1)
    var muted = false
    private var jumpStream = 0
    private var gameOverStream = 0

    fun playJump() {
        if (muted) return
        pool.stop(jumpStream)
        jumpStream = pool.play(jump, 1f, 1f, 1, 0, 1f)
    }

    fun playGameOver() {
        if (muted) return
        pool.stop(gameOverStream)
        gameOverStream = pool.play(gameOver, 1f, 1f, 1, 0, 1f)
    }

    fun pause() = pool.autoPause()
    fun resume() = pool.autoResume()
    fun release() = pool.release()
}
