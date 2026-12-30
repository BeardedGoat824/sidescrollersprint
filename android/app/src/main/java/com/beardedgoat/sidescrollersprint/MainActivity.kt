package com.beardedgoat.sidescrollersprint

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.core.graphics.Insets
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
    internal lateinit var music: Music
    private lateinit var leaderboard: Leaderboard
    private lateinit var unsent: Unsent
    private val network = Executors.newSingleThreadExecutor()

    /** Apart from the network, so that sharing never has to wait for a slow connection. */
    private val studio = Executors.newSingleThreadExecutor()
    private var sharing = false
    private val shareScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { sharing = false }

    private lateinit var game: GameView
    private lateinit var menu: View
    private lateinit var about: View
    private lateinit var wardrobe: View
    private lateinit var pausePanel: View
    private lateinit var gameOverPanel: View
    private lateinit var pauseButton: View
    private lateinit var soundButton: ImageButton
    private lateinit var countdown: TextView
    private lateinit var nameInput: EditText
    private lateinit var status: TextView

    /** Tickets of this run that are already in the purse. */
    private var banked = 0
    private var purse = 0
        set(value) {
            field = value
            prefs.edit { putInt(KEY_TICKETS, value) }
        }
    private var gameOverAt = 0L

    /** So soon after a crash, a tap is meant as one more jump and not for a button. */
    private val stillJumping get() = SystemClock.uptimeMillis() - gameOverAt < 500
    private var countdownLeft = 0

    /** Somebody else has the player's stage name on the leaderboard. */
    private var nameTaken = false
    private val countDown = Runnable { showCountdown(countdownLeft - 1) }

    /** Letters larger than this don't fit on the signs and buttons, even on a wide phone. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (base.resources.configuration.fontScale > LARGEST_TEXT) {
            applyOverrideConfiguration(Configuration().apply { fontScale = LARGEST_TEXT })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarStyle.dark(Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }
        setContentView(R.layout.activity_main)
        volumeControlStream = AudioManager.STREAM_MUSIC
        prefs = getSharedPreferences("game", MODE_PRIVATE)
        music = Music(this, songs(this))
        leaderboard = leaderboards(prefs)
        unsent = Unsent(load = { prefs.getString(KEY_UNSENT, null) }, save = { prefs.edit { putString(KEY_UNSENT, it) } })

        game = findViewById(R.id.game)
        menu = findViewById(R.id.menu)
        about = findViewById(R.id.about)
        wardrobe = findViewById(R.id.wardrobe)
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
        purse = prefs.getInt(KEY_TICKETS, 0)
        wear(Costume.named(prefs.getString(KEY_COSTUME, null)))

        game.onJump = { game.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        game.engine.onSlide = game.onJump
        game.engine.onTicket = { game.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        game.onNearMiss = {
            game.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
            )
        }
        game.onAct = music::playAct
        game.engine.onGameOver = ::onGameOver

        findViewById<View>(R.id.start).setOnClickListener { play() }
        nameInput.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_GO).also { if (it) play() }
        }
        findViewById<View>(R.id.about_open).setOnClickListener { showAbout(true) }
        findViewById<View>(R.id.about_close).setOnClickListener { showAbout(false) }
        findViewById<View>(R.id.wardrobe_open).setOnClickListener { showWardrobe(true) }
        findViewById<View>(R.id.wardrobe_close).setOnClickListener { showWardrobe(false) }
        findViewById<View>(R.id.share).setOnClickListener { if (!stillJumping) share() }
        pauseButton.setOnClickListener { pause() }
        soundButton.setOnClickListener { setMuted(!music.muted) }
        findViewById<View>(R.id.resume).setOnClickListener { showCountdown(3) }
        findViewById<View>(R.id.pause_menu).setOnClickListener { showMenu() }
        findViewById<View>(R.id.game_over_menu).setOnClickListener { if (!stillJumping) showMenu() }
        findViewById<View>(R.id.retry).setOnClickListener { reboot() }

        onBackPressedDispatcher.addCallback(this) {
            when {
                about.isVisible -> showAbout(false)
                wardrobe.isVisible -> showWardrobe(false)
                game.engine.phase == Phase.RUNNING || countdown.isVisible -> pause()
                game.engine.phase != Phase.IDLE -> showMenu()
                else -> finish()
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            // Android's own bars are hidden, but not when the app shares the screen with another one.
            val edges = insets.getInsets(WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.systemBars())
            game.insets = edges
            val clear = Insets.max(edges, insets.getInsets(WindowInsetsCompat.Type.ime()))
            for (id in intArrayOf(R.id.menu, R.id.about, R.id.wardrobe, R.id.pause_panel, R.id.game_over_panel, R.id.hud)) {
                findViewById<View>(id).updatePadding(clear.left, clear.top, clear.right, clear.bottom)
            }
            insets
        }
        hideSystemBars()
        loadLeaderboard()
        music.playMenu()
    }

    // ---- Moving between screens ----

    private fun play() {
        // As it will be on the leaderboard, which has only plain letters, digits and a few signs.
        val name = Leaderboard.clean(nameInput.text.toString()).ifEmpty { NO_NAME }
        if (name != NO_NAME) nameInput.setText(name)
        prefs.edit { putString(KEY_NAME, name) }
        if (name != game.playerName) nameTaken = false
        game.playerName = name
        startRun()

        // A better score saved online under this name counts as this player's high score.
        if (name != NO_NAME) online({ leaderboard.best(name) }) { best ->
            if (best != null && best > game.highScore && game.playerName == name) setHighScore(best)
        }
    }

    /** Puts one panel over the game, or none while playing. Never two: keys and screen readers would reach the one behind. */
    private fun show(panel: View?) {
        countdown.removeCallbacks(countDown)
        for (each in listOf(menu, about, wardrobe, pausePanel, gameOverPanel, countdown)) each.isVisible = each === panel
        if (panel !== menu) WindowCompat.getInsetsController(window, nameInput).hide(WindowInsetsCompat.Type.ime())
        // The game itself is nothing to land on while a panel is in front of it.
        if (panel == null) game.isFocusableInTouchMode = true else game.isFocusable = false
        if (panel != null && !panel.isInTouchMode) mainButton(panel)?.requestFocus()
        pauseButton.isVisible = panel == null
        soundButton.isVisible = panel != null && panel !== countdown
        game.keepScreenOn = panel == null || panel === countdown
    }

    /** Where somebody with a keyboard or a controller starts. */
    private fun mainButton(panel: View): View? = when (panel) {
        menu -> R.id.start
        about -> R.id.about_close
        wardrobe -> R.id.wardrobe_close
        pausePanel -> R.id.resume
        gameOverPanel -> R.id.retry
        else -> null
    }?.let(::findViewById)

    private fun startRun() {
        show(null)
        game.requestFocus()
        banked = 0
        game.startRun()
    }

    private fun reboot() {
        if (!stillJumping) startRun()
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
        bankTickets()
        game.quitRun()
        music.playMenu()
        show(menu)
        loadLeaderboard()
    }

    private fun showAbout(open: Boolean) {
        show(if (open) about else menu)
        if (open) music.playAbout() else music.carryOn()
    }

    // ---- Tickets and costumes ----

    /** Puts the tickets of this run in the purse. Quitting a run doesn't lose them. */
    private fun bankTickets() {
        val won = game.engine.tickets
        if (game.engine.phase == Phase.IDLE || won == banked) return
        purse += won - banked
        banked = won
        showPurse()
    }

    private fun showPurse() {
        val tickets = resources.getQuantityString(R.plurals.tickets, purse, purse)
        for (id in intArrayOf(R.id.menu_tickets, R.id.wardrobe_tickets)) findViewById<TextView>(id).text = tickets
    }

    private fun wear(costume: Costume) {
        prefs.edit { putString(KEY_COSTUME, costume.name) }
        game.costume = costume
        findViewById<ImageView>(R.id.menu_goat).setImageResource(costume.portrait)
        showPurse()
    }

    private val owned get() = prefs.getStringSet(KEY_OWNED, null).orEmpty() + Costume.RINGLEADER.name

    private fun showWardrobe(open: Boolean) {
        show(if (open) wardrobe else menu)
        if (open) fillWardrobe()
    }

    private fun fillWardrobe() {
        val rail = findViewById<LinearLayout>(R.id.costumes)
        rail.removeAllViews()
        for (costume in Costume.entries) {
            val row = layoutInflater.inflate(R.layout.costume_row, rail, false)
            row.findViewById<ImageView>(R.id.costume_picture).setImageResource(costume.portrait)
            row.findViewById<TextView>(R.id.costume_name).setText(costume.title)
            row.tag = costume
            row.isActivated = costume == game.costume
            val price = row.findViewById<TextView>(R.id.costume_price)
            price.text = resources.getQuantityString(R.plurals.tickets, costume.price, costume.price)
            price.isVisible = costume.name !in owned
            val button = row.findViewById<TextView>(R.id.costume_button)
            when {
                costume == game.costume -> button.setText(R.string.wearing)
                costume.name in owned -> button.setText(R.string.wear)
                costume.price <= purse -> button.setText(R.string.buy)
                else -> button.text = getString(R.string.need_more, costume.price - purse)
            }
            button.isEnabled = costume != game.costume && (costume.name in owned || costume.price <= purse)
            button.alpha = if (button.isEnabled || costume == game.costume) 1f else 0.5f
            button.setOnClickListener { buyOrWear(costume) }
            rail.addView(row)
        }
    }

    private fun buyOrWear(costume: Costume) {
        if (costume.name !in owned) {
            if (costume.price > purse) return
            purse -= costume.price
            prefs.edit { putStringSet(KEY_OWNED, owned + costume.name) }
        }
        wear(costume)
        val hadFocus = findViewById<View>(R.id.costumes).hasFocus()
        fillWardrobe()
        if (hadFocus) mainButton(wardrobe)?.requestFocus()
    }

    /** Makes a picture of the score and lets the player pick an app to send it with. */
    private fun share() {
        if (sharing) return
        sharing = true // until the player comes back from the other app
        val act = game.engine.act
        val card = ShareCard(game.engine.score, act, game.costume, game.playerName.takeIf { it != NO_NAME })
        val text = getString(R.string.share_text, card.score, act.numeral, getString(act.look.title))
        studio.execute {
            val picture = try {
                card.save(this)
            } catch (e: IOException) {
                runOnUiThread { sharing = false }
                return@execute // no room left on the phone
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val send = Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, picture)
                    .putExtra(Intent.EXTRA_TEXT, text)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(null, picture) // shows the picture in Android's own share screen
                shareScreen.launch(Intent.createChooser(send, null))
            }
        }
    }

    private fun onGameOver(score: Int) {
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
        val act = game.engine.act
        findViewById<TextView>(R.id.final_act).text = getString(R.string.reached, act.numeral, getString(act.look.title))
        val won = game.engine.tickets
        findViewById<TextView>(R.id.final_tickets).run {
            text = resources.getQuantityString(R.plurals.tickets_won, won, won)
            isVisible = won > 0
        }
        bankTickets()
        findViewById<View>(R.id.board_note).isVisible = false
        show(gameOverPanel)
        // Fade in slowly enough to see what happened.
        gameOverPanel.alpha = 0f
        gameOverPanel.animate().alpha(1f).setStartDelay(250).setDuration(250)

        if (score > 0 && game.playerName != NO_NAME) unsent.add(game.playerName, score)
        loadLeaderboard()
    }

    private fun setMuted(muted: Boolean) {
        prefs.edit { putBoolean(KEY_MUTED, muted) }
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

    /** Sends the scores that haven't been sent yet and shows the top of the leaderboard. */
    private fun loadLeaderboard() = online({
        unsent.send(leaderboard) to leaderboard.top(LEADERBOARD_SIZE)
    }, onEnd = ::showNote) { (taken, entries) ->
        if (game.playerName in taken) nameTaken = true
        showLeaderboard(entries)
    }

    /** Says why the player's score isn't on the leaderboard, if it isn't. [online]: could it be reached? */
    private fun showNote(online: Boolean) = findViewById<TextView>(R.id.board_note).run {
        val note = when {
            game.playerName == NO_NAME -> R.string.no_name
            nameTaken -> R.string.name_taken
            game.playerName in unsent -> if (online) R.string.score_refused else R.string.score_waiting
            else -> null
        }
        isVisible = note != null
        if (note != null) setText(note)
    }

    /** Runs [work] in the background, then back on the main thread [onDone] if it worked, and [onEnd] in any case, with whether it did. */
    private fun <T> online(work: () -> T, onEnd: (Boolean) -> Unit = {}, onDone: (T) -> Unit) {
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
                onEnd(result.isSuccess)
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
                row.isActivated = entry.name == game.playerName && !nameTaken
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
            in JUMP_KEYS ->
                if (phase == Phase.RUNNING) {
                    if (event.repeatCount == 0) game.jump()
                    return true
                } else if (phase == Phase.GAME_OVER && !gameOverPanel.hasFocus()) {
                    reboot() // or else the key is for the button that has the focus
                    return true
                }
            in SLIDE_KEYS ->
                if (phase == Phase.RUNNING) {
                    if (event.repeatCount == 0) game.slide()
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

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode in JUMP_KEYS) game.release()
        if (keyCode in SLIDE_KEYS) game.standUp()
        if (game.engine.phase == Phase.RUNNING && (keyCode in JUMP_KEYS || keyCode in SLIDE_KEYS)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Something is in front of the game, such as the notifications.
        if (hasFocus) hideSystemBars() else pause()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onPause() {
        super.onPause()
        bankTickets() // Android may close the app while it is in the background
        music.leaveApp() // before pausing, or the pause song would start
        pause()
    }

    override fun onResume() {
        super.onResume()
        music.returnToApp()
    }

    override fun onDestroy() {
        super.onDestroy()
        network.shutdown()
        studio.shutdown()
        music.release()
    }

    companion object {
        private const val KEY_NAME = "name"
        private const val KEY_HIGH_SCORE = "highScore"
        private const val KEY_MUTED = "muted"
        private const val KEY_UNSENT = "unsentScores"
        private const val LEADERBOARD_SIZE = 5

        /** What the goat is called until the player types a stage name. It never goes on the leaderboard. */
        private const val NO_NAME = "ANON"
        private const val LARGEST_TEXT = 1.3f
        private const val COUNTDOWN_STEP_MS = 500L
        private val RANK_COLORS = listOf(R.color.gold, R.color.silver, R.color.bronze)

        private const val KEY_TICKETS = "tickets"
        private const val KEY_COSTUME = "costume"
        private const val KEY_OWNED = "ownedCostumes"
        private const val KEY_ACCOUNT = "account"
        private val JUMP_KEYS = setOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A)
        private val SLIDE_KEYS = setOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_X)

        /** Tests replace this so they never write to the real leaderboard. */
        internal var leaderboards: (SharedPreferences) -> Leaderboard = { prefs ->
            Leaderboard(Account(load = { prefs.getString(KEY_ACCOUNT, null) }, save = { prefs.edit { putString(KEY_ACCOUNT, it) } }))
        }

        /** Tests replace this too, because builds on GitHub have no songs. */
        internal var songs: (Context) -> List<Uri> = Music::bundledSongs
    }
}
