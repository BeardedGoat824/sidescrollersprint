package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.core.content.FileProvider
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.BLOOD
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.BONE
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.GOLD
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.POISON
import java.io.File
import java.io.IOException

/** A picture of a score to show off with: the act it ended in, the goat in its costume, the number, and the stage name if there is one. */
class ShareCard(val score: Int, private val act: Act, private val costume: Costume, private val name: String?) {

    /** Blocks. The picture stays inside the app; only the app it is sent to may read it. */
    fun save(context: Context): Uri {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(folder, "side-scroller-sprint.png")
        val picture = paint(context)
        try {
            file.outputStream().use { if (!picture.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("no picture") }
        } finally {
            picture.recycle()
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    }

    fun paint(context: Context): Bitmap {
        val card = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(card)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        fun draw(id: Int, left: Float, top: Float, width: Float) {
            val picture = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })
            canvas.drawBitmap(picture, null, RectF(left, top, left + width, top + width * picture.height / picture.width), smooth)
            picture.recycle()
        }
        fun text(words: String, y: Float, size: Float, color: Int, glow: Int, maxWidth: Float = WIDTH - 120f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = context.resources.getFont(R.font.rye)
                textAlign = Paint.Align.CENTER
                textSize = size
                this.color = color
                setShadowLayer(size / 5, 0f, 0f, glow)
            }
            paint.textSize *= minOf(1f, maxWidth / paint.measureText(words))
            canvas.drawText(words, WIDTH / 2f, y, paint)
        }

        val look = act.look
        draw(look.sky, -90f, HORIZON - 1260, 1260f)
        look.moon?.let { draw(it, 600f, 300f, 400f) }
        draw(look.far, -260f, HORIZON - 390, 2160f)
        draw(look.near, -200f, HORIZON - 330, 2160f)
        canvas.drawRect(0f, HORIZON, WIDTH.toFloat(), HEIGHT.toFloat(), Paint().apply {
            shader = LinearGradient(0f, HORIZON, 0f, HEIGHT.toFloat(), look.ground.first, look.ground.second, Shader.TileMode.CLAMP)
        })
        draw(R.drawable.stage, -60f, 1180f, 1440f)
        // Dark behind the words, so they can be read in every act.
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, 1000f, intArrayOf(0xB0000000.toInt(), 0x90000000.toInt(), 0), null, Shader.TileMode.CLAMP)
        })
        draw(costume.portrait, 390f, 700f, 300f)

        draw(R.drawable.logo, 290f, 30f, 500f)
        val title = context.getString(look.title)
        if (name != null) text(name, 330f, 56f, GOLD, 0xFF000000.toInt())
        text(score.toString(), 575f, 270f, BONE, BLOOD)
        text(context.getString(R.string.reached, act.numeral, title), 660f, 46f, POISON, 0xFF000000.toInt())
        canvas.drawRect(0f, 1246f, WIDTH.toFloat(), HEIGHT.toFloat(), Paint().apply { color = 0xE6080306.toInt() })
        text(context.getString(R.string.share_dare), 1320f, 60f, GOLD, BLOOD)
        return card
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1350
        const val HORIZON = 1010f
    }
}
