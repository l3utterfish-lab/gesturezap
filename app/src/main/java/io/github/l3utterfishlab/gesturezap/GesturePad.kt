package io.github.l3utterfishlab.gesturezap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot

/** Draws over the results while keeping a narrow scroll strip at the right edge. */
internal class GesturePad(
    context: Context,
    private val onLetter: (Char?) -> Unit,
    private val onEdit: (Edit) -> Unit,
    private val onScroll: (Int) -> Unit = {}
) : FrameLayout(context) {
    enum class Edit { SPACE, BACKSPACE }

    private enum class Interaction { PENDING, SCROLL, INK }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val strokes = mutableListOf<List<InkPoint>>()
    private val current = mutableListOf<InkPoint>()
    private var interaction = Interaction.PENDING
    private var listTracking = false
    private var scrollY = 0f
    private var scrollStarted = false
    private val bounds = RectF()
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xfff7931a.toInt()
        strokeWidth = 5 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xffffe320.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 9 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var pendingLetter: Char? = null
    private val recognize = Runnable {
        val letter = pendingLetter
        clear()
        onLetter(letter)
    }

    fun clear() {
        removeCallbacks(recognize)
        strokes.clear()
        current.clear()
        pendingLetter = null
        path.reset()
        bounds.setEmpty()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        clear()
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        canvas.drawPath(path, ink)
        if (height >= 64 * density) {
            val x = width - 27 * density
            val center = height / 2f
            canvas.drawLine(x, center - 26 * density, x, center + 26 * density, rail)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(recognize)
                val edge = event.x >= width - 42 * density
                if (strokes.isNotEmpty() && (edge || !nearPreviousStrokes(event.x, event.y))) {
                    recognize.run()
                }
                current.clear()
                current.add(InkPoint(event.x, event.y))
                interaction = if (edge) Interaction.SCROLL else Interaction.PENDING
                scrollY = event.y
                scrollStarted = false
                listTracking = strokes.isEmpty()
                if (listTracking) super.dispatchTouchEvent(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (interaction == Interaction.SCROLL) {
                    val delta = (scrollY - event.y).toInt()
                    if (!scrollStarted && abs(delta) > slop) {
                        cancelList(event)
                        scrollStarted = true
                    }
                    if (scrollStarted && delta != 0) {
                        onScroll(delta)
                        scrollY -= delta
                    }
                    return true
                }
                if (current.isEmpty()) return true
                append(event)
                val first = current.first()
                if (interaction == Interaction.PENDING &&
                    hypot(event.x - first.x, event.y - first.y) > slop
                ) {
                    beginInk(event)
                }
                if (interaction == Interaction.INK) redrawInk()
            }
            MotionEvent.ACTION_UP -> {
                if (interaction == Interaction.SCROLL) {
                    if (listTracking) super.dispatchTouchEvent(event)
                    listTracking = false
                    return true
                }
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
                    val edit = if (strokes.isEmpty()) horizontalEdit() else null
                    if (edit != null) {
                        clear()
                        onEdit(edit)
                        return true
                    }
                    strokes.add(current.toList())
                }
                current.clear()
                listTracking = false
                redrawInk()
                if (strokes.isNotEmpty()) {
                    pendingLetter = LetterRecognizer.recognize(strokes)
                    val mayContinue = isVerticalFirstStroke() || pendingLetter == null || pendingLetter == 'P'
                    postDelayed(recognize, if (mayContinue) 550 else 320)
                }
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                cancelList(event)
                clear()
                interaction = Interaction.PENDING
            }
        }
        return true
    }

    private fun horizontalEdit(): Edit? {
        val first = current.first()
        val dx = current.last().x - first.x
        val distance = abs(dx)
        if (distance < maxOf(64 * density, width * 0.22f)) return null
        val deviation = maxOf(5 * density, distance * 0.09f)
        if (current.any { abs(it.y - first.y) > deviation }) return null
        val travel = current.zipWithNext().sumOf { (a, b) ->
            hypot(b.x - a.x, b.y - a.y).toDouble()
        }
        if (travel > distance * 1.18) return null
        return if (dx > 0) Edit.SPACE else Edit.BACKSPACE
    }

    private fun isVerticalFirstStroke(): Boolean =
        strokes.size == 1 && bounds.height() > 0 && bounds.width() <= bounds.height() * 0.3f

    private fun nearPreviousStrokes(x: Float, y: Float): Boolean {
        val margin = maxOf(24 * density, maxOf(bounds.width(), bounds.height()) * 0.22f)
        val horizontalMargin = if (isVerticalFirstStroke()) maxOf(margin, bounds.height()) else margin
        return x in (bounds.left - horizontalMargin)..(bounds.right + horizontalMargin) &&
            y in (bounds.top - margin)..(bounds.bottom + margin)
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
        path.computeBounds(bounds, true)
        if (interaction == Interaction.INK) addToPath(current)
        invalidate()
    }

    private fun addToPath(stroke: List<InkPoint>) {
        val first = stroke.firstOrNull() ?: return
        path.moveTo(first.x, first.y)
        for (index in 1 until stroke.size) path.lineTo(stroke[index].x, stroke[index].y)
    }
}
