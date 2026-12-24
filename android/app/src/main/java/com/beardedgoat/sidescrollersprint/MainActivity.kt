package com.beardedgoat.sidescrollersprint

import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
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

class MainActivity : ComponentActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var sounds: Sounds
    private val network = Executors.newSingleThreadExecutor()

    private lateinit var game: GameView
    private lateinit var menu: View
    private lateinit var about: View
    private lateinit var pausePanel: View
    private lateinit var gameOverPanel: View
    private lateinit var pauseButton: View
    private lateinit var nameInput: EditText
    private lateinit var status: TextView

    private var gameOverAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        volumeControlStream = AudioManager.STREAM_MUSIC
        prefs = getSharedPreferences("game", MODE_PRIVATE)
        sounds = Sounds(this)

        game = findViewById(R.id.game)
        menu = findViewById(R.id.menu)
        about = findViewById(R.id.about)
        pausePanel = findViewById(R.id.pause_panel)
        gameOverPanel = findViewById(R.id.game_over_panel)
        pauseButton = findViewById(R.id.pause)
        nameInput = findViewById(R.id.name)
        status = findViewById(R.id.status)

        nameInput.setText(prefs.getString(KEY_NAME, ""))
        setHighScore(prefs.getInt(KEY_HIGH_SCORE, 0))

        game.engine.onJump = sounds::playJump
        game.engine.onGameOver = ::onGameOver

        findViewById<View>(R.id.start).setOnClickListener { play() }
        nameInput.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_GO).also { if (it) play() }
        }
        findViewById<View>(R.id.about_open).setOnClickListener { about.isVisible = true }
        findViewById<View>(R.id.about_close).setOnClickListener { about.isVisible = false }
        pauseButton.setOnClickListener { pause() }
        findViewById<View>(R.id.resume).setOnClickListener { resumeGame() }
        findViewById<View>(R.id.pause_menu).setOnClickListener { showMenu() }
        findViewById<View>(R.id.game_over_menu).setOnClickListener { showMenu() }
        gameOverPanel.setOnClickListener { reboot() }

        onBackPressedDispatcher.addCallback(this) {
            when {
                about.isVisible -> about.isVisible = false
                game.engine.phase == Phase.RUNNING -> pause()
                game.engine.phase != Phase.IDLE -> showMenu()
                else -> finish()
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            game.leftInset = cutout.left
            for (id in intArrayOf(R.id.menu, R.id.about, R.id.pause_panel, R.id.game_over_panel, R.id.hud)) {
                findViewById<View>(id).updatePadding(cutout.left, cutout.top, cutout.right, cutout.bottom)
            }
            insets
        }
        hideSystemBars()
        loadLeaderboard()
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

    private fun startRun() {
        menu.isVisible = false
        gameOverPanel.isVisible = false
        pausePanel.isVisible = false
        pauseButton.isVisible = true
        game.keepScreenOn = true
        game.requestFocus()
        game.startRun()
    }

    private fun reboot() {
        // Ignore the tap of someone who was still trying to jump when they crashed.
        if (SystemClock.uptimeMillis() - gameOverAt > 500) startRun()
    }

    private fun pause() {
        if (game.engine.phase != Phase.RUNNING) return
        game.engine.pause()
        pauseButton.isVisible = false
        pausePanel.isVisible = true
        game.keepScreenOn = false
    }

    private fun resumeGame() {
        pausePanel.isVisible = false
        pauseButton.isVisible = true
        game.keepScreenOn = true
        game.requestFocus()
        game.resumeRun()
    }

    private fun showMenu() {
        game.engine.quit()
        game.keepScreenOn = false
        pauseButton.isVisible = false
        pausePanel.isVisible = false
        gameOverPanel.isVisible = false
        menu.isVisible = true
        loadLeaderboard()
    }

    private fun onGameOver(score: Int) {
        sounds.playGameOver()
        gameOverAt = SystemClock.uptimeMillis()
        val isRecord = score > game.highScore
        if (isRecord) setHighScore(score)

        findViewById<TextView>(R.id.final_score).text = getString(R.string.final_score, score)
        findViewById<View>(R.id.new_record).isVisible = isRecord
        pauseButton.isVisible = false
        gameOverPanel.isVisible = true
        game.keepScreenOn = false

        val name = game.playerName
        online({
            leaderboard.submit(name, score)
            leaderboard.top(LEADERBOARD_SIZE)
        }, onDone = ::showLeaderboard)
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
                status.setTextColor(getColor(if (result.isSuccess) R.color.neon_blue else R.color.error))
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
            for (entry in entries) {
                val row = layoutInflater.inflate(R.layout.leaderboard_row, rows, false)
                row.findViewById<TextView>(R.id.row_name).text = entry.name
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
                    if (event.repeatCount == 0) game.engine.jump()
                    return true
                } else if (phase == Phase.GAME_OVER) {
                    reboot()
                    return true
                }
            KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_BUTTON_START ->
                if (phase == Phase.RUNNING) {
                    pause()
                    return true
                } else if (phase == Phase.PAUSED) {
                    resumeGame()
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
        pause()
        sounds.pause()
    }

    override fun onResume() {
        super.onResume()
        sounds.resume()
    }

    override fun onDestroy() {
        super.onDestroy()
        network.shutdown()
        sounds.release()
    }

    companion object {
        private const val KEY_NAME = "name"
        private const val KEY_HIGH_SCORE = "highScore"
        private const val LEADERBOARD_SIZE = 5

        /** Tests replace this so they never write to the real leaderboard. */
        internal var leaderboard = Leaderboard()
    }
}
