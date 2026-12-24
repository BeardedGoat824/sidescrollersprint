package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A glowing button with two corners cut off. Its colour is its text colour. The main button of a
 * screen is `app:solid`, the others are outlines.
 */
class NeonButton(context: Context, attrs: AttributeSet? = null) : Button(context, attrs) {
    private val density = resources.displayMetrics.density
    private val outline = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val inside = Paint(Paint.ANTI_ALIAS_FLAG)
    private val neon = currentTextColor
    private val solid = context.obtainStyledAttributes(attrs, R.styleable.NeonButton).run {
        getBoolean(R.styleable.NeonButton_solid, false).also { recycle() }
    }
    private val active get() = isPressed || isFocused

    init {
        background = null
        stateListAnimator = null
        if (solid) setTextColor(Color.BLACK)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        setTextColor(if (active || solid) Color.BLACK else neon)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val m = 5 * density // room for the glow
        val cut = h * 0.3f
        outline.rewind()
        outline.moveTo(m + cut, m)
        outline.lineTo(w - m, m)
        outline.lineTo(w - m, h - m - cut)
        outline.lineTo(w - m - cut, h - m)
        outline.lineTo(m, h - m)
        outline.lineTo(m, m + cut)
        outline.close()
    }

    override fun onDraw(canvas: Canvas) {
        inside.color = if (solid && active) Color.WHITE else neon
        inside.alpha = if (active || solid) 255 else 40
        canvas.drawPath(outline, inside)
        line.color = neon
        for ((width, alpha) in GLOW) {
            line.strokeWidth = width * density
            line.alpha = alpha
            canvas.drawPath(outline, line)
        }
        super.onDraw(canvas)
    }

    private companion object {
        val GLOW = listOf(10f to 20, 7f to 30, 4f to 50, 2f to 255)
    }
}

/** Old TV scanlines over the whole screen. Lets touches through. */
class ScanlineView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint()

    init {
        val dp = resources.displayMetrics.density
        val stripe = max(1, dp.roundToInt())
        val tile = Bitmap.createBitmap(stripe * 3, stripe * 2, Bitmap.Config.ARGB_8888)
        val columns = intArrayOf(0x0FFF0000, 0x0500FF00, 0x0F0000FF)
        val canvas = Canvas(tile)
        for (i in 0..2) {
            paint.color = columns[i]
            canvas.drawRect(i * stripe.toFloat(), 0f, (i + 1) * stripe.toFloat(), stripe * 2f, paint)
        }
        paint.color = 0x24000000
        canvas.drawRect(0f, stripe.toFloat(), stripe * 3f, stripe * 2f, paint)
        paint.color = Color.BLACK
        paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun onDraw(canvas: Canvas) = canvas.drawPaint(paint)
}
