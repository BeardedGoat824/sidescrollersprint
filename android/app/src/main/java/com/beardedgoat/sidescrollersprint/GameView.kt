package com.beardedgoat.sidescrollersprint

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.CYAN
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PLAYER_RADIUS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PURPLE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.YELLOW
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import com.beardedgoat.sidescrollersprint.Scenery.Companion.MARGIN
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws the game and runs it once per screen refresh. All drawing below is in world units. */
class GameView(context: Context, attrs: AttributeSet? = null) : View(context, attrs), Choreographer.FrameCallback {

    val engine = GameEngine()
    var playerName = ""
        set(value) { field = value; invalidate() }
    var highScore = 0
        set(value) { field = value; invalidate() }

    /** Space to keep clear of a camera cutout, in pixels. */
    var topInset = 0
        set(value) { field = value; invalidate() }

    private var scale = 1f
    private var horizon = 0f
    private var scenery: Scenery? = null

    private var visible = false
    private var ticking = false
    private var lastFrame = 0L
    private var pressed = false

    // Seconds left of short effects.
    private var shake = 0f
    private var scorePop = 0f
    private var shownScore = 0
    private var bestAtStart = 0
    private var showHint = false
    private var clock = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sprite = Paint(Paint.FILTER_BITMAP_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f }
    private val buttonLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = JUMP_GREEN
    }
    private val scoreText = text(R.font.orbitron_black, 84f, Color.WHITE, glow = 14f, glowColor = GameEngine.PINK)
    private val nameText = text(R.font.orbitron_bold, 21f, CYAN, glow = 6f).apply { textAlign = Paint.Align.LEFT }
    private val bestText = text(R.font.orbitron_bold, 17f, 0xFFE0D0F0.toInt()).apply { textAlign = Paint.Align.LEFT }
    private val recordText = text(R.font.orbitron_black, 24f, YELLOW, glow = 8f)
    private val hintText = text(R.font.orbitron_bold, 25f, Color.WHITE, glow = 8f, glowColor = CYAN)
    private val jumpText = text(R.font.orbitron_black, 32f, JUMP_GREEN).apply { letterSpacing = 0.15f }
    private val gridLines = FloatArray((GRID_ROWS + GRID_COLUMNS) * 4)
    private val rect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
    }

    private fun text(font: Int, size: Float, color: Int, glow: Float = 0f, glowColor: Int = color) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = resources.getFont(font)
            textSize = size
            textAlign = Paint.Align.CENTER
            this.color = color
            if (glow > 0) setShadowLayer(glow, 0f, 0f, glowColor)
        }

    // ---- Running ----

    fun startRun() {
        engine.start()
        shownScore = 0
        scorePop = 0f
        shake = 0f
        bestAtStart = highScore
        showHint = true
        tick()
    }

    fun resumeRun() {
        engine.resume()
        tick()
    }

    fun quitRun() {
        engine.quit()
        tick()
    }

    private val animating
        get() = visible && when (engine.phase) {
            Phase.RUNNING -> true
            Phase.GAME_OVER -> shake > 0 || engine.particles.isNotEmpty()
            Phase.IDLE -> ValueAnimator.areAnimatorsEnabled()
            Phase.PAUSED -> false
        }

    private fun tick() {
        invalidate()
        if (ticking || !animating) return
        ticking = true
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        ticking = false
        if (!animating) return
        if (lastFrame != 0L) step(min((frameTimeNanos - lastFrame) / 1e9f, GameEngine.MAX_STEP))
        lastFrame = frameTimeNanos
        invalidate()
        ticking = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun step(seconds: Float) {
        clock += seconds
        shake = max(0f, shake - seconds)
        scorePop = max(0f, scorePop - seconds)
        val wasRunning = engine.phase == Phase.RUNNING
        engine.update(seconds)
        if (engine.score != shownScore) {
            shownScore = engine.score
            scorePop = POP_TIME
        }
        if (wasRunning && engine.phase == Phase.GAME_OVER && ValueAnimator.areAnimatorsEnabled()) shake = SHAKE_TIME
    }

    fun jump() {
        if (engine.phase == Phase.RUNNING && engine.grounded) showHint = false
        engine.jump()
    }

    /** Nothing is animated while the app is in the background. */
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
        tick()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Choreographer.getInstance().removeFrameCallback(this)
        ticking = false
    }

    @SuppressLint("ClickableViewAccessibility") // The keyboard is handled by the activity.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                pressed = true
                jump()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> pressed = false
        }
        return true
    }

    // ---- Layout ----

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        scale = min(w / WORLD_WIDTH, h / MIN_WORLD_HEIGHT)
        val worldWidth = w / scale
        val worldHeight = h / scale
        val floor = worldHeight * 0.74f
        horizon = floor - worldHeight * 0.2f
        engine.resize(worldWidth, floor, PLAYER_X)
        scenery = Scenery(resources, scale, worldWidth, worldHeight, floor, horizon)
        gridPaint.shader = LinearGradient(0f, horizon, 0f, floor, 0x40BC13FE, 0xB0BC13FE.toInt(), Shader.TileMode.CLAMP)
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        val scenery = scenery ?: return
        canvas.scale(scale, scale)
        canvas.save()
        if (shake > 0) {
            val strength = 9 * shake / SHAKE_TIME
            canvas.translate(sin(shake * 95) * strength, sin(shake * 120) * strength)
        }
        drawScene(canvas, scenery)
        canvas.restore()
        // After a crash the score moves to the game over screen.
        if (engine.phase == Phase.RUNNING || engine.phase == Phase.PAUSED || shake > 0) drawHud(canvas)
    }

    private fun drawScene(canvas: Canvas, scenery: Scenery) {
        val w = engine.width
        val floor = engine.floorY
        rect.set(0f, 0f, w, height / scale)
        canvas.drawBitmap(scenery.backdrop, null, rect, sprite)
        drawStrip(canvas, scenery.farCity, Scenery.CITY_WIDTH, horizon - Scenery.FAR_CITY_HEIGHT, horizon, 0.05f)
        drawStrip(canvas, scenery.nearCity, Scenery.CITY_WIDTH, horizon - Scenery.NEAR_CITY_HEIGHT, horizon, 0.1f)
        drawGrid(canvas, w, floor)
        drawStrip(canvas, scenery.ground, Scenery.GROUND_WIDTH, floor, height / scale, 1f)
        if (engine.phase == Phase.IDLE) return

        for (o in engine.obstacles) drawObstacle(canvas, scenery, o, floor)
        drawJumpButton(canvas, w, floor)
        for (p in engine.particles) {
            fill.color = p.color
            fill.alpha = (p.life * 255).toInt()
            canvas.drawCircle(p.x, p.y, p.size, fill)
        }
        drawPlayer(canvas, scenery, floor)
    }

    /** A repeating picture across the whole width that scrolls at [pace] times the speed of the track. */
    private fun drawStrip(canvas: Canvas, picture: Bitmap, length: Float, top: Float, bottom: Float, pace: Float) {
        var x = -(engine.scroll * pace % length)
        while (x < engine.width) {
            rect.set(x, top, x + length, bottom)
            canvas.drawBitmap(picture, null, rect, sprite)
            x += length
        }
    }

    private fun drawGrid(canvas: Canvas, w: Float, floor: Float) {
        var i = 0
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            gridLines[i++] = x1
            gridLines[i++] = y1
            gridLines[i++] = x2
            gridLines[i++] = y2
        }
        for (row in 0 until GRID_ROWS) {
            val t = row / GRID_ROWS.toFloat()
            val y = horizon + (floor - horizon) * t * t
            line(0f, y, w, y)
        }
        val offset = engine.scroll * 0.5f % 100
        for (column in 0 until GRID_COLUMNS) {
            val x = (column - GRID_COLUMNS / 2) * 100 - offset
            line(w / 2 + x * 0.4f, horizon, w / 2 + x, floor)
        }
        canvas.drawLines(gridLines, gridPaint)
    }

    private fun drawObstacle(canvas: Canvas, scenery: Scenery, o: GameEngine.Obstacle, floor: Float) {
        val tall = o.h > 60
        val picture = (if (tall) scenery.tallBlocks else scenery.lowBlocks)[o.colorIndex]
        val mx = MARGIN * o.w / Scenery.BLOCK_WIDTH
        val my = MARGIN * o.h / (if (tall) Scenery.TALL_BLOCK else Scenery.LOW_BLOCK)
        rect.set(o.x - mx, floor - o.h - my, o.x + o.w + mx, floor + my)
        canvas.drawBitmap(picture, null, rect, sprite)
    }

    private fun drawPlayer(canvas: Canvas, scenery: Scenery, floor: Float) {
        val x = engine.playerX
        val y = engine.playerY
        val air = ((floor - PLAYER_RADIUS - y) / 120f).coerceIn(0f, 1f)
        fill.color = Color.BLACK
        fill.alpha = (150 * (1 - air * 0.7f)).toInt()
        val shadow = 30 - 12 * air
        canvas.drawOval(x - shadow, floor - 3, x + shadow, floor + 5, fill)

        canvas.save()
        canvas.rotate((engine.velocityY * 0.02f).coerceIn(-12f, 12f), x, y)
        val halfWidth = Scenery.PLAYER_WIDTH / 2 + MARGIN
        val feet = y + PLAYER_RADIUS
        rect.set(x - halfWidth, feet - Scenery.PLAYER_HEIGHT - MARGIN, x + halfWidth, feet + MARGIN)
        canvas.drawBitmap(scenery.player, null, rect, sprite)
        canvas.restore()
    }

    private fun drawJumpButton(canvas: Canvas, w: Float, floor: Float) {
        if (engine.phase != Phase.RUNNING) return
        val halfWidth = min(w * 0.38f, 260f)
        val middle = floor + (height / scale - floor) * 0.55f
        rect.set(w / 2 - halfWidth, middle - 42, w / 2 + halfWidth, middle + 42)
        fill.color = if (pressed) JUMP_GREEN else 0xE6052412.toInt()
        canvas.drawRoundRect(rect, 42f, 42f, fill)
        for ((thickness, alpha) in GLOW) {
            buttonLine.strokeWidth = thickness
            buttonLine.alpha = alpha
            canvas.drawRoundRect(rect, 42f, 42f, buttonLine)
        }
        jumpText.color = if (pressed) Color.BLACK else JUMP_GREEN
        canvas.drawText("JUMP", w / 2, middle - (jumpText.ascent() + jumpText.descent()) / 2, jumpText)
    }

    private fun drawHud(canvas: Canvas) {
        val top = topInset / scale
        val middle = engine.width / 2
        canvas.drawText(playerName, 26f, top + 44, nameText)
        canvas.drawText("BEST $highScore", 26f, top + 70, bestText)

        val pop = 1 + 0.25f * scorePop / POP_TIME
        canvas.save()
        canvas.scale(pop, pop, middle, top + 145)
        canvas.drawText(shownScore.toString(), middle, top + 175, scoreText)
        canvas.restore()
        if (bestAtStart in 1 until shownScore) canvas.drawText("NEW BEST!", middle, top + 215, recordText)

        if (showHint && engine.phase == Phase.RUNNING) {
            hintText.alpha = (190 + 65 * sin(clock * 6)).toInt()
            canvas.drawText("TAP ANYWHERE TO JUMP", middle, horizon + 50, hintText)
        }
    }

    private companion object {
        /** An upright phone shows this much of the track. Wider screens show more. */
        const val WORLD_WIDTH = 540f
        const val MIN_WORLD_HEIGHT = 860f
        const val PLAYER_X = 100f

        const val GRID_ROWS = 9
        const val GRID_COLUMNS = 60
        const val POP_TIME = 0.2f
        const val SHAKE_TIME = 0.4f

        const val JUMP_GREEN = 0xFF2BFF6A.toInt()
        val GLOW = listOf(12f to 25, 7f to 45, 3f to 255)
    }
}
