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
    private val onScroll: (Int) -> Unit = {},
    private val onCapture: ((Capture) -> Unit)? = null
) : FrameLayout(context) {
    enum class Edit { SPACE, BACKSPACE }

    /**
     * What the diagnostic screen stores. [split] tells that normal use would have ended the letter early.
     * Coordinates are in pixels.
     */
    class Capture(val strokes: List<List<InkPoint>>, val result: Recognition?, val edit: Edit?, val split: Boolean)

    private enum class Interaction { PENDING, SCROLL, INK }

    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val strokes = mutableListOf<List<InkPoint>>()
    private val current = mutableListOf<InkPoint>()
    private var interaction = Interaction.PENDING
    private var listTracking = false
    private var scrollX = 0f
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
    private var pending: Recognition? = null
    // A horizontal line may be a swipe or the first bar of T, E or F: the next stroke decides.
    private var pendingEdit: Edit? = null
    private var deadline = 0L
    private var split = false
    private val commit = Runnable {
        val capture = Capture(strokes.toList(), pending, pendingEdit ?: strokes.singleOrNull()?.let(::swipe), split)
        clear()
        when {
            onCapture != null -> onCapture.invoke(capture)
            capture.edit != null -> onEdit(capture.edit)
            else -> onLetter(capture.result?.letter)
        }
    }

    fun clear() {
        removeCallbacks(commit)
        strokes.clear()
        current.clear()
        pending = null
        pendingEdit = null
        split = false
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
                removeCallbacks(commit)
                val edge = event.x >= width - 42 * density
                if (strokes.isNotEmpty()) {
                    val near = nearPreviousStrokes(event.x, event.y)
                    if (onCapture != null) {
                        if (!near || event.eventTime > deadline) split = true
                    } else if (!near || (edge && pendingEdit != null)) {
                        commit.run()
                    }
                }
                current.clear()
                current.add(InkPoint(event.x, event.y, event.eventTime))
                interaction = if (edge && strokes.isEmpty()) Interaction.SCROLL else Interaction.PENDING
                scrollX = event.x
                scrollY = event.y
                scrollStarted = false
                listTracking = strokes.isEmpty()
                if (listTracking) super.dispatchTouchEvent(event)
            }
            MotionEvent.ACTION_MOVE -> {
                if (interaction == Interaction.SCROLL && !scrollStarted) {
                    // A swipe to the left often starts on the scroll strip.
                    val left = scrollX - event.x
                    if (left > slop && left > abs(scrollY - event.y)) interaction = Interaction.PENDING
                }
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
                    val stroke = current.toList()
                    if (erases(stroke)) {
                        val nothingToErase = strokes.isNotEmpty() && pendingEdit == null && pending?.letter == null
                        if (strokes.isNotEmpty() && !nothingToErase) commit.run()
                        clear()
                        interaction = Interaction.PENDING
                        if (!nothingToErase) onEdit(Edit.BACKSPACE)
                        return true
                    }
                    val edit = horizontalEdit()
                    if (pendingEdit != null && onCapture == null && (edit != null || !barBelongsTo(stroke))) commit.run()
                    if (startsAfterO(stroke)) commit.run()
                    pendingEdit = if (strokes.isEmpty()) edit else null
                    strokes.add(stroke)
                }
                current.clear()
                listTracking = false
                interaction = Interaction.PENDING
                redrawInk()
                if (strokes.isNotEmpty()) {
                    if (moved) pending = LetterRecognizer.recognize(strokes)
                    val wait = when {
                        pendingEdit != null -> SWIPE_WAIT
                        mayContinue() || pending?.letter == 'O' -> UNFINISHED_WAIT
                        else -> FINISHED_WAIT
                    }
                    deadline = event.eventTime + wait
                    postDelayed(commit, if (onCapture != null) CAPTURE_WAIT else wait)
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

    /** Like [horizontalEdit], but accepts the short, curved and slanted lines of a quick finger. */
    private fun swipe(stroke: List<InkPoint>): Edit? {
        val dx = stroke.last().x - stroke.first().x
        val distance = abs(dx)
        if (distance < 56 * density) return null
        if (stroke.maxOf { it.y } - stroke.minOf { it.y } > 0.35f * distance) return null
        val travel = stroke.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum()
        if (travel > 1.3f * distance) return null
        return if (dx > 0) Edit.SPACE else Edit.BACKSPACE
    }

    /**
     * Letters practically never start with a line to the left, so there is no need to wait.
     * Over unfinished ink it must be clearly longer than the letter: some people draw bars that way.
     */
    private fun erases(stroke: List<InkPoint>): Boolean =
        onCapture == null && swipe(stroke) == Edit.BACKSPACE && (strokes.isEmpty() || pendingEdit != null ||
            stroke.first().x - stroke.last().x > 1.25f * maxOf(bounds.width(), bounds.height()))

    private fun mayContinue(): Boolean =
        // A P may still get the leg of an R.
        pending.let { it?.letter == null || it.letter == 'P' || it.unfinished > 0.1f } ||
            isStraight(strokes.singleOrNull())

    /** A finished O waits for the tail of a Q, but any other late stroke belongs to the next letter. */
    private fun startsAfterO(stroke: List<InkPoint>): Boolean =
        onCapture == null && pending?.letter == 'O' && !mayContinue() &&
            stroke.first().time - strokes.last().last().time > FINISHED_WAIT &&
            LetterRecognizer.recognize(strokes + listOf(stroke))?.letter != 'Q'

    /** A lone line is usually the start of T, Y, K, X, H... rather than a finished I. */
    private fun isStraight(stroke: List<InkPoint>?): Boolean {
        if (stroke == null) return false
        val chord = hypot(stroke.last().x - stroke.first().x, stroke.last().y - stroke.first().y)
        val travel = stroke.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum()
        return chord > 0.8f * travel
    }

    /** False when the line is so long compared with the next stroke that it was a separate swipe. */
    private fun barBelongsTo(next: List<InkPoint>): Boolean =
        bounds.width() <= 2.5f * (next.maxOf { it.y } - next.minOf { it.y })

    private fun nearPreviousStrokes(x: Float, y: Float): Boolean {
        // In real handwriting 98 % of the strokes of a letter start within 0.6 times its size,
        // but the bar of a T or the long stroke of a Y can start further from a lone first stroke.
        val reach = when {
            pendingEdit != null -> 0.25f
            strokes.size == 1 && mayContinue() -> 1.2f
            mayContinue() -> 0.85f
            else -> 0.25f
        }
        val margin = maxOf(24 * density, maxOf(bounds.width(), bounds.height()) * reach)
        return x in (bounds.left - margin)..(bounds.right + margin) &&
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
            append(event.getHistoricalX(index), event.getHistoricalY(index), event.getHistoricalEventTime(index))
        }
        append(event.x, event.y, event.eventTime)
    }

    private fun append(x: Float, y: Float, time: Long) {
        val previous = current.lastOrNull() ?: return
        if (hypot(x - previous.x, y - previous.y) >= density) current.add(InkPoint(x, y, time))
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

    private companion object {
        const val FINISHED_WAIT = 320L
        const val UNFINISHED_WAIT = 650L
        const val SWIPE_WAIT = 550L
        const val CAPTURE_WAIT = 1100L
    }
}
