package com.beardedgoat.sidescrollersprint

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.CYAN
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.OBSTACLE_COLORS
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PINK
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.PURPLE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.YELLOW
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The pictures the game is made of. Glows are slow to blur, so everything is painted once per
 * screen size and [GameView] only copies it. All sizes are in world units; [scale] is pixels per unit.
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
    val farCity = paintCity(Random(3), FAR_CITY_HEIGHT, body = 0xFF35105A.toInt(), lights = false)
    val nearCity = paintCity(Random(8), NEAR_CITY_HEIGHT, body = 0xFF12021F.toInt(), lights = true)
    val ground = paintGround()
    val player = paintPlayer()
    val lowBlocks = OBSTACLE_COLORS.map { paintBlock(it, LOW_BLOCK) }
    val tallBlocks = OBSTACLE_COLORS.map { paintBlock(it, TALL_BLOCK) }

    private fun bitmap(w: Float, h: Float, draw: Canvas.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap((w * scale).roundToInt(), (h * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { scale(scale, scale) }.draw()
        return bitmap
    }

    private fun glow(blur: Float) = BlurMaskFilter((blur * scale).coerceAtLeast(0.1f), BlurMaskFilter.Blur.NORMAL)

    private fun solid(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun fade(top: Float, bottom: Float, vararg colors: Int) = Paint().apply {
        shader = LinearGradient(0f, top, 0f, bottom, colors, null, Shader.TileMode.CLAMP)
    }

    /** Sky, stars, sun and the dark plain under them. */
    private fun paintBackdrop() = bitmap(worldWidth, worldHeight) {
        drawRect(0f, 0f, worldWidth, horizon, fade(0f, horizon, BACKGROUND, 0xFF1B0436.toInt(), 0xFF5A0A5E.toInt()))
        val random = Random(5)
        val star = solid(Color.WHITE)
        repeat(90) {
            star.alpha = 60 + random.nextInt(180)
            drawCircle(random.nextFloat() * worldWidth, random.nextFloat() * horizon * 0.8f, 0.7f + random.nextFloat() * 1.3f, star)
        }

        val x = worldWidth / 2
        val y = horizon - SUN_RADIUS * 0.8f
        drawCircle(x, y, SUN_RADIUS, solid(ColorUtils.setAlphaComponent(SUN, 150)).apply { maskFilter = glow(45f) })
        val layer = saveLayer(null, null)
        drawCircle(x, y, SUN_RADIUS, fade(y - SUN_RADIUS, y + SUN_RADIUS, YELLOW, 0xFFFF7A3D.toInt(), SUN, PURPLE).apply { isAntiAlias = true })
        // Slits that get thicker towards the bottom, cut right through to the sky.
        val cut = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        for (i in 0 until 8) {
            val top = y - 62 + i * 20
            drawRect(x - SUN_RADIUS, top, x + SUN_RADIUS, top + 2.5f + i * 1.2f, cut)
        }
        restoreToCount(layer)

        drawRect(0f, horizon, worldWidth, worldHeight, fade(horizon, floor, 0xFF33063F.toInt(), 0xFF14032A.toInt(), BACKGROUND))
    }


    /** A strip of buildings [CITY_WIDTH] long that repeats without a seam. */
    private fun paintCity(random: Random, tallest: Float, body: Int, lights: Boolean) = bitmap(CITY_WIDTH, tallest) {
        val wall = solid(body).apply { isAntiAlias = false }
        val edge = solid(PURPLE).apply { alpha = 150 }
        val window = Paint()
        var x = 0f
        while (x < CITY_WIDTH) {
            var w = 34 + random.nextInt(40).toFloat()
            if (CITY_WIDTH - x - w < 34) w = CITY_WIDTH - x
            val h = tallest * (0.3f + random.nextFloat() * 0.6f)
            val top = tallest - h
            drawRect(x, top, x + w, tallest, wall)
            if (random.nextInt(3) == 0) drawRect(x + w / 2 - 1, top - tallest * 0.1f, x + w / 2 + 1, top, wall)
            if (lights) {
                drawRect(x, top, x + w, top + 1.5f, edge)
                val neon = intArrayOf(CYAN, PINK, YELLOW)[random.nextInt(3)]
                var wy = top + 8
                while (wy < tallest - 6) {
                    var wx = x + 6
                    while (wx < x + w - 8) {
                        if (random.nextInt(5) < 2) {
                            window.color = ColorUtils.setAlphaComponent(neon, 70 + random.nextInt(130))
                            drawRect(wx, wy, wx + 4, wy + 4, window)
                        }
                        wx += 8
                    }
                    wy += 9
                }
            }
            x += w
        }
    }

    /** The side of the track, [GROUND_WIDTH] long, repeating. The top edge is what the player runs on. */
    private fun paintGround(): Bitmap {
        val h = worldHeight - floor
        return bitmap(GROUND_WIDTH, h) {
            drawRect(0f, 0f, GROUND_WIDTH, h, fade(0f, h, 0xFF22063D.toInt(), 0xFF0C0220.toInt(), BACKGROUND))
            val seam = solid(PURPLE).apply { alpha = 60; strokeWidth = 1.5f }
            val panel = GROUND_WIDTH / 4
            for (i in 0 until 4) {
                val x = i * panel + 20
                drawLine(x, 26f, x - 12, 54f, seam)
                drawLine(x - 12, 54f, x - 12, h, seam)
            }
            drawLine(0f, 26f, GROUND_WIDTH, 26f, seam)
            val dash = solid(CYAN).apply { alpha = 200 }
            for (i in 0 until 8) drawRoundRect(i * panel / 2 + 8, 14f, i * panel / 2 + 32, 17f, 1.5f, 1.5f, dash)
            drawRect(-20f, 0f, GROUND_WIDTH + 20, 5f, solid(PURPLE).apply { maskFilter = glow(9f) })
            drawRect(0f, 0f, GROUND_WIDTH, 4f, solid(PURPLE))
            drawRect(0f, 0f, GROUND_WIDTH, 1.5f, solid(0xFFF0C8FF.toInt()))
        }
    }

    private fun paintPlayer(): Bitmap {
        val photo = BitmapFactory.decodeResource(resources, R.drawable.player, BitmapFactory.Options().apply { inScaled = false })
        val face = bitmap(PLAYER_WIDTH, PLAYER_HEIGHT) {
            drawBitmap(photo, null, RectF(0f, 0f, PLAYER_WIDTH, PLAYER_HEIGHT), smooth)
        }
        val offset = IntArray(2)
        val halo = face.extractAlpha(Paint().apply { maskFilter = glow(8f) }, offset)
        return bitmap(PLAYER_WIDTH + 2 * MARGIN, PLAYER_HEIGHT + 2 * MARGIN) {
            scale(1 / this@Scenery.scale, 1 / this@Scenery.scale) // back to pixels
            val margin = MARGIN * this@Scenery.scale
            val paint = solid(CYAN)
            repeat(2) { drawBitmap(halo, margin + offset[0], margin + offset[1], paint) }
            drawBitmap(face, margin, margin, null)
        }
    }

    /** A neon crate, or a stack of vents if it is tall. The game stretches it a little to fit each block. */
    private fun paintBlock(color: Int, h: Float) = bitmap(BLOCK_WIDTH + 2 * MARGIN, h + 2 * MARGIN) {
        val box = RectF(MARGIN, MARGIN, MARGIN + BLOCK_WIDTH, MARGIN + h)
        drawRect(box, solid(color).apply { maskFilter = glow(10f) })
        drawRect(box, solid(0xFF12021F.toInt()))
        drawRect(box, solid(color).apply { alpha = 90 })
        val line = solid(color).apply { style = Paint.Style.STROKE; strokeWidth = 4f }
        box.inset(2f, 2f)
        if (h == TALL_BLOCK) {
            var y = box.top + 12
            while (y < box.bottom - 6) {
                drawLine(box.left + 8, y, box.right - 8, y, line)
                y += 10
            }
        } else {
            drawLine(box.left, box.top, box.right, box.bottom, line)
            drawLine(box.right, box.top, box.left, box.bottom, line)
        }
        drawRect(box, line)
        drawRect(MARGIN, MARGIN, MARGIN + BLOCK_WIDTH, MARGIN + 2, solid(0xCCFFFFFF.toInt()))
    }

    companion object {
        const val CITY_WIDTH = 720f
        const val FAR_CITY_HEIGHT = 190f
        const val NEAR_CITY_HEIGHT = 130f
        const val GROUND_WIDTH = 480f
        const val SUN_RADIUS = 135f

        /** The same proportions as player.png. */
        const val PLAYER_HEIGHT = 78f
        const val PLAYER_WIDTH = PLAYER_HEIGHT * 288 / 402

        const val BLOCK_WIDTH = 40f
        const val LOW_BLOCK = 50f
        const val TALL_BLOCK = 72f

        /** Room for the glow around the player and the blocks. */
        const val MARGIN = 26f

        const val BACKGROUND = 0xFF050011.toInt()
        const val SUN = 0xFFFF0080.toInt()
    }
}
