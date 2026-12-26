package io.github.l3utterfishlab.gesturezap

import java.io.DataInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** [time] is in milliseconds and only used by the diagnostic export. */
internal data class InkPoint(val x: Float, val y: Float, val time: Long = 0)

/**
 * @property scores probability of each entry of [LetterRecognizer.LETTERS]
 * @property unfinished probability that the writer still has strokes to add
 */
internal class Recognition(val scores: FloatArray, val unfinished: Float) {
    val ranking: List<Pair<Char, Float>>
        get() = LetterRecognizer.LETTERS.toList().zip(scores.toList()).sortedByDescending { it.second }

    /** Null when no letter is a plausible reading of the ink. */
    val letter: Char?
        get() = ranking.first().let { (letter, score) -> letter.takeIf { score >= MIN_SCORE } }

    private companion object {
        const val MIN_SCORE = 0.3f
    }
}

/**
 * Small neural network (30 KB) trained with real handwriting; see tools/training.
 *
 * It looks at which directions the ink takes in each area of the letter, so stroke order and
 * stroke direction do not matter. Any change to [features] requires training the model again.
 */
internal object LetterRecognizer {
    const val LETTERS = "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ"

    private const val GRID = 8
    private const val DIRECTIONS = 4
    private const val ENDS_GRID = 5
    private const val ENDS_START = GRID * GRID * DIRECTIONS
    private const val RATIO_START = ENDS_START + ENDS_GRID * ENDS_GRID
    private const val INPUTS = RATIO_START + 3
    private const val HIDDEN = 96
    private const val OUTPUTS = 28

    private class Model(val hidden: FloatArray, val output: FloatArray)

    private val model: Model by lazy {
        val stream = checkNotNull(LetterRecognizer::class.java.getResourceAsStream("/letters.bin"))
        DataInputStream(stream.buffered()).use { input ->
            fun layer(size: Int): FloatArray {
                val scale = input.readFloat()
                val bytes = ByteArray(size).also(input::readFully)
                return FloatArray(size) { bytes[it] * scale }
            }
            Model(layer((INPUTS + 1) * HIDDEN), layer((HIDDEN + 1) * OUTPUTS))
        }
    }

    /** Loads the model ahead of the first letter. */
    fun warmUp() {
        model
    }

    fun recognize(strokes: List<List<InkPoint>>): Recognition? {
        val ink = strokes.filter { it.isNotEmpty() }
        if (ink.sumOf { it.size } < 2) return null
        val points = ink.flatten()
        val size = max(points.maxOf { it.x } - points.minOf { it.x }, points.maxOf { it.y } - points.minOf { it.y })
        if (size <= 0f) return null
        val input = features(ink.map { steady(it, 0.04f * size) })
        val hidden = FloatArray(HIDDEN + 1)
        for (i in 0..INPUTS) {
            val value = if (i == INPUTS) 1f else input[i]
            if (value != 0f) for (j in 0 until HIDDEN) hidden[j] += value * model.hidden[i * HIDDEN + j]
        }
        for (j in 0 until HIDDEN) hidden[j] = max(0f, hidden[j])
        hidden[HIDDEN] = 1f
        val output = FloatArray(OUTPUTS)
        for (j in 0..HIDDEN) {
            if (hidden[j] != 0f) for (k in 0 until OUTPUTS) output[k] += hidden[j] * model.output[j * OUTPUTS + k]
        }
        val best = (0 until LETTERS.length).maxOf { output[it] }
        val scores = FloatArray(LETTERS.length) { exp(output[it] - best) }
        val total = scores.sum()
        for (k in scores.indices) scores[k] /= total
        return Recognition(scores, 1f / (1f + exp(-output[LETTERS.length])))
    }

    /** Drops points closer than [gap]: their tremor would look like changes of direction. */
    private fun steady(stroke: List<InkPoint>, gap: Float): List<InkPoint> {
        val out = arrayListOf(stroke.first())
        for (point in stroke) {
            if (hypot(point.x - out.last().x, point.y - out.last().y) >= gap) out.add(point)
        }
        if (out.size == 1) out.add(stroke.last()) else out[out.lastIndex] = stroke.last()
        return out
    }

    private fun features(ink: List<List<InkPoint>>): FloatArray {
        val points = ink.flatten()
        val left = points.minOf { it.x }
        val top = points.minOf { it.y }
        val width = points.maxOf { it.x } - left
        val height = points.maxOf { it.y } - top
        val size = max(width, height)
        // Fill the box on both axes, but leave narrow shapes such as I narrow.
        val scaleX = 1f / max(width, 0.35f * size)
        val scaleY = 1f / max(height, 0.35f * size)
        val centerX = left + width / 2
        val centerY = top + height / 2

        val out = FloatArray(INPUTS)
        for (stroke in ink) {
            for (i in 1 until stroke.size) {
                val x = (stroke[i - 1].x - centerX) * scaleX
                val y = (stroke[i - 1].y - centerY) * scaleY
                val dx = (stroke[i].x - centerX) * scaleX - x
                val dy = (stroke[i].y - centerY) * scaleY - y
                val length = sqrt(dx * dx + dy * dy)
                if (length < 1e-6f) continue
                var angle = atan2(dy, dx)
                if (angle < 0) angle += PI.toFloat()
                val position = angle / PI.toFloat() * DIRECTIONS
                val direction = floor(position).toInt()
                val next = position - direction
                val steps = ceil(length / 0.04f).toInt()
                val weight = length / steps
                for (step in 0 until steps) {
                    val at = (step + 0.5f) / steps
                    add(out, 0, GRID, DIRECTIONS, x + at * dx, y + at * dy, direction % DIRECTIONS, weight * (1 - next))
                    add(out, 0, GRID, DIRECTIONS, x + at * dx, y + at * dy, (direction + 1) % DIRECTIONS, weight * next)
                }
            }
            for (end in listOf(stroke.first(), stroke.last())) {
                add(out, ENDS_START, ENDS_GRID, 1, (end.x - centerX) * scaleX, (end.y - centerY) * scaleY, 0, 0.5f)
            }
        }
        for (i in 0 until RATIO_START) out[i] = sqrt(out[i]) * 1.5f
        val ratio = width / (width + height)
        for (i in 0..2) out[RATIO_START + i] = max(0f, 1f - abs(ratio - i * 0.25f) * 4)
        return out
    }

    /** Shares [value] between the four cells around the point. */
    private fun add(out: FloatArray, start: Int, grid: Int, depth: Int, x: Float, y: Float, channel: Int, value: Float) {
        val gridX = ((x + 0.5f) * grid - 0.5f).coerceIn(0f, grid - 1f)
        val gridY = ((y + 0.5f) * grid - 0.5f).coerceIn(0f, grid - 1f)
        val column = min(gridX.toInt(), grid - 2)
        val row = min(gridY.toInt(), grid - 2)
        val right = gridX - column
        val down = gridY - row
        val cell = start + (row * grid + column) * depth + channel
        out[cell] += value * (1 - right) * (1 - down)
        out[cell + depth] += value * right * (1 - down)
        out[cell + grid * depth] += value * (1 - right) * down
        out[cell + (grid + 1) * depth] += value * right * down
    }
}