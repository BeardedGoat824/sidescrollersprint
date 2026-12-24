package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.widget.Button
import com.beardedgoat.sidescrollersprint.GameEngine.Companion.BONE

/**
 * A glowing button shaped like a fairground ticket. Its colour is its text colour. The main button of a
 * screen is `app:solid`, the others are outlines.
 */
class TicketButton(context: Context, attrs: AttributeSet? = null) : Button(context, attrs) {
    private val density = resources.displayMetrics.density
    private val outline = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val inside = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = currentTextColor
    private val solid = context.obtainStyledAttributes(attrs, R.styleable.TicketButton).run {
        getBoolean(R.styleable.TicketButton_solid, false).also { recycle() }
    }
    private val active get() = isPressed || isFocused

    init {
        background = null
        stateListAnimator = null
        if (solid) setTextColor(BONE)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        setTextColor(if (active) Color.BLACK else if (solid) BONE else ink)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val m = 5 * density // room for the glow
        val bite = h * 0.17f // a round bite out of every corner
        outline.rewind()
        outline.addRect(m, m, w - m, h - m, Path.Direction.CW)
        val bites = Path()
        for (x in floatArrayOf(m, w - m)) for (y in floatArrayOf(m, h - m)) bites.addCircle(x, y, bite, Path.Direction.CW)
        outline.op(bites, Path.Op.DIFFERENCE)
    }

    override fun onDraw(canvas: Canvas) {
        inside.color = if (solid && active) BONE else ink
        inside.alpha = if (active || solid) 255 else 40
        canvas.drawPath(outline, inside)
        line.color = ink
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
