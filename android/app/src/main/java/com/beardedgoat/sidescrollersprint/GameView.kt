package com.beardedgoat.sidescrollersprint

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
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
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.OBSTACLE_COLORS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PINK
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PLAYER_RADIUS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PURPLE
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws the game and runs it once per screen refresh. All drawing below is in world units. */
class GameView(context: Context, attrs: AttributeSet? = null) : View(context, attrs), Choreographer.FrameCallback {

    val engine = GameEngine()
    var playerName = ""
        set(value) { field = value; invalidate() }
    var highScore = 0
        set(value) { field = value; invalidate() }

    /** Space to keep clear of a camera cutout, in pixels. */
    var leftInset = 0
        set(value) { if (field != value) { field = value; layoutWorld() } }

    private var scale = 1f
    private var lastFrame = 0L
    private var ticking = false
    private var pressed = false

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sprite = Paint(Paint.FILTER_BITMAP_FLAG)
    private val sky = Paint()
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PURPLE
        alpha = 102
        strokeWidth = 2f
    }
    private val black = resources.getFont(R.font.orbitron_black)
    private val nameText = text(R.font.orbitron_bold, 24f, CYAN, glow = 5f)
    private val scoreText = text(R.font.orbitron_bold, 24f, PINK, glow = 5f)
    private val highText = text(R.font.orbitron_regular, 16f, Color.WHITE, glow = 0f)
    private val jumpText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = black
        textSize = 24f
        letterSpacing = 0.15f
        textAlign = Paint.Align.CENTER
        color = Color.BLACK
    }

    // Glows are slow to blur, so they are painted once into bitmaps whenever the size changes.
    private var playerSprite: Bitmap? = null
    private var sunSprite: Bitmap? = null
    private var blockGlows: List<Bitmap> = emptyList()
    private var gridLines = FloatArray(0)
    private val rect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
    }

    private fun text(font: Int, size: Float, color: Int, glow: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(font)
        textSize = size
        this.color = color
        if (glow > 0) setShadowLayer(glow, 0f, 0f, color)
    }

    // ---- Running ----

    fun startRun() {
        engine.start()
        tick()
    }

    fun resumeRun() {
        engine.resume()
        tick()
    }

    private fun tick() {
        invalidate()
        if (ticking) return
        ticking = true
        lastFrame = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        ticking = false
        if (engine.phase != Phase.RUNNING) return
        if (lastFrame != 0L) engine.update((frameTimeNanos - lastFrame) / 1e9f)
        lastFrame = frameTimeNanos
        invalidate()
        ticking = true
        Choreographer.getInstance().postFrameCallback(this)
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
                engine.jump()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> pressed = false
        }
        return true
    }

    // ---- Layout ----

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = layoutWorld()

    private fun layoutWorld() {
        if (width == 0 || height == 0) return
        scale = min(height / (WORLD_HEIGHT + GROUND_HEIGHT), width / MIN_WORLD_WIDTH)
        val w = width / scale
        val h = height / scale - GROUND_HEIGHT
        engine.resize(w, h, 80f + leftInset / scale)

        sky.shader = LinearGradient(0f, 0f, 0f, h, BACKGROUND, HORIZON, Shader.TileMode.CLAMP)
        sunSprite = drawSun()
        playerSprite = drawPlayer()
        blockGlows = OBSTACLE_COLORS.map { drawBlockGlow(it) }
        invalidate()
    }

    /** A bitmap [w] x [h] world units in size that can be drawn on in world units. */
    private fun bitmap(w: Float, h: Float, draw: Canvas.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap((w * scale).roundToInt(), (h * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { scale(scale, scale) }.draw()
        return bitmap
    }

    /** The same softness as a web canvas shadowBlur of [blur] world units. */
    private fun glowFilter(blur: Float): BlurMaskFilter {
        val sigma = blur / 2 * scale
        return BlurMaskFilter(((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.1f), BlurMaskFilter.Blur.NORMAL)
    }

    private fun drawSun() = bitmap(SUN_SPRITE, SUN_SPRITE) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUN }
        val c = SUN_SPRITE / 2
        paint.maskFilter = glowFilter(40f)
        drawCircle(c, c, 60f, paint)
        paint.maskFilter = null
        drawCircle(c, c, 60f, paint)
        paint.color = HORIZON
        for (i in 0 until 10) {
            val y = c - 20 + i * 8
            drawRect(c - 65, y, c + 65, y + 3, paint)
        }
    }

    private fun drawPlayer(): Bitmap {
        val face = BitmapFactory.decodeResource(resources, R.drawable.player)
        val size = PLAYER_RADIUS * 2
        val picture = bitmap(size, size) { drawBitmap(face, null, RectF(0f, 0f, size, size), sprite) }
        val offset = IntArray(2)
        val glow = picture.extractAlpha(Paint().apply { maskFilter = glowFilter(20f) }, offset)
        return bitmap(size + 2 * PLAYER_MARGIN, size + 2 * PLAYER_MARGIN) {
            scale(1 / this@GameView.scale, 1 / this@GameView.scale) // back to pixels
            val margin = PLAYER_MARGIN * this@GameView.scale
            drawBitmap(glow, margin + offset[0], margin + offset[1], Paint().apply { color = CYAN })
            drawBitmap(picture, margin, margin, null)
        }
    }

    private fun drawBlockGlow(color: Int) = bitmap(GLOW_W + 2 * GLOW_MARGIN, GLOW_H + 2 * GLOW_MARGIN) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            maskFilter = glowFilter(15f)
        }
        drawRect(GLOW_MARGIN, GLOW_MARGIN, GLOW_MARGIN + GLOW_W, GLOW_MARGIN + GLOW_H, paint)
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        canvas.scale(scale, scale)
        val w = engine.width
        val floor = engine.floorY
        drawBackground(canvas, w, floor)
        if (engine.phase == Phase.IDLE) {
            drawGround(canvas, w, floor)
            return
        }

        for (o in engine.obstacles) drawObstacle(canvas, o, floor)
        for (p in engine.particles) {
            fill.color = p.color
            fill.alpha = (p.life * 255).toInt()
            canvas.drawCircle(p.x, p.y, p.size, fill)
        }
        drawGround(canvas, w, floor)
        playerSprite?.let {
            val r = PLAYER_RADIUS + PLAYER_MARGIN
            rect.set(engine.playerX - r, engine.playerY - r, engine.playerX + r, engine.playerY + r)
            canvas.drawBitmap(it, null, rect, sprite)
        }

        val left = 20f + leftInset / scale
        canvas.drawText(playerName, left, 35f, nameText)
        canvas.drawText("SCORE: ${engine.score}", left, 70f, scoreText)
        canvas.drawText("HIGH: $highScore", left, 95f, highText)
    }

    private fun drawBackground(canvas: Canvas, w: Float, h: Float) {
        canvas.drawRect(0f, 0f, w, h, sky)
        sunSprite?.let {
            rect.set(w * 0.7f - SUN_SPRITE / 2, h * 0.4f - SUN_SPRITE / 2, w * 0.7f + SUN_SPRITE / 2, h * 0.4f + SUN_SPRITE / 2)
            canvas.drawBitmap(it, null, rect, sprite)
        }

        val horizon = h * 0.6f
        var i = 0
        while (true) {
            val y = horizon + i * i * 3 + 10
            if (y > h) break
            canvas.drawLine(0f, y, w, y, gridPaint)
            i++
        }

        val offset = (engine.scroll * 0.5f) % 100
        if (gridLines.isEmpty()) gridLines = FloatArray(30 * 4)
        for (n in 0 until 30) {
            val x = (n - 10) * 100 - offset
            gridLines[n * 4] = x + w / 2
            gridLines[n * 4 + 1] = horizon
            gridLines[n * 4 + 2] = x * 4
            gridLines[n * 4 + 3] = h
        }
        canvas.drawLines(gridLines, gridPaint)
    }

    private fun drawObstacle(canvas: Canvas, o: GameEngine.Obstacle, floor: Float) {
        val top = floor - o.h
        // The glow was painted around a typical block; stretch it to fit this one.
        val mx = GLOW_MARGIN * o.w / GLOW_W
        val my = GLOW_MARGIN * o.h / GLOW_H
        blockGlows.getOrNull(o.colorIndex)?.let {
            rect.set(o.x - mx, top - my, o.x + o.w + mx, floor + my)
            canvas.drawBitmap(it, null, rect, sprite)
        }
        fill.color = OBSTACLE_COLORS[o.colorIndex]
        canvas.drawRect(o.x, top, o.x + o.w, floor, fill)
        fill.color = 0x80FFFFFF.toInt()
        canvas.drawRect(o.x, top, o.x + 5, floor, fill)
    }

    /** The purple ground line with the green JUMP button under it. */
    private fun drawGround(canvas: Canvas, w: Float, floor: Float) {
        fill.color = BACKGROUND
        canvas.drawRect(0f, floor, w, floor + GROUND_HEIGHT + 1, fill)
        fill.color = PURPLE
        canvas.drawRect(0f, floor, w, floor + 4, fill)
        if (engine.phase != Phase.RUNNING) return

        val shrink = if (pressed) 1.5f else 0f
        val halfWidth = min(w * 0.3f, 240f) - shrink * 3
        rect.set(w / 2 - halfWidth, floor + 11 + shrink, w / 2 + halfWidth, floor + GROUND_HEIGHT - 5 - shrink)
        fill.color = BUTTON_EDGE
        canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, fill)
        rect.inset(4f, 4f)
        fill.color = Color.GREEN
        canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, fill)
        canvas.drawText("JUMP", w / 2, rect.centerY() - (jumpText.ascent() + jumpText.descent()) / 2, jumpText)
    }

    private companion object {
        /** Height of the play area, the same as the web version's canvas. */
        const val WORLD_HEIGHT = 350f
        const val GROUND_HEIGHT = 56f

        /** On squarer screens the world is zoomed out so there is always time to react. */
        const val MIN_WORLD_WIDTH = 700f

        const val SUN_SPRITE = 260f
        const val PLAYER_MARGIN = 30f
        const val GLOW_W = 40f
        const val GLOW_H = 60f
        const val GLOW_MARGIN = 24f

        const val BACKGROUND = 0xFF050011.toInt()
        const val HORIZON = 0xFF2A003B.toInt()
        const val SUN = 0xFFFF0080.toInt()
        const val BUTTON_EDGE = 0xFF005E24.toInt()
    }
}
