package io.github.l3utterfishlab.gesturezap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test with real capitals by 20 people (UJIpenchars2). The shipped model has also been
 * trained with them, so this does not measure accuracy with new people: tools/training does.
 */
class LetterRecognizerTest {
    private class Sample(val letter: Char, val strokes: List<List<InkPoint>>)

    private val samples = javaClass.getResourceAsStream("/uji-capitals.txt")!!.reader(Charsets.UTF_8).readLines().map { line ->
        val parts = line.split('|')
        Sample(parts[0][0], parts.drop(1).map { stroke ->
            stroke.split(' ').chunked(2).map { (x, y) -> InkPoint(x.toFloat(), y.toFloat()) }
        })
    }

    private fun accuracy(samples: List<Sample>, change: (List<List<InkPoint>>) -> List<List<InkPoint>> = { it }) =
        samples.count { LetterRecognizer.recognize(change(it.strokes))?.letter == it.letter }.toDouble() / samples.size

    @Test
    fun recognizesEveryLetter() {
        assertEquals(1080, samples.size)
        assertTrue("total ${accuracy(samples)}", accuracy(samples) >= 0.97)
        for ((letter, group) in samples.groupBy { it.letter }) {
            assertTrue("$letter ${accuracy(group)}", accuracy(group) >= 0.85)
        }
    }

    @Test
    fun ignoresSizePositionOrderAndDirection() {
        val expected = accuracy(samples)
        assertEquals(expected, accuracy(samples) { ink -> ink.map { s -> s.map { InkPoint(it.x * 0.3f + 40, it.y * 0.3f + 900) } } }, 0.004)
        assertEquals(expected, accuracy(samples) { ink -> ink.map { s -> s.map { InkPoint(it.x * 4 + 7, it.y * 4 + 3) } } }, 0.004)
        assertEquals(expected, accuracy(samples) { ink -> ink.reversed().map { it.reversed() } }, 0.004)
    }

    @Test
    fun toleratesFastWritingWithFewPoints() {
        val fast = accuracy(samples) { ink -> ink.map { s -> s.filterIndexed { i, _ -> i % 4 == 0 || i == s.lastIndex } } }
        assertTrue("fast $fast", fast >= 0.95)
    }

    @Test
    fun waitsForLettersThatAreNotFinished() {
        val unfinished = samples.flatMap { s -> (1 until s.strokes.size).map { s.strokes.take(it) } }
        val held = unfinished.count { LetterRecognizer.recognize(it)!!.unfinished > 0.1f }.toDouble() / unfinished.size
        assertTrue("held $held", held >= 0.95)
    }

    @Test
    fun ignoresEmptyInk() {
        assertNull(LetterRecognizer.recognize(emptyList()))
        assertNull(LetterRecognizer.recognize(listOf(listOf(InkPoint(5f, 5f), InkPoint(5f, 5f)))))
    }
}