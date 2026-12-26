import java.io.DataOutputStream
import java.io.FileOutputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * DATA=path/to/ujipenchars2.txt gradle run
 *
 * Prints the accuracy with writers left out of the training, then trains with everybody and writes
 * letters.bin. [features] must stay identical to the function in the app's LetterRecognizer.
 */
fun main() {
    val all = load(System.getenv("DATA"))
    val writers = all.map { it.writer }.distinct().sorted()
    val pool = Executors.newFixedThreadPool(5)
    val results = (0 until 5).map { fold ->
        pool.submit(Callable {
            fun out(s: Sample) = writers.indexOf(s.writer) % 5 == fold
            val net = train(items(all.filterNot(::out), 0.2f), 96, 150, 1.2f, 7L + fold)
            all.filter(::out).map { it to LETTERS[argmax(net.predict(features(it.ink)))] }
        })
    }.flatMap { it.get() }
    pool.shutdown()
    for (upper in listOf(true, false)) {
        val group = results.filter { it.first.upper == upper }
        println((if (upper) "capitals" else "lowercase") + ": %.1f %%".format(100.0 * group.count { it.first.label == it.second } / group.size))
    }
    for (c in LETTERS) {
        val group = results.filter { it.first.upper && it.first.label == c }
        val wrong = group.filter { it.second != c }.groupingBy { it.second }.eachCount().entries.sortedByDescending { it.value }
        println("$c %3d %%  %s".format(100 * (group.size - wrong.sumOf { it.value }) / group.size, wrong.joinToString(" ") { "${it.key}:${it.value}" }))
    }
    val net = train(items(all, 0.2f), 96, 300, 1.2f, 2026L)
    DataOutputStream(FileOutputStream("letters.bin")).use { out ->
        for (w in listOf(net.w1, net.w2)) {
            val scale = w.maxOf { abs(it) } / 127f
            out.writeFloat(scale)
            out.write(ByteArray(w.size) { (w[it] / scale).roundToInt().toByte() })
        }
    }
}