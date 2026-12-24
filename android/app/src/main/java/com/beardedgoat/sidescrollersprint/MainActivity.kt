package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var sounds: Sounds
    internal lateinit var music: Music
    private val network = Executors.newSingleThreadExecutor()

    private lateinit var game: GameView
    private lateinit var menu: View
    private lateinit var about: View
    private lateinit var pausePanel: View
    private lateinit var gameOverPanel: View
    private lateinit var pauseButton: View
    private lateinit var soundButton: ImageButton
    private lateinit var countdown: TextView
    private lateinit var nameInput: EditText
    private lateinit var status: TextView

    private var gameOverAt = 0L
    private var countdownLeft = 0
    private val countDown = Runnable { showCountdown(countdownLeft - 1) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        volumeControlStream = AudioManager.STREAM_MUSIC
        prefs = getSharedPreferences("game", MODE_PRIVATE)
        sounds = Sounds(this)
        music = Music(this, songs(this))

        game = findViewById(R.id.game)
        menu = findViewById(R.id.menu)
        about = findViewById(R.id.about)
        pausePanel = findViewById(R.id.pause_panel)
        gameOverPanel = findViewById(R.id.game_over_panel)
        pauseButton = findViewById(R.id.pause)
        soundButton = findViewById(R.id.sound)
        countdown = findViewById(R.id.countdown)
        nameInput = findViewById(R.id.name)
        status = findViewById(R.id.status)

        game.playerName = prefs.getString(KEY_NAME, "").orEmpty()
        nameInput.setText(game.playerName)
        setHighScore(prefs.getInt(KEY_HIGH_SCORE, 0))
        setMuted(prefs.getBoolean(KEY_MUTED, false))

        game.engine.onJump = { game.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        game.engine.onGameOver = ::onGameOver

        findViewById<View>(R.id.start).setOnClickListener { play() }
        nameInput.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_GO).also { if (it) play() }
        }
        findViewById<View>(R.id.about_open).setOnClickListener { showAbout(true) }
        findViewById<View>(R.id.about_close).setOnClickListener { showAbout(false) }
        pauseButton.setOnClickListener { pause() }
        soundButton.setOnClickListener { setMuted(!sounds.muted) }
        findViewById<View>(R.id.resume).setOnClickListener { showCountdown(3) }
        findViewById<View>(R.id.pause_menu).setOnClickListener { showMenu() }
        findViewById<View>(R.id.game_over_menu).setOnClickListener { showMenu() }
        findViewById<View>(R.id.retry).setOnClickListener { reboot() }

        onBackPressedDispatcher.addCallback(this) {
            when {
                about.isVisible -> showAbout(false)
                game.engine.phase == Phase.RUNNING || countdown.isVisible -> pause()
                game.engine.phase != Phase.IDLE -> showMenu()
                else -> finish()
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            game.topInset = cutout.top
            for (id in intArrayOf(R.id.menu, R.id.about, R.id.pause_panel, R.id.game_over_panel, R.id.hud)) {
                findViewById<View>(id).updatePadding(cutout.left, cutout.top, cutout.right, max(cutout.bottom, keyboard.bottom))
            }
            insets
        }
        hideSystemBars()
        loadLeaderboard()
        music.playMenu()
    }

    // ---- Moving between screens ----

    private fun play() {
        val name = nameInput.text.toString().trim().uppercase().ifEmpty { "ANON" }
        prefs.edit { putString(KEY_NAME, name) }
        game.playerName = name
        WindowCompat.getInsetsController(window, nameInput).hide(WindowInsetsCompat.Type.ime())
        startRun()

        // A better score saved online under this name counts as this player's high score.
        if (name != "ANON") online({ leaderboard.best(name) }) { best ->
            if (best != null && best > game.highScore && game.playerName == name) setHighScore(best)
        }
    }

    /** Puts one panel over the game, or none while playing. */
    private fun show(panel: View?) {
        countdown.removeCallbacks(countDown)
        for (each in listOf(menu, pausePanel, gameOverPanel, countdown)) each.isVisible = each === panel
        pauseButton.isVisible = panel == null
        soundButton.isVisible = panel != null && panel !== countdown
        game.keepScreenOn = panel == null || panel === countdown
    }

    private fun startRun() {
        show(null)
        game.requestFocus()
        game.startRun()
        music.playRun()
    }

    private fun reboot() {
        // Ignore the tap of someone who was still trying to jump when they crashed.
        if (SystemClock.uptimeMillis() - gameOverAt > 500) startRun()
    }

    private fun pause() {
        if (game.engine.phase != Phase.RUNNING && !countdown.isVisible) return
        game.engine.pause()
        music.playPause()
        show(pausePanel)
    }

    /** Three, two, one, so nobody resumes straight into a block. */
    private fun showCountdown(from: Int) {
        if (from == 0) {
            show(null)
            game.requestFocus()
            game.resumeRun()
            music.carryOn()
            return
        }
        show(countdown)
        music.silence()
        countdownLeft = from
        countdown.text = from.toString()
        countdown.postDelayed(countDown, COUNTDOWN_STEP_MS)
    }

    private fun showMenu() {
        game.quitRun()
        music.playMenu()
        show(menu)
        loadLeaderboard()
    }

    private fun showAbout(open: Boolean) {
        about.isVisible = open
        if (open) music.playAbout() else music.carryOn()
    }

    private fun onGameOver(score: Int) {
        sounds.playGameOver()
        game.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
        )
        gameOverAt = SystemClock.uptimeMillis()
        val isRecord = score > game.highScore
        if (isRecord) setHighScore(score)
        music.playCrash(isRecord)

        findViewById<TextView>(R.id.final_score).text = score.toString()
        findViewById<TextView>(R.id.final_best).text = getString(R.string.top_score, game.highScore)
        findViewById<View>(R.id.new_record).isVisible = isRecord
        findViewById<View>(R.id.final_best).isVisible = !isRecord
        show(gameOverPanel)
        // Fade in slowly enough to see what happened.
        gameOverPanel.alpha = 0f
        gameOverPanel.animate().alpha(1f).setStartDelay(250).setDuration(250)

        val name = game.playerName
        online({
            leaderboard.submit(name, score)
            leaderboard.top(LEADERBOARD_SIZE)
        }, onDone = ::showLeaderboard)
    }

    private fun setMuted(muted: Boolean) {
        prefs.edit { putBoolean(KEY_MUTED, muted) }
        sounds.muted = muted
        music.muted = muted
        soundButton.setImageResource(if (muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
        soundButton.contentDescription = getString(if (muted) R.string.sound_off else R.string.sound_on)
    }

    private fun setHighScore(score: Int) {
        prefs.edit { putInt(KEY_HIGH_SCORE, score) }
        game.highScore = score
        findViewById<TextView>(R.id.top_score).text = getString(R.string.top_score, score)
    }

    // ---- Leaderboard ----

    private fun loadLeaderboard() = online({ leaderboard.top(LEADERBOARD_SIZE) }, onDone = ::showLeaderboard)

    /** Runs [work] in the background, then [onDone] back on the main thread if it worked. */
    private fun <T> online(work: () -> T, onDone: (T) -> Unit) {
        network.execute {
            val result = try {
                Result.success(work())
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: org.json.JSONException) {
                Result.failure(e)
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                status.setText(if (result.isSuccess) R.string.online else R.string.offline)
                status.setTextColor(getColor(if (result.isSuccess) R.color.gold_light else R.color.error))
                result.onSuccess(onDone)
                if (result.isFailure) showLeaderboardMessage(R.string.leaderboard_offline)
            }
        }
    }

    private val leaderboardRows get() = listOf<LinearLayout>(
        menu.findViewById(R.id.leaderboard_rows),
        gameOverPanel.findViewById(R.id.leaderboard_rows),
    )

    private fun showLeaderboard(entries: List<Leaderboard.Entry>) {
        if (entries.isEmpty()) return showLeaderboardMessage(R.string.leaderboard_empty)
        for (rows in leaderboardRows) {
            rows.removeAllViews()
            for ((i, entry) in entries.withIndex()) {
                val row = layoutInflater.inflate(R.layout.leaderboard_row, rows, false)
                val rank = row.findViewById<TextView>(R.id.row_rank)
                rank.text = (i + 1).toString()
                rank.setTextColor(getColor(RANK_COLORS.getOrElse(i) { R.color.text_dim }))
                row.findViewById<TextView>(R.id.row_name).text = entry.name
                row.isActivated = entry.name == game.playerName
                row.findViewById<TextView>(R.id.row_score).text = entry.score.toString()
                rows.addView(row)
            }
            rows.tag = entries
        }
    }

    /** Shown only while there are no scores to show; old scores beat an error message. */
    private fun showLeaderboardMessage(message: Int) {
        for (rows in leaderboardRows) {
            if (rows.tag != null) continue
            rows.removeAllViews()
            val row = layoutInflater.inflate(R.layout.leaderboard_row, rows, false)
            row.findViewById<View>(R.id.row_rank).isVisible = false
            row.findViewById<TextView>(R.id.row_name).setText(message)
            rows.addView(row)
        }
    }

    // ---- System ----

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val phase = game.engine.phase
        when (keyCode) {
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A ->
                if (phase == Phase.RUNNING) {
                    if (event.repeatCount == 0) game.jump()
                    return true
                } else if (phase == Phase.GAME_OVER) {
                    reboot()
                    return true
                }
            KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_BUTTON_START ->
                if (phase == Phase.RUNNING) {
                    pause()
                    return true
                } else if (phase == Phase.PAUSED && !countdown.isVisible) {
                    showCountdown(3)
                    return true
                }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        super.onPause()
        music.leaveApp() // before pausing, or the pause song would start
        pause()
        sounds.pause()
    }

    override fun onResume() {
        super.onResume()
        sounds.resume()
        music.returnToApp()
    }

    override fun onDestroy() {
        super.onDestroy()
        network.shutdown()
        sounds.release()
        music.release()
    }

    companion object {
        private const val KEY_NAME = "name"
        private const val KEY_HIGH_SCORE = "highScore"
        private const val KEY_MUTED = "muted"
        private const val LEADERBOARD_SIZE = 5
        private const val COUNTDOWN_STEP_MS = 500L
        private val RANK_COLORS = listOf(R.color.gold, R.color.silver, R.color.bronze)

        /** Tests replace this so they never write to the real leaderboard. */
        internal var leaderboard = Leaderboard()

        /** Tests replace this too, because builds on GitHub have no songs. */
        internal var songs: (Context) -> List<Uri> = Music::bundledSongs
    }
}
