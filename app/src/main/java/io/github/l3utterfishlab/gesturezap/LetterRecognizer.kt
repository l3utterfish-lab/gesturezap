package io.github.l3utterfishlab.gesturezap

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

internal data class InkPoint(val x: Float, val y: Float)

/** Matches the shape of the ink independently of stroke order and direction. */
internal object LetterRecognizer {
    private val templates = mapOf(
        'A' to "09 40 89|25 65", 'B' to "09 00 50 72 53 04|04 54 86 77 59 09",
        'C' to "81 60 30 02 07 39 69 88", 'D' to "09 00 40 72 84 86 69 09",
        'E' to "80 00 09 89|04 64", 'F' to "80 00 09|04 64",
        'G' to "81 60 30 03 07 39 69 88 85 45", 'H' to "00 09|80 89|04 84",
        'I' to "00 80|40 49|09 89", 'J' to "20 80|60 67 49 19 07",
        'K' to "00 09|80 04 89", 'L' to "00 09 89",
        'M' to "09 00 45 80 89", 'N' to "09 00 89 80",
        'O' to "40 20 02 07 29 69 87 82 60 40", 'P' to "09 00 50 82 83 54 04",
        'Q' to "40 20 02 07 29 69 87 82 60 40|56 99", 'R' to "09 00 50 82 83 54 04|44 89",
        'S' to "81 60 20 02 03 24 65 86 87 69 29 08", 'T' to "00 80|40 49",
        'U' to "00 07 29 69 87 80", 'V' to "00 49 80",
        'W' to "00 29 44 69 80", 'X' to "00 89|80 09",
        'Y' to "00 44 80|44 49", 'Z' to "00 80 09 89"
    ).mapValues { listOf(it.value) }.toMutableMap().apply {
        getValue('H').let { put('H', it + listOf("09 00|80 89 84 04", "00 09|80 84 04|84 89", "00 04 84 80|89 84 04 09")) }
        getValue('P').let { put('P', it + listOf("09 00|00 50 72 73 54 04", "09 00 60 81 83 64 04", "40 20 02 07 09|00 60 82 73 04")) }
        getValue('R').let { put('R', it + listOf("09 00 50 72 73 54 04 89", "00 50 81 83 64 04 89|00 09", "09 00 60 81 82 63 03 89", "09 00 60 82 64 04 49", "00 50 72 73 54 04|00 09|04 89")) }
        getValue('I').let { put('I', it + "00 09") }
    }.flatMap { (letter, shapes) ->
        shapes.map { shape ->
            letter to sample(shape.split('|').map { stroke ->
                stroke.split(' ').map { InkPoint(it[0].digitToInt().toFloat(), it[1].digitToInt().toFloat()) }
            })
        }
    }

    fun recognize(strokes: List<List<InkPoint>>): Char? {
        val ink = sample(strokes)
        if (ink.isEmpty()) return null
        var bestLetter: Char? = null
        var bestDistance = 0.19
        for ((letter, shape) in templates) {
            val score = distance(ink, shape)
            if (score < bestDistance) {
                bestDistance = score
                bestLetter = letter
            }
        }
        return bestLetter
    }

    private fun sample(strokes: List<List<InkPoint>>): List<InkPoint> {
        val points = strokes.flatten()
        if (points.size < 2) return emptyList()
        val left = points.minOf { it.x }
        val top = points.minOf { it.y }
        val width = points.maxOf { it.x } - left
        val height = points.maxOf { it.y } - top
        val scale = max(width, height)
        if (scale <= 0f) return emptyList()

        return buildList {
            for (stroke in strokes) {
                val normalized = stroke.map {
                    InkPoint((it.x - left - width / 2) / scale, (it.y - top - height / 2) / scale)
                }
                normalized.firstOrNull()?.let { add(it) }
                for ((start, end) in normalized.zipWithNext()) {
                    val steps = ceil(hypot(end.x - start.x, end.y - start.y) / 0.03f).toInt()
                    for (step in 1..steps) {
                        val fraction = step.toFloat() / steps
                        add(InkPoint(start.x + fraction * (end.x - start.x), start.y + fraction * (end.y - start.y)))
                    }
                }
            }
        }
    }

    private fun distance(first: List<InkPoint>, second: List<InkPoint>): Double =
        sqrt((meanSquaredDistance(first, second) + meanSquaredDistance(second, first)) / 2)

    private fun meanSquaredDistance(source: List<InkPoint>, target: List<InkPoint>): Double =
        source.map { point ->
            target.minOf { other ->
                val dx = point.x - other.x
                val dy = point.y - other.y
                (dx * dx + dy * dy).toDouble()
            }
        }.average()
}
