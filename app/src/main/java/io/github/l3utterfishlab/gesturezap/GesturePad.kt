package io.github.l3utterfishlab.gesturezap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

internal class GesturePad(
    context: Context,
    private val onLetter: (Char?) -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private val strokes = mutableListOf<MutableList<InkPoint>>()
    private var activePointer = MotionEvent.INVALID_POINTER_ID
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xff73f2c2.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 5 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xffaebccc.toInt()
        textSize = 17 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val recognize = Runnable {
        val letter = LetterRecognizer.recognize(strokes)
        clear()
        onLetter(letter)
    }

    init {
        contentDescription = "Zona de dibujo. También puedes usar el campo de búsqueda."
    }

    fun clear() {
        removeCallbacks(recognize)
        strokes.clear()
        activePointer = MotionEvent.INVALID_POINTER_ID
        invalidate()
    }

    override fun onDetachedFromWindow() {
        clear()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (strokes.isEmpty()) {
            canvas.drawText("Dibuja una letra", width / 2f, height / 2f - (hint.ascent() + hint.descent()) / 2, hint)
        }
        for (stroke in strokes) {
            val first = stroke.first()
            val path = Path().apply {
                moveTo(first.x, first.y)
                for (point in stroke.drop(1)) lineTo(point.x, point.y)
            }
            canvas.drawPath(path, ink)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(recognize)
                activePointer = event.getPointerId(0)
                strokes.add(mutableListOf(InkPoint(event.x, event.y)))
            }
            MotionEvent.ACTION_MOVE -> {
                val index = event.findPointerIndex(activePointer)
                if (index >= 0) {
                    for (position in 0 until event.historySize) {
                        append(event.getHistoricalX(index, position), event.getHistoricalY(index, position))
                    }
                    append(event.getX(index), event.getY(index))
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val index = event.actionIndex
                if (event.getPointerId(index) == activePointer) {
                    append(event.getX(index), event.getY(index))
                    activePointer = MotionEvent.INVALID_POINTER_ID
                    val stroke = strokes.last()
                    val length = stroke.zipWithNext().sumOf { (a, b) ->
                        hypot(a.x - b.x, a.y - b.y).toDouble()
                    }
                    if (length < 12 * density) {
                        strokes.removeAt(strokes.lastIndex)
                        performClick()
                    }
                    if (strokes.isNotEmpty()) postDelayed(recognize, 650)
                }
            }
            MotionEvent.ACTION_CANCEL -> clear()
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun append(x: Float, y: Float) {
        val stroke = strokes.last()
        val last = stroke.last()
        if (hypot(x - last.x, y - last.y) >= density) stroke.add(InkPoint(x, y))
    }
}
