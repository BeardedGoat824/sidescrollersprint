package com.beardedgoat.sidescrollersprint

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.Insets
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.BLOOD
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.BONE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.GOLD
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.ICE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PLAYER_RADIUS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.POISON
import com.beardedgoat.sidescrollersprint.GameEngine.Phase
import com.beardedgoat.sidescrollersprint.Scenery.Companion.MARGIN
import java.util.concurrent.Callable
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Draws the game and runs it once per screen refresh. All drawing below is in world units. */
class GameView(context: Context, attrs: AttributeSet? = null) : View(context, attrs), Choreographer.FrameCallback {

    val engine = GameEngine()
    var playerName = ""
        set(value) { field = value; invalidate() }
    var highScore = 0
        set(value) {
            field = value
            bestLabel = context.getString(R.string.best, value)
            invalidate()
        }
    var costume = Costume.RINGLEADER
        set(value) {
            if (field == value) return
            field = value
            val cast = cast ?: return
            painter.execute {
                val goat = cast.dress(value)
                post {
                    cast.goat = goat
                    invalidate()
                }
            }
        }

    var onJump: () -> Unit = {}
    var onAct: (Act) -> Unit = {}
    var onNearMiss: () -> Unit = {}

    /** Space to keep clear of a camera cutout or of Android's own bars, in pixels. */
    var insets: Insets = Insets.NONE
        set(value) { field = value; invalidate() }

    private var scale = 1f
    private var horizon = 0f
    private var cast: Cast? = null

    /** The act on screen. It lags behind the engine's until the curtain is shut. */
    private var scenery: Scenery? = null

