import java.io.File
import kotlin.math.*

class P(@JvmField val x: Float, @JvmField val y: Float)
typealias Ink = List<List<P>>
class Sample(val label: Char, val upper: Boolean, val writer: String, val test: Boolean, val ink: Ink, val raw: Ink)

const val LETTERS = "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ"

fun extent(pts: List<P>): Float = max(pts.maxOf { it.x } - pts.minOf { it.x }, pts.maxOf { it.y } - pts.minOf { it.y })

/** Same rule as the app: a touch that does not move is a tap and never becomes ink. */
fun dropTaps(ink: Ink): Ink { val e = extent(ink.flatten()); return ink.filter { extent(it) > 0.06f * e } }

fun load(path: String): List<Sample> {
    val out = ArrayList<Sample>()
    var ch = ""; var id = ""; var strokes = ArrayList<List<P>>()
    fun flush() {
        if (ch.length == 1 && ch.uppercase()[0] in LETTERS && strokes.isNotEmpty()) {
            val clean = dropTaps(strokes)
            if (clean.isNotEmpty()) out.add(Sample(ch.uppercase()[0], ch[0].isUpperCase(), id.substringBeforeLast('-'), id.startsWith("tst"), clean, strokes))
        }
    }
    File(path).forEachLine(Charsets.UTF_8) { line ->
        val t = line.trim()
        when {
            t.startsWith("WORD ") -> { flush(); val f = t.split(' '); ch = f[1]; id = f[2]; strokes = ArrayList() }
            t.startsWith("POINTS ") -> {
                val v = t.substringAfter('#').trim().split(' ').map { it.toFloat() }
                strokes.add(v.chunked(2).map { P(it[0], it[1]) })
            }
        }
    }
    flush()
    return out
}