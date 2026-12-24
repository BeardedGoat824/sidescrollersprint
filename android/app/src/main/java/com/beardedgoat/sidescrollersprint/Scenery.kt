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
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.OBSTACLE_COLORS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.POISON
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The pictures the game is made of. Glows are slow to blur, so they are painted once per screen
 * size and [GameView] only copies them. All sizes are in world units; [scale] is pixels per unit.
 */
class Scenery(
    private val resources: Resources,
    private val scale: Float,
    private val worldWidth: Float,
    private val worldHeight: Float,
    private val floor: Float,
    private val horizon: Float,
) {
    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    val backdrop = paintBackdrop()
    val farFair = picture(R.drawable.fair_far)
    val nearFair = picture(R.drawable.fair_near)
    val stage = picture(R.drawable.stage)
    /** The goat's running steps, and then its jump. */
    val goat = picture(R.drawable.goat).let { sheet ->
        val w = sheet.width / (GOAT_STEPS + 1)
        List(GOAT_STEPS + 1) {
            withGlow(sheet, Rect(it * w, 0, (it + 1) * w, sheet.height), GOAT_WIDTH, GOAT_HEIGHT, intArrayOf(POISON)).single()
        }
    }
    val lowBlocks = withGlow(picture(R.drawable.block_low), null, BLOCK_WIDTH, LOW_BLOCK, OBSTACLE_COLORS)
    val tallBlocks = withGlow(picture(R.drawable.block_tall), null, BLOCK_WIDTH, TALL_BLOCK, OBSTACLE_COLORS)

    private fun picture(id: Int): Bitmap =
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })

    private fun bitmap(w: Float, h: Float, draw: Canvas.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap((w * scale).roundToInt(), (h * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { scale(scale, scale) }.draw()
        return bitmap
    }

    private fun glow(blur: Float) = BlurMaskFilter((blur * scale).coerceAtLeast(0.1f), BlurMaskFilter.Blur.NORMAL)

    private fun fade(top: Float, bottom: Float, vararg colors: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, top, 0f, bottom, colors, null, Shader.TileMode.CLAMP)
    }

    /** The night sky, the grinning moon and the dark ground under them. */
    private fun paintBackdrop() = bitmap(worldWidth, worldHeight) {
        val x = worldWidth / 2
        val side = max(worldWidth, horizon) // the sky picture is square
        drawBitmap(picture(R.drawable.sky), null, RectF(x - side / 2, horizon - side, x + side / 2, horizon), smooth)

        // To the right, and on short phones lower down, so it is not behind the score.
        val moonX = worldWidth * 0.71f
        val moonY = if (worldWidth < worldHeight) max(horizon - MOON_HEIGHT, 195 + MOON_RADIUS) else horizon - MOON_HEIGHT
        for (blur in floatArrayOf(60f, 22f)) {
            drawCircle(moonX, moonY, MOON_RADIUS, Paint().apply {
                color = MOONLIGHT
                maskFilter = glow(blur)
            })
        }
        val r = MOON_RADIUS * 300 / 280 // the picture has a little space around it
        drawBitmap(picture(R.drawable.moon), null, RectF(moonX - r, moonY - r, moonX + r, moonY + r), smooth)

        // Darker towards the corners.
        drawPaint(Paint().apply {
            shader = RadialGradient(
                x, worldHeight / 2, hypot(worldWidth, worldHeight) / 2,
                intArrayOf(0, 0, 0xB8000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        })
        drawRect(0f, horizon, worldWidth, worldHeight, fade(horizon, floor, 0xFF1C0710.toInt(), 0xFF0E0409.toInt(), BACKGROUND))
    }

    /**
     * A picture, or [part] of one, with an eerie glow around its outline and [MARGIN] around that,
     * once in each colour.
     */
    private fun withGlow(source: Bitmap, part: Rect?, w: Float, h: Float, colors: IntArray): List<Bitmap> {
        val shape = bitmap(w, h) { drawBitmap(source, part, RectF(0f, 0f, w, h), smooth) }
        // Soft light, then a hard edge.
        val halos = listOf(10f, 3f).map { blur ->
            val offset = IntArray(2)
            shape.extractAlpha(Paint().apply { maskFilter = glow(blur) }, offset) to offset
        }
        return colors.map { color ->
            bitmap(w + 2 * MARGIN, h + 2 * MARGIN) {
                scale(1 / this@Scenery.scale, 1 / this@Scenery.scale) // back to pixels
                val margin = MARGIN * this@Scenery.scale
                val paint = Paint().apply { this.color = color }
                for ((halo, offset) in halos) {
                    repeat(3) { drawBitmap(halo, margin + offset[0], margin + offset[1], paint) }
                }
                drawBitmap(shape, margin, margin, null)
            }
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

        /** How far the goat gets with one round of steps. The scenery's scroll has to be a multiple. */
        const val GOAT_STRIDE = 160f

        const val BLOCK_WIDTH = 40f
        const val LOW_BLOCK = 52f
        const val TALL_BLOCK = 78f

        /** Room for the glow around the goat and the blocks. */
        const val MARGIN = 26f

        const val BACKGROUND = 0xFF050205.toInt()
        const val MOONLIGHT = 0x78FF6A2C
    }
}