    /**
     * Paints the scenery of the acts to come and new costumes, so that a change never makes the game
     * stutter. Its thread ends when it has nothing to do.
     */
    private val painter = ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, LinkedBlockingQueue()).apply { allowCoreThreadTimeOut(true) }
    private val upcoming = HashMap<Act, Future<Scenery>>()
    private var paintScenery: (Act) -> Scenery = { error("no size yet") }

    private var visible = false
    private var ticking = false
    private var lastFrame = 0L

    /** The fingers on jump, the latest last. The first is the one that started the jump, if it is still down. */
    private val jumpFingers = ArrayList<Int>()
    private val slideFingers = ArrayList<Int>()

    // Seconds left of short effects.
    private var shake = 0f
    private var scorePop = 0f
    private var shownScore = 0
    private var bestAtStart = 0
    private var clock = 0f

    /** Seconds since the curtain started to close, or [OPEN] and more when it is out of the way. */
    private var curtain = OPEN
    private var title = ""
    private var number = ""
    private var tip = emptyList<String>()

    private var starting = false
    private var hasJumped = false
    private var hasClearedClown = false
    private var hasClearedBlade = false
    private var popup = ""
    private var popupLeft = 0f
    private var bestLabel = ""
    private val jumpLabel = context.getString(R.string.jump)
    private val slideLabel = context.getString(R.string.slide)
    private val newBest = context.getString(R.string.new_best)
    private val nearMiss = context.getString(R.string.near_miss)
    private val hopHint = context.getString(R.string.hint_hop)
    private val holdHint = context.getString(R.string.hint_hold)
    private val slideHint = context.getString(R.string.hint_slide)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sprite = Paint(Paint.FILTER_BITMAP_FLAG)
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val buttonLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val scoreText = text(84f, BONE, glow = 14f, glowColor = BLOOD)
    private val nameText = text(21f, GOLD, glow = 6f).apply { textAlign = Paint.Align.LEFT }
    private val bestText = text(17f, BONE).apply { textAlign = Paint.Align.LEFT }
    private val recordText = text(24f, POISON, glow = 8f)
    private val hintText = text(25f, BONE, glow = 8f, glowColor = BLOOD)
    private val buttonText = text(34f, POISON).apply { letterSpacing = 0.15f }
    private val numberText = text(28f, GOLD, glow = 8f).apply { letterSpacing = 0.2f }
    private val titleText = text(54f, BONE, glow = 16f, glowColor = BLOOD)
    private val tipText = text(21f, BONE, glow = 6f, glowColor = Color.BLACK)
    private val signBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = GOLD
    }
    private val popupText = text(24f, POISON, glow = 8f)
    private val rope = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFFB08A5A.toInt()
    }
    private val pole = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GameEngine.POLE
        color = 0xFF4A3B2A.toInt()
    }
    private val stripes = Path()
    private val rect = RectF()

    init {
        defaultFocusHighlightEnabled = false
        engine.onAct = ::changeAct
        engine.onJump = {
            hasJumped = true
            // Fingers from before have no say in this jump, such as one that just rests on the screen.
            if (jumpFingers.size > 1) jumpFingers.subList(0, jumpFingers.size - 1).clear()
            onJump()
        }
        engine.onNearMiss = {
            showPopup(nearMiss)
            onNearMiss()
        }
    }

    private fun text(size: Float, color: Int, glow: Float = 0f, glowColor: Int = color) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = resources.getFont(R.font.rye)
            textSize = size
            textAlign = Paint.Align.CENTER
            this.color = color
            if (glow > 0) setShadowLayer(glow, 0f, 0f, glowColor)
        }

    // ---- Running ----

    /** Starts a run. Tests start at a later [act]. */
    fun startRun(act: Act = Act.MIDWAY) {
        shownScore = act.from
        scorePop = 0f
        shake = 0f
        popupLeft = 0f
        bestAtStart = highScore
        hasJumped = act != Act.MIDWAY
        hasClearedClown = act != Act.MIDWAY
        hasClearedBlade = act != Act.MIDWAY
        jumpFingers.clear()
        slideFingers.clear()
        starting = true
        engine.start(act)
        starting = false
        tick()
    }

    private fun changeAct(act: Act) {
        number = context.getString(R.string.act, act.numeral)
        title = context.getString(act.look.title)
        tip = context.getString(act.look.tip).lines()
        if (starting) {
            // The start of a run: the curtain is already shut, and opens sooner.
            curtain = AT_START
            showScenery(act)
        } else {
            curtain = 0f
            if (act == Act.BIG_TOP) showPopup(context.getString(R.string.prize, GameEngine.STRONGMAN_PRIZE))
        }
        onAct(act)
    }

    private fun showPopup(text: String) {
        popup = text
        popupLeft = POPUP_TIME
    }

    fun resumeRun() {
        engine.resume()
        // A thumb that is already on a button counts.
        if (slideFingers.isNotEmpty()) slide() else if (jumpFingers.isNotEmpty()) jump()
        tick()
    }

    fun quitRun() {
        engine.quit()
        curtain = OPEN
        showScenery(Act.MIDWAY)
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
        popupLeft = max(0f, popupLeft - seconds)
        if (engine.phase == Phase.RUNNING && curtain < OPEN) {
            curtain += seconds
            if (curtain >= CLOSED && scenery?.act != engine.act) showScenery(engine.act)
        }
        val wasRunning = engine.phase == Phase.RUNNING
        engine.update(seconds)
        if (engine.score != shownScore) {
            shownScore = engine.score
            scorePop = POP_TIME
        }
        for (o in engine.obstacles) if (o.passed) {
            if (o.kind == Kind.CLOWN) hasClearedClown = true
            if (o.kind == Kind.BLADE) hasClearedBlade = true
        }
        if (wasRunning && engine.phase == Phase.GAME_OVER && ValueAnimator.areAnimatorsEnabled()) shake = SHAKE_TIME
    }

    fun jump() = engine.jump()

    fun release() = engine.release()

    fun slide() = engine.slide()

    fun standUp() = engine.standUp()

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
        if (event.actionMasked == MotionEvent.ACTION_DOWN) { // the first finger, so there can't be any others
            jumpFingers.clear()
            slideFingers.clear()
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                if (isSlide(event.getX(i), event.getY(i))) {
                    slideFingers += event.getPointerId(i)
                    slide()
                } else {
                    jumpFingers += event.getPointerId(i)
                    jump()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> letGo(event.getPointerId(event.actionIndex))
            MotionEvent.ACTION_CANCEL -> {
                jumpFingers.clear()
                slideFingers.clear()
                release()
                standUp()
            }
        }
        return true
    }

    /** The left half of the stage front slides, everything else jumps. In pixels. */
    private fun isSlide(x: Float, y: Float) = x < width / 2f && y > engine.floorY * scale

    /** Ends the jump or the slide, unless another finger holds it too. */
    private fun letGo(finger: Int) {
        if (jumpFingers.remove(finger) && jumpFingers.isEmpty()) release()
        if (slideFingers.remove(finger) && slideFingers.isEmpty()) standUp()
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
        val (scale, horizon) = scale to horizon // as they are now, for the background thread
        paintScenery = { Scenery(resources, scale, worldWidth, worldHeight, floor, horizon, it) }
        upcoming.clear()
        val act = scenery?.act ?: Act.MIDWAY
        prepare(act) // while this thread paints the rest
        cast = Cast(resources, scale, costume)
        showScenery(act)
    }

    /** Changes the scenery to that of [act], and starts painting that of the next. */
    private fun showScenery(act: Act) {
        if (cast == null) return
        prepare(act)
        scenery = upcoming.getValue(act).get()
        // Keep the first act for the next run, and let go of the others.
        upcoming.keys.retainAll { it == act || it == act.next || it == Act.MIDWAY }
        act.next?.let(::prepare)
        val (far, near) = act.look.stripes
        stripePaint.shader = LinearGradient(0f, horizon, 0f, engine.floorY, far, near, Shader.TileMode.CLAMP)
    }

    private fun prepare(act: Act) {
        val paint = paintScenery
        upcoming.getOrPut(act) { painter.submit(Callable { paint(act) }) }
    }

    // ---- Drawing ----

    override fun onDraw(canvas: Canvas) {
        val scenery = scenery ?: return
        val cast = cast ?: return
        canvas.scale(scale, scale)
        canvas.save()
        if (shake > 0) {
            val strength = 9 * shake / SHAKE_TIME
            canvas.translate(sin(shake * 95) * strength, sin(shake * 120) * strength)
        }
        drawScene(canvas, scenery, cast)
        canvas.restore()
        // After a crash the score moves to the game over screen.
        if (engine.phase == Phase.RUNNING || engine.phase == Phase.PAUSED || shake > 0) drawHud(canvas, cast)
    }

    private fun drawScene(canvas: Canvas, scenery: Scenery, cast: Cast) {
        val w = engine.width
        val floor = engine.floorY
        rect.set(0f, 0f, w, height / scale)
        canvas.drawBitmap(scenery.backdrop, null, rect, sprite)
        drawStrip(canvas, scenery.farFair, Scenery.FAR_FAIR_WIDTH, horizon - Scenery.FAR_FAIR_HEIGHT, horizon, 0.05f)
        drawStrip(canvas, scenery.nearFair, Scenery.NEAR_FAIR_WIDTH, horizon - Scenery.NEAR_FAIR_HEIGHT, horizon, 0.08f)
        drawStripes(canvas, w, floor)
        val playing = engine.phase != Phase.IDLE
        if (playing) {
            drawStrongman(canvas, scenery, w, floor)
            drawCurtain(canvas, cast, w, floor)
        }
        drawStrip(canvas, cast.stage, Scenery.STAGE_WIDTH, floor, floor + Scenery.STAGE_HEIGHT, 1f)
        if (!playing) return

        for (o in engine.obstacles) drawObstacle(canvas, scenery, o, floor)
        for (t in engine.ticketsInSight) drawTicket(canvas, cast, t)
        drawButtons(canvas, w, floor)
        for (p in engine.particles) {
            fill.color = p.color
            fill.alpha = (p.life * 255).toInt()
            canvas.drawCircle(p.x, p.y, p.size, fill)
        }
        drawPlayer(canvas, cast, floor)
        // The near side of a ring goes in front of the goat that jumps through it.
        for (o in engine.obstacles) if (o.kind == Kind.HOOP) scenery.hoopNear?.let { drawHoop(canvas, it, o, floor) }
        if (popupLeft > 0) {
            popupText.alpha = (255 * min(1f, popupLeft / 0.25f)).toInt()
            canvas.drawText(popup, max(engine.playerX, 24 + popupText.measureText(popup) / 2), engine.playerY - 80 - 40 * (1 - popupLeft / POPUP_TIME), popupText)
        }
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

    /** Circus stripes on the ground that run towards you as the goat runs past. */
    private fun drawStripes(canvas: Canvas, w: Float, floor: Float) {
        val offset = engine.scroll * 0.5f % (2 * STRIPE)
        val farEdge = w / 2 / STRIPE_FAR // stripes are narrower at the horizon, so more of them fit
        stripes.rewind()
        var x = -(ceil(farEdge / (2 * STRIPE)) * 2 * STRIPE) - offset
        while (x < farEdge) {
            stripes.moveTo(w / 2 + x * STRIPE_FAR, horizon)
            stripes.lineTo(w / 2 + (x + STRIPE) * STRIPE_FAR, horizon)
            stripes.lineTo(w / 2 + x + STRIPE, floor)
            stripes.lineTo(w / 2 + x, floor)
            stripes.close()
            x += 2 * STRIPE
        }
        canvas.drawPath(stripes, stripePaint)
    }

    /** Copies a picture made with a glow, whose own edges go at [left], [top], [right] and [bottom]. */
    private fun drawGlowing(canvas: Canvas, picture: Bitmap, w: Float, h: Float, left: Float, top: Float, right: Float, bottom: Float) {
        val mx = MARGIN * (right - left) / w
        val my = MARGIN * (bottom - top) / h
        rect.set(left - mx, top - my, right + mx, bottom + my)
        canvas.drawBitmap(picture, null, rect, sprite)
    }

    private fun drawObstacle(canvas: Canvas, scenery: Scenery, o: GameEngine.Obstacle, floor: Float) {
        when (o.kind) {
            Kind.BOX, Kind.TWINS -> drawGlowing(canvas, scenery.lowBlocks[o.colorIndex], Scenery.BLOCK_WIDTH, Scenery.LOW_BLOCK, o.x, floor - o.h, o.x + o.w, floor)
            Kind.CLOWN -> drawGlowing(canvas, scenery.tallBlocks[o.colorIndex], Scenery.BLOCK_WIDTH, Scenery.TALL_BLOCK, o.x, floor - o.h, o.x + o.w, floor)
            Kind.JACK -> drawJack(canvas, scenery, o, floor)
            Kind.TRAPEZE -> drawTrapeze(canvas, scenery, o, floor)
            Kind.BLADE -> drawBlade(canvas, scenery, o, floor)
            Kind.HOOP -> {
                canvas.drawLine(o.middle, 0f, o.middle, floor - 172 * o.size, rope)
                scenery.hoopFar?.let { drawHoop(canvas, it, o, floor) }
            }
            Kind.WEIGHT -> scenery.weight?.let {
                val r = o.w / 2
                canvas.save()
                canvas.rotate(Math.toDegrees(((o.middle - engine.width) / r).toDouble()).toFloat(), o.middle, floor - r)
                drawGlowing(canvas, it, Scenery.WEIGHT_SIZE, Scenery.WEIGHT_SIZE, o.x, floor - o.h, o.x + o.w, floor)
                canvas.restore()
            }
        }
    }

    private fun drawJack(canvas: Canvas, scenery: Scenery, o: GameEngine.Obstacle, floor: Float) {
        val lid = floor - GameEngine.JACK_SHUT
        if (o.popped > 0) scenery.jack?.let {
            canvas.save()
            canvas.clipRect(o.x - MARGIN, 0f, o.x + o.w + MARGIN, lid + 8)
            drawGlowing(canvas, it, Scenery.BLOCK_WIDTH, Scenery.JACK_HEIGHT, o.x, floor - o.h - 4, o.x + o.w, floor - o.h - 4 + Scenery.JACK_HEIGHT)
            canvas.restore()
        }
        scenery.jackBox?.let {
            canvas.save()
            // It trembles while it is shut, for those who look closely.
            if (o.popped == 0f) canvas.rotate(1.8f * sin(o.age * 34), o.middle, floor)
            drawGlowing(canvas, it, Scenery.JACK_BOX_WIDTH, GameEngine.JACK_SHUT, o.x, lid, o.x + Scenery.JACK_BOX_WIDTH, floor)
            canvas.restore()
        }
    }

    private fun drawTrapeze(canvas: Canvas, scenery: Scenery, o: GameEngine.Obstacle, floor: Float) {
        val picture = scenery.trapeze ?: return
        val hands = floor - GameEngine.TRAPEZE_BOTTOM
        val top = hands - Scenery.TRAPEZE_HEIGHT
        canvas.save()
        canvas.rotate(-Math.toDegrees(atan(o.swing / ROPE).toDouble()).toFloat(), o.middle, hands - ROPE)
        for (side in -1..1 step 2) canvas.drawLine(o.middle + side * 26, top + Scenery.TRAPEZE_BAR, o.middle + side * 26, OFF_SCREEN, rope)
        val half = Scenery.TRAPEZE_WIDTH / 2
        drawGlowing(canvas, picture, Scenery.TRAPEZE_WIDTH, Scenery.TRAPEZE_HEIGHT, o.middle - half, top, o.middle + half, hands)
        canvas.restore()
    }

    private fun drawBlade(canvas: Canvas, scenery: Scenery, o: GameEngine.Obstacle, floor: Float) {
        val picture = scenery.blade ?: return
        val edge = floor - GameEngine.BLADE_BOTTOM
        val top = edge - Scenery.BLADE_HEIGHT
        canvas.save()
        canvas.rotate(-Math.toDegrees(atan(o.swing / ROPE).toDouble()).toFloat(), o.middle, edge - ROPE)
        canvas.drawLine(o.middle, top + 4, o.middle, OFF_SCREEN, pole)
        val half = Scenery.BLADE_WIDTH / 2
        drawGlowing(canvas, picture, Scenery.BLADE_WIDTH, Scenery.BLADE_HEIGHT, o.middle - half, top, o.middle + half, edge)
        canvas.restore()
    }

    private fun drawHoop(canvas: Canvas, picture: Bitmap, o: GameEngine.Obstacle, floor: Float) {
        val w = Scenery.HOOP_WIDTH * o.size
        val h = Scenery.HOOP_HEIGHT * o.size
        drawGlowing(canvas, picture, w, h, o.middle - w / 2, floor - h, o.middle + w / 2, floor)
    }

    private fun drawTicket(canvas: Canvas, cast: Cast, t: GameEngine.Ticket) {
        // Turns slowly on the spot, but never edge on, so it is always easy to see.
        val half = Scenery.TICKET_WIDTH / 2 * (0.8f + 0.2f * cos(clock * 5 + t.y))
        val y = t.y + 3 * sin(clock * 4 + t.y)
        drawGlowing(canvas, cast.ticket, Scenery.TICKET_WIDTH, Scenery.TICKET_HEIGHT, t.x - half, y - Scenery.TICKET_HEIGHT / 2, t.x + half, y + Scenery.TICKET_HEIGHT / 2)
    }

    /** He stands at the edge of the stage and lets go of a weight whenever one rolls in. */
    private fun drawStrongman(canvas: Canvas, scenery: Scenery, w: Float, floor: Float) {
        if (scenery.strongman.isEmpty()) return
        val throwing = engine.obstacles.any { it.x < w && it.x > w - THROWN }
        val x = w - 118 + if (throwing) -8f else 0f
        val y = floor + 2 + if (throwing) 0f else 3 * sin(clock * 5)
        drawGlowing(
            canvas, scenery.strongman[if (throwing) 1 else 0], Scenery.STRONGMAN_WIDTH, Scenery.STRONGMAN_HEIGHT,
            x, y - Scenery.STRONGMAN_HEIGHT, x + Scenery.STRONGMAN_WIDTH, y,
        )
    }

    /** Falls between two acts, behind the goat, with the name of the next one on it. */
    private fun drawCurtain(canvas: Canvas, cast: Cast, w: Float, floor: Float) {
        if (curtain >= OPEN) return
        val shut = when {
            curtain < CLOSED -> curtain / CLOSED
            curtain < OPENING -> 1f
            else -> 1 - (curtain - OPENING) / (OPEN - OPENING)
        }.let { it * it * (3 - 2 * it) } // starts and stops gently
        val half = w / 2 + 8
        for (side in 0..1) {
            canvas.save()
            if (side == 1) canvas.scale(-1f, 1f, w / 2, 0f)
            rect.set(-half * (1 - shut), 0f, half * shut, floor)
            canvas.drawBitmap(cast.curtain, null, rect, sprite)
            canvas.restore()
        }
        val alpha = (255 * ((shut - 0.7f) / 0.3f).coerceIn(0f, 1f)).toInt()
        if (alpha == 0) return
        for (paint in listOf(numberText, titleText, tipText, signBorder)) paint.alpha = alpha
        val y = floor * 0.42f
        titleText.textSize = 54f
        titleText.textSize *= min(1f, (w - 100) / titleText.measureText(title))
        // A sign, so that the gold edges of the curtain don't run through the words.
        val halfSign = max(titleText.measureText(title), tip.maxOf(tipText::measureText)) / 2 + 28
        rect.set(w / 2 - halfSign, y - 112, w / 2 + halfSign, y + 60 + tip.size * 30)
        fill.color = 0xFF14060C.toInt()
        fill.alpha = alpha
        canvas.drawRoundRect(rect, 14f, 14f, fill)
        rect.inset(6f, 6f)
        canvas.drawRoundRect(rect, 10f, 10f, signBorder)
        canvas.drawText(number, w / 2, y - 62, numberText)
        canvas.drawText(title, w / 2, y, titleText)
        for ((i, line) in tip.withIndex()) canvas.drawText(line, w / 2, y + 52 + i * 30, tipText)
    }

    private fun drawPlayer(canvas: Canvas, cast: Cast, floor: Float) {
        val x = engine.playerX
        val y = engine.playerY
        val air = ((floor - PLAYER_RADIUS - y) / 120f).coerceIn(0f, 1f)
        fill.color = Color.BLACK
        fill.alpha = (150 * (1 - air * 0.7f)).toInt()
        val shadow = if (engine.sliding) 42f else 30 - 12 * air
        canvas.drawOval(x - shadow, floor - 3, x + shadow, floor + 5, fill)

        canvas.save()
        canvas.rotate((engine.velocityY * 0.02f).coerceIn(-12f, 12f), x, y)
        val halfWidth = Scenery.GOAT_WIDTH / 2 + MARGIN
        val feet = y + PLAYER_RADIUS + 1
        rect.set(x - halfWidth, feet - Scenery.GOAT_HEIGHT - MARGIN, x + halfWidth, feet + MARGIN)
        // The steps follow the track, so the hooves keep up as the run gets faster.
        val step = (engine.scroll / Scenery.GOAT_STRIDE * Scenery.GOAT_STEPS).toInt() % Scenery.GOAT_STEPS
        val pose = if (engine.sliding) Scenery.GOAT_SLIDES else if (engine.grounded) step else Scenery.GOAT_JUMPS
        canvas.drawBitmap(cast.goat[pose], null, rect, sprite)
        canvas.restore()
    }

    private fun drawButtons(canvas: Canvas, w: Float, floor: Float) {
        if (engine.phase != Phase.RUNNING) return
        val left = insets.left / scale
        val right = w - insets.right / scale
        val each = min(min(w / 2 - left, right - w / 2) - BUTTON_EDGE - BUTTON_GAP / 2, 260f)
        val middle = floor + ((height - insets.bottom) / scale - floor) * 0.55f
        // The first blade is close: the button to press blinks.
        val blink = slideFingers.isEmpty() && hint() == slideHint && sin(clock * 20) > 0
        drawButton(canvas, slideLabel, ICE, 0xE6082129.toInt(), slideFingers.isNotEmpty() || blink, w / 2 - BUTTON_GAP / 2 - each, middle, each)
        drawButton(canvas, jumpLabel, POISON, 0xE6142108.toInt(), jumpFingers.isNotEmpty(), w / 2 + BUTTON_GAP / 2, middle, each)
    }

    private fun drawButton(canvas: Canvas, label: String, color: Int, dark: Int, pressed: Boolean, left: Float, middle: Float, w: Float) {
        rect.set(left, middle - 42, left + w, middle + 42)
        fill.color = if (pressed) color else dark
        canvas.drawRoundRect(rect, 42f, 42f, fill)
        for ((thickness, alpha) in GLOW) {
            buttonLine.color = color
            buttonLine.strokeWidth = thickness
            buttonLine.alpha = alpha
            canvas.drawRoundRect(rect, 42f, 42f, buttonLine)
        }
        buttonText.color = if (pressed) Color.BLACK else color
        canvas.drawText(label, left + w / 2, middle - (buttonText.ascent() + buttonText.descent()) / 2, buttonText)
    }

    private fun drawHud(canvas: Canvas, cast: Cast) {
        val top = insets.top / scale
        val left = insets.left / scale + 26
        val middle = engine.width / 2
        canvas.drawText(playerName, left, top + 44, nameText)
        canvas.drawText(bestLabel, left, top + 70, bestText)
        drawGlowing(canvas, cast.ticket, Scenery.TICKET_WIDTH, Scenery.TICKET_HEIGHT, left, top + 82, left + 30, top + 101)
        canvas.drawText(engine.tickets.toString(), left + 38, top + 98, bestText)

        val pop = 1 + 0.25f * scorePop / POP_TIME
        canvas.save()
        canvas.scale(pop, pop, middle, top + 145)
        canvas.drawText(shownScore.toString(), middle, top + 175, scoreText)
        canvas.restore()
        if (bestAtStart in 1 until shownScore) canvas.drawText(newBest, middle, top + 215, recordText)
        if (engine.phase == Phase.RUNNING) hint()?.let {
            hintText.alpha = (190 + 65 * sin(clock * 6)).toInt()
            canvas.drawText(it, middle, horizon + 50, hintText)
        }
    }

    /** What to do, until the player has shown they know. */
    private fun hint(): String? {
        if (!hasJumped && curtain >= OPENING) return hopHint
        return when (engine.obstacles.find { !it.passed }?.kind) {
            Kind.CLOWN -> if (hasClearedClown) null else holdHint
            Kind.BLADE -> if (hasClearedBlade) null else slideHint
            else -> null
        }
    }

    private companion object {
        /** An upright phone shows this much of the track. Wider screens show more. */
        const val WORLD_WIDTH = 540f
        const val MIN_WORLD_HEIGHT = 860f
        const val PLAYER_X = 100f

        /** How wide a stripe is at the goat's feet, and how much narrower at the horizon. */
        const val STRIPE = 100f
        const val STRIPE_FAR = 0.4f

        const val BUTTON_EDGE = 22f
        const val BUTTON_GAP = 18f

        const val POP_TIME = 0.2f
        const val SHAKE_TIME = 0.4f
        const val POPUP_TIME = 0.9f

        /** The strongman looks after a weight until it is this far from the edge. */
        const val THROWN = 180f

        /** The curtain has closed, starts to open and is open again after this many seconds. */
        const val CLOSED = 0.4f
        const val OPENING = 1.6f
        const val OPEN = 2.05f

        /** A run starts with the curtain already shut. */
        const val AT_START = 0.9f

        /** How far above their ends the acrobats' ropes and the blades' poles are fixed, to swing from there. */
        const val ROPE = 420f

        /** They are drawn up to here, above the top of the screen. */
        const val OFF_SCREEN = -100f

        val GLOW = listOf(12f to 25, 7f to 45, 3f to 255)
    }
}
