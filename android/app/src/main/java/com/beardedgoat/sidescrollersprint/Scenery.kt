package com.beardedgoat.sidescrollersprint

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.EMBER
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.GOLD
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.OBSTACLE_COLORS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.POISON
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Loads pictures and paints glows around them. All sizes are in world units; [scale] is pixels per unit. */
open class Painter(private val resources: Resources, private val scale: Float) {
    protected val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    protected fun picture(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    /** A picture that is only needed to make another one, so its memory can be used again right away. */
    protected inline fun <T> Bitmap.once(use: (Bitmap) -> T): T = try {
        use(this)
    } finally {
        recycle()
    }

    protected fun bitmap(w: Float, h: Float, draw: Canvas.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap((w * scale).roundToInt(), (h * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { scale(scale, scale) }.draw()
        return bitmap
    }

    protected fun glow(blur: Float) = BlurMaskFilter((blur * scale).coerceAtLeast(0.1f), BlurMaskFilter.Blur.NORMAL)

    protected fun withGlow(id: Int, w: Float, h: Float, color: Int) = picture(id).once { withGlow(it, null, w, h, intArrayOf(color)).single() }

    /**
     * A picture, or [part] of one, with an eerie glow around its outline and [Scenery.MARGIN] around
     * that, once in each colour.
     */
    protected fun withGlow(source: Bitmap, part: Rect?, w: Float, h: Float, colors: IntArray): List<Bitmap> {
        val shape = bitmap(w, h) { drawBitmap(source, part, RectF(0f, 0f, w, h), smooth) }
        // Soft light, then a hard edge.
        val halos = listOf(10f, 3f).map { blur ->
            val offset = IntArray(2)
            shape.extractAlpha(Paint().apply { maskFilter = glow(blur) }, offset) to offset
        }
        val glowing = colors.map { color ->
            bitmap(w + 2 * Scenery.MARGIN, h + 2 * Scenery.MARGIN) {
                scale(1 / this@Painter.scale, 1 / this@Painter.scale) // back to pixels
                val margin = Scenery.MARGIN * this@Painter.scale
                val paint = Paint().apply { this.color = color }
                for ((halo, offset) in halos) {
                    repeat(3) { drawBitmap(halo, margin + offset[0], margin + offset[1], paint) }
                }
                drawBitmap(shape, margin, margin, null)
            }
        }
        shape.recycle()
        for ((halo) in halos) halo.recycle()
        return glowing
    }
}

/**
 * The pictures one act is made of. Glows are slow to blur, so they are painted once per screen
 * size, ahead of time and in the background, and [GameView] only copies them.
 */
class Scenery(
    resources: Resources,
    scale: Float,
    private val worldWidth: Float,
    private val worldHeight: Float,
    private val floor: Float,
    private val horizon: Float,
    val act: Act,
) : Painter(resources, scale) {
    private val look = act.look

    val backdrop = paintBackdrop()
    val farFair = picture(look.far)
    val nearFair = picture(look.near)

    val lowBlocks = picture(look.box).once { withGlow(it, null, BLOCK_WIDTH, LOW_BLOCK, OBSTACLE_COLORS) }
    val tallBlocks = picture(R.drawable.block_tall).once { withGlow(it, null, BLOCK_WIDTH, TALL_BLOCK, OBSTACLE_COLORS) }
    val jackBox = onlyFor(Kind.JACK) { withGlow(R.drawable.jack_box, JACK_BOX_WIDTH, GameEngine.JACK_SHUT, GameEngine.VIOLET) }
    val jack = onlyFor(Kind.JACK) { withGlow(R.drawable.jack, BLOCK_WIDTH, JACK_HEIGHT, GameEngine.VIOLET) }
    val trapeze = onlyFor(Kind.TRAPEZE) { withGlow(R.drawable.trapeze, TRAPEZE_WIDTH, TRAPEZE_HEIGHT, GameEngine.BLOOD) }
    val blade = onlyFor(Kind.BLADE) { withGlow(R.drawable.blade, BLADE_WIDTH, BLADE_HEIGHT, GameEngine.ICE) }
    val hoopFar = onlyFor(Kind.HOOP) { withGlow(R.drawable.hoop_far, HOOP_WIDTH * act.rings, HOOP_HEIGHT * act.rings, EMBER) }
    val hoopNear = onlyFor(Kind.HOOP) { withGlow(R.drawable.hoop_near, HOOP_WIDTH * act.rings, HOOP_HEIGHT * act.rings, EMBER) }
    val weight = onlyFor(Kind.WEIGHT) { withGlow(R.drawable.weight, WEIGHT_SIZE, WEIGHT_SIZE, EMBER) }

    /** Holding his weights up, and throwing one. */
    val strongman = if (act != Act.STRONGMAN) emptyList() else picture(R.drawable.strongman).once { sheet ->
        List(2) { withGlow(sheet, Rect(it * sheet.width / 2, 0, (it + 1) * sheet.width / 2, sheet.height), STRONGMAN_WIDTH, STRONGMAN_HEIGHT, intArrayOf(EMBER)).single() }
    }

    private fun onlyFor(kind: Kind, paint: () -> Bitmap) = if (kind in act.kinds) paint() else null

    /** The sky, the grinning moon and the dark ground under them. */
    private fun paintBackdrop() = bitmap(worldWidth, worldHeight) {
        val x = worldWidth / 2
        val side = max(worldWidth, horizon) // the sky picture is square
        picture(look.sky).once { drawBitmap(it, null, RectF(x - side / 2, horizon - side, x + side / 2, horizon), smooth) }
        if (look.moon != null) drawMoon(look.moon)

        // Darker towards the corners.
        drawPaint(Paint().apply {
            shader = RadialGradient(
                x, worldHeight / 2, hypot(worldWidth, worldHeight) / 2,
                intArrayOf(0, 0, 0xB8000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        })
        drawRect(0f, horizon, worldWidth, worldHeight, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, horizon, 0f, floor, intArrayOf(look.ground.first, look.ground.second, BACKGROUND), null, Shader.TileMode.CLAMP)
        })
    }

    private fun Canvas.drawMoon(moon: Int) {
        // To the right, and on short phones lower down, so it is not behind the score.
        val moonX = worldWidth * 0.71f
        val moonY = if (worldWidth < worldHeight) max(horizon - MOON_HEIGHT, 195 + MOON_RADIUS) else horizon - MOON_HEIGHT
        for (blur in floatArrayOf(60f, 22f)) {
            drawCircle(moonX, moonY, MOON_RADIUS, Paint().apply {
                color = look.moonlight
                maskFilter = glow(blur)
            })
        }
        val r = MOON_RADIUS * 300 / 280 // the picture has a little space around it
        picture(moon).once { drawBitmap(it, null, RectF(moonX - r, moonY - r, moonX + r, moonY + r), smooth) }
        if (act == Act.RINGMASTER) {
            save()
            rotate(14f, moonX, moonY)
            val brim = moonY - r * 0.66f
            picture(R.drawable.moon_hat).once { drawBitmap(it, null, RectF(moonX - r * 0.86f, brim - r * 0.86f, moonX + r * 0.86f, brim + r * 0.12f), smooth) }
            restore()
        }
    }

    companion object {
        // Pictures that repeat sideways, in their own proportions.
        const val FAR_FAIR_WIDTH = 1440f
        const val FAR_FAIR_HEIGHT = 260f
        const val NEAR_FAIR_WIDTH = 1152f
        const val NEAR_FAIR_HEIGHT = 176f
        const val STAGE_WIDTH = 960f
        const val STAGE_HEIGHT = 229f

        const val MOON_RADIUS = 112f

        /** How high the middle of the moon is above the horizon. */
        const val MOON_HEIGHT = 285f

        /** One picture in goat.webp, with the empty space around the goat. */
        const val GOAT_WIDTH = 84f
        const val GOAT_HEIGHT = GOAT_WIDTH * 170 / 150
        const val GOAT_STEPS = 8
        const val GOAT_JUMPS = GOAT_STEPS
        const val GOAT_SLIDES = GOAT_STEPS + 1
        const val GOAT_PICTURES = GOAT_STEPS + 2

        /** How far the goat gets with one round of steps. The scenery's scroll has to be a multiple. */
        const val GOAT_STRIDE = 160f

        const val BLOCK_WIDTH = 40f
        const val LOW_BLOCK = 52f
        const val TALL_BLOCK = 78f

        /** Room for the glow around the goat and the blocks. */
        const val MARGIN = 26f

        const val JACK_BOX_WIDTH = 48f
        const val JACK_HEIGHT = 44f
        const val TRAPEZE_WIDTH = 60f
        const val TRAPEZE_HEIGHT = 130f

        /** Where the bar is in the trapeze picture. */
        const val TRAPEZE_BAR = 24f
        const val BLADE_WIDTH = 110f
        const val BLADE_HEIGHT = 150f
        const val HOOP_WIDTH = 80f
        const val HOOP_HEIGHT = 200f
        const val WEIGHT_SIZE = 52f
        const val STRONGMAN_WIDTH = 160f
        const val STRONGMAN_HEIGHT = STRONGMAN_WIDTH * 230 / 190
        const val TICKET_WIDTH = 38f
        const val TICKET_HEIGHT = TICKET_WIDTH * 28 / 44

        const val BACKGROUND = 0xFF050205.toInt()
    }
}

/** The pictures that every act has in common. */
class Cast(resources: Resources, scale: Float, costume: Costume) : Painter(resources, scale) {
    val stage = picture(R.drawable.stage)
    val curtain = picture(R.drawable.curtain)
    val ticket = withGlow(R.drawable.ticket, Scenery.TICKET_WIDTH, Scenery.TICKET_HEIGHT, GOLD)

    /** The goat's running steps, then its jump and its slide. */
    var goat = dress(costume)

    /** The same pictures in another [costume]. Slow, so do it in the background. */
    fun dress(costume: Costume) = picture(costume.sheet).once { sheet ->
        val w = sheet.width / Scenery.GOAT_PICTURES
        List(Scenery.GOAT_PICTURES) {
            withGlow(sheet, Rect(it * w, 0, (it + 1) * w, sheet.height), Scenery.GOAT_WIDTH, Scenery.GOAT_HEIGHT, intArrayOf(POISON)).single()
        }
    }
}
