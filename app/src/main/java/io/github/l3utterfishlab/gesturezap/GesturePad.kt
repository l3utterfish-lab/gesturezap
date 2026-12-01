package io.github.l3utterfishlab.gesturezap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot

/** Draws ink over the results and routes taps and vertical swipes to the list. */
internal class GesturePad(
    context: Context,
    private val onLetter: (Char?) -> Unit
) : FrameLayout(context) {
    private enum class Interaction { PENDING, SCROLL, INK }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val strokes = mutableListOf<List<InkPoint>>()
    private val current = mutableListOf<InkPoint>()
    private var interaction = Interaction.PENDING
    private var listTracking = false
    private var downTime = 0L
    private val path = Path()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xffffe320.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 9 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val recognize = Runnable {
        val letter = LetterRecognizer.recognize(strokes)
        clear()
        onLetter(letter)
    }

    fun clear() {
        removeCallbacks(recognize)
        strokes.clear()
        current.clear()
        path.reset()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        clear()
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        canvas.drawPath(path, ink)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(recognize)
                current.clear()
                current.add(InkPoint(event.x, event.y))
                downTime = event.eventTime
                interaction = Interaction.PENDING
                listTracking = strokes.isEmpty()
                if (listTracking) super.dispatchTouchEvent(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (interaction == Interaction.SCROLL) return super.dispatchTouchEvent(event)
                if (current.isEmpty()) return true
                append(event)
                val first = current.first()
                val dx = abs(event.x - first.x)
                val dy = abs(event.y - first.y)
                val vertical = current.all { abs(it.x - first.x) <= maxOf(14 * density, dy * 0.24f) }
                if (interaction == Interaction.PENDING) {
                    if (listTracking && vertical && dy >= 24 * density &&
                        (event.eventTime - downTime <= 105 || first.x >= width - 32 * density)
                    ) {
                        interaction = Interaction.SCROLL
                        return super.dispatchTouchEvent(event)
                    }
                    val moved = hypot(dx, dy) > slop
                    if (moved && (!listTracking || !vertical || event.eventTime - downTime > 105)) {
                        beginInk(event)
                    }
                }
                if (interaction == Interaction.INK) redrawInk()
            }
            MotionEvent.ACTION_UP -> {
                if (interaction == Interaction.SCROLL) return super.dispatchTouchEvent(event)
                if (current.isEmpty()) return true
                append(event)
                val first = current.first()
                val moved = current.any { hypot(it.x - first.x, it.y - first.y) > slop }
                if (!moved && listTracking && interaction == Interaction.PENDING) {
                    listTracking = false
                    return super.dispatchTouchEvent(event)
                }
                if (moved) {
                    beginInk(event)
                    strokes.add(current.toList())
                }
                current.clear()
                listTracking = false
                redrawInk()
                if (strokes.isNotEmpty()) postDelayed(recognize, 550)
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                cancelList(event)
                clear()
            }
        }
        return true
    }

    private fun beginInk(event: MotionEvent) {
        cancelList(event)
        interaction = Interaction.INK
    }

    private fun cancelList(event: MotionEvent) {
        if (!listTracking) return
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        listTracking = false
    }

    private fun append(event: MotionEvent) {
        for (index in 0 until event.historySize) {
            append(event.getHistoricalX(index), event.getHistoricalY(index))
        }
        append(event.x, event.y)
    }

    private fun append(x: Float, y: Float) {
        val previous = current.lastOrNull() ?: return
        if (hypot(x - previous.x, y - previous.y) >= density) current.add(InkPoint(x, y))
    }

    private fun redrawInk() {
        path.reset()
        for (stroke in strokes) addToPath(stroke)
        if (interaction == Interaction.INK) addToPath(current)
        invalidate()
    }

    private fun addToPath(stroke: List<InkPoint>) {
        val first = stroke.firstOrNull() ?: return
        path.moveTo(first.x, first.y)
        for (index in 1 until stroke.size) path.lineTo(stroke[index].x, stroke[index].y)
    }
}
