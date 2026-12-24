package com.beardedgoat.sidescrollersprint

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.CYAN
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.OBSTACLE_COLORS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PURPLE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.YELLOW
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
    val farCity = picture(R.drawable.city_far)
    val nearCity = picture(R.drawable.city)
    val track = picture(R.drawable.track)
    val player = withGlow(R.drawable.player, PLAYER_WIDTH, PLAYER_HEIGHT, CYAN)
    val lowBlocks = OBSTACLE_COLORS.map { withGlow(R.drawable.block_low, BLOCK_WIDTH, LOW_BLOCK, it) }
    val tallBlocks = OBSTACLE_COLORS.map { withGlow(R.drawable.block_tall, BLOCK_WIDTH, TALL_BLOCK, it) }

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

    /** The night sky, the sun and the dark plain under them. */
    private fun paintBackdrop() = bitmap(worldWidth, worldHeight) {
        val x = worldWidth / 2
        val side = max(worldWidth, horizon) // the sky picture is square
        drawBitmap(picture(R.drawable.sky), null, RectF(x - side / 2, horizon - side, x + side / 2, horizon), smooth)

        val y = horizon - SUN_RADIUS * 0.8f
        drawCircle(x, y, SUN_RADIUS, Paint().apply {
            color = ColorUtils.setAlphaComponent(SUN, 150)
            maskFilter = glow(45f)
        })
        val layer = saveLayer(null, null)
        drawCircle(x, y, SUN_RADIUS, fade(y - SUN_RADIUS, y + SUN_RADIUS, YELLOW, 0xFFFF7A3D.toInt(), SUN, PURPLE))
        // Slits that get thicker towards the bottom, cut right through to the sky.
        val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        for (i in 0 until 8) {
            val top = y - 62 + i * 20
            drawRect(x - SUN_RADIUS, top, x + SUN_RADIUS, top + 2.5f + i * 1.2f, cut)
        }
        restoreToCount(layer)

        drawRect(0f, horizon, worldWidth, worldHeight, fade(horizon, floor, 0xFF33063F.toInt(), 0xFF14032A.toInt(), BACKGROUND))
    }

    /** A picture with a neon glow in [color] around its outline, and [MARGIN] around that. */
    private fun withGlow(id: Int, w: Float, h: Float, color: Int): Bitmap {
        val source = picture(id)
        val shape = bitmap(w, h) { drawBitmap(source, null, RectF(0f, 0f, w, h), smooth) }
        return bitmap(w + 2 * MARGIN, h + 2 * MARGIN) {
            scale(1 / this@Scenery.scale, 1 / this@Scenery.scale) // back to pixels
            val margin = MARGIN * this@Scenery.scale
            val offset = IntArray(2)
            val paint = Paint().apply { this.color = color }
            for (blur in floatArrayOf(10f, 10f, 10f, 3f, 3f, 3f)) { // soft light, then a hard edge
                val halo = shape.extractAlpha(Paint().apply { maskFilter = glow(blur) }, offset)
                drawBitmap(halo, margin + offset[0], margin + offset[1], paint)
            }
            drawBitmap(shape, margin, margin, null)
        }
    }

    companion object {
        // Pictures that repeat sideways, in their own proportions.
        const val FAR_CITY_WIDTH = 1440f
        const val FAR_CITY_HEIGHT = 185f
        const val NEAR_CITY_WIDTH = 1152f
        const val NEAR_CITY_HEIGHT = 148f
        const val TRACK_WIDTH = 960f
        const val TRACK_HEIGHT = 229f

        const val SUN_RADIUS = 135f

        /** The same proportions as player.png. */
        const val PLAYER_HEIGHT = 78f
        const val PLAYER_WIDTH = PLAYER_HEIGHT * 288 / 402

        const val BLOCK_WIDTH = 40f
        const val LOW_BLOCK = 52f
        const val TALL_BLOCK = 78f

        /** Room for the glow around the player and the blocks. */
        const val MARGIN = 26f

        const val BACKGROUND = 0xFF050011.toInt()
        const val SUN = 0xFFFF0080.toInt()
    }
}
