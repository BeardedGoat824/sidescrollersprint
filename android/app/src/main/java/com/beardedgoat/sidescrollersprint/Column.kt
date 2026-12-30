package com.beardedgoat.sidescrollersprint

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout
import kotlin.math.min

/** As wide as a phone, but no wider than is nice to read on anything larger. Also when the screen changes size. */
class Column(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    private val widest = (440 * resources.displayMetrics.density).toInt()

    override fun onMeasure(width: Int, height: Int) =
        super.onMeasure(MeasureSpec.makeMeasureSpec(min(MeasureSpec.getSize(width), widest), MeasureSpec.EXACTLY), height)
}
