import java.util.Random
import kotlin.math.*

const val G = 8; const val E = 5
const val IN = G * G * 4 + E * E + 3
const val OUT = 28 // 27 letters + "more strokes are coming"

fun steady(s: List<P>, gap: Float): List<P> {
    val o = arrayListOf(s[0]); for (p in s) if (hypot(p.x - o.last().x, p.y - o.last().y) >= gap) o.add(p)
    if (o.size == 1) o.add(s.last()) else o[o.lastIndex] = s.last()
    return o
}

fun features(raw: Ink): FloatArray { val gap = 0.04f * max(1e-6f, extent(raw.flatten())); return features0(raw.map { steady(it, gap) }) }
private fun features0(ink: Ink): FloatArray {
    val f = FloatArray(IN)
    var l = Float.MAX_VALUE; var t = l; var r = -l; var b = -l
    for (s in ink) for (p in s) { l = min(l, p.x); r = max(r, p.x); t = min(t, p.y); b = max(b, p.y) }
    val w = r - l; val h = b - t; val m = max(max(w, h), 1e-6f)
    val sx = 1f / max(w, 0.35f * m); val sy = 1f / max(h, 0.35f * m); val cx = (l + r) / 2; val cy = (t + b) / 2
    val step = 0.04f
    for (s in ink) {
        for (i in 1 until s.size) {
            val x0 = (s[i - 1].x - cx) * sx; val y0 = (s[i - 1].y - cy) * sy
            val dx = (s[i].x - cx) * sx - x0; val dy = (s[i].y - cy) * sy - y0
            val len = sqrt(dx * dx + dy * dy); if (len < 1e-6f) continue
            var a = atan2(dy, dx); if (a < 0) a += PI.toFloat()
            val o = a / PI.toFloat() * 4; val o0 = floor(o).toInt(); val fo = o - o0
            val n = ceil(len / step).toInt(); val q = len / n
            for (j in 0 until n) {
                val u = (j + 0.5f) / n
                splat(f, 0, G, 4, x0 + u * dx, y0 + u * dy, o0 and 3, q * (1 - fo))
                splat(f, 0, G, 4, x0 + u * dx, y0 + u * dy, (o0 + 1) and 3, q * fo)
            }
        }
        for (p in listOf(s.first(), s.last())) splat(f, G * G * 4, E, 1, (p.x - cx) * sx, (p.y - cy) * sy, 0, 0.5f)
    }
    for (i in 0 until G * G * 4 + E * E) f[i] = sqrt(f[i]) * 1.5f
    val ratio = w / (w + h + 1e-6f)
    for (i in 0..2) f[G * G * 4 + E * E + i] = max(0f, 1f - abs(ratio - i * 0.25f) * 4)
    return f
}

private fun splat(f: FloatArray, base: Int, g: Int, d: Int, x: Float, y: Float, c: Int, v: Float) {
    val gx = ((x + 0.5f) * g - 0.5f).coerceIn(0f, g - 1f); val gy = ((y + 0.5f) * g - 0.5f).coerceIn(0f, g - 1f)
    val ix = min(gx.toInt(), g - 2); val iy = min(gy.toInt(), g - 2); val fx = gx - ix; val fy = gy - iy
    f[base + (iy * g + ix) * d + c] += v * (1 - fx) * (1 - fy); f[base + (iy * g + ix + 1) * d + c] += v * fx * (1 - fy)
    f[base + ((iy + 1) * g + ix) * d + c] += v * (1 - fx) * fy; f[base + ((iy + 1) * g + ix + 1) * d + c] += v * fx * fy
}

fun augment(ink: Ink, r: Random, k: Float): Ink {
    fun n(s: Float) = (r.nextGaussian().toFloat() * s * k).coerceIn(-2.5f * s, 2.5f * s)
    val e = extent(ink.flatten())
    val rot = n(0.09f); val sh = n(0.12f); val ax = exp(n(0.16f)); val c = cos(rot); val s = sin(rot)
    val f1 = 2f + 4f * r.nextFloat(); val ph = 6.28f * r.nextFloat(); val ph2 = 6.28f * r.nextFloat(); val wob = n(0.015f); val wob2 = n(0.015f)
    return ink.map { st ->
        val dx = n(0.03f); val dy = n(0.03f)
        var a = 0; var z = st.size
        if (st.size > 12) { a = (r.nextFloat() * 0.07f * k * st.size).toInt(); z -= (r.nextFloat() * 0.07f * k * st.size).toInt() }
        st.subList(a, z).map { p ->
            val x = p.x / e; val y = p.y / e
            val x1 = (x + sh * y) * ax + dx + wob * sin(f1 * y * 3 + ph); val y1 = y + dy + wob2 * sin(f1 * x * 3 + ph2)
            P(c * x1 - s * y1, s * x1 + c * y1)
        }
    }
}

class Net(val hid: Int, seed: Long) {
    val rnd = Random(seed)
    val w1 = FloatArray((IN + 1) * hid) { (rnd.nextGaussian() * sqrt(2.0 / 90)).toFloat() * 0.5f }
    val w2 = FloatArray((hid + 1) * OUT) { (rnd.nextGaussian() * sqrt(1.0 / hid)).toFloat() }
    fun hidden(x: FloatArray, h: FloatArray) {
        java.util.Arrays.fill(h, 0f)
        for (i in 0..IN) { val v = if (i == IN) 1f else x[i]; if (v != 0f) { val o = i * hid; for (j in 0 until hid) h[j] += v * w1[o + j] } }
        for (j in 0 until hid) if (h[j] < 0) h[j] = 0f
    }
    fun logits(h: FloatArray, o: FloatArray) {
        java.util.Arrays.fill(o, 0f)
        for (j in 0..hid) { val v = if (j == hid) 1f else h[j]; if (v != 0f) { val b = j * OUT; for (k in 0 until OUT) o[k] += v * w2[b + k] } }
    }
    /** Letter probabilities, then the probability that more strokes follow. */
    fun predict(x: FloatArray): FloatArray {
        val h = FloatArray(hid); val o = FloatArray(OUT); hidden(x, h); logits(h, o); soft(o); return o
    }
}
fun soft(o: FloatArray) {
    var m = -1e9f; for (k in 0 until 27) m = max(m, o[k]); var s = 0f
    for (k in 0 until 27) { o[k] = exp(o[k] - m); s += o[k] }; for (k in 0 until 27) o[k] /= s
    o[27] = 1f / (1f + exp(-o[27]))
}
class Item(val ink: Ink, val y: Int, val more: Boolean, val weight: Float)

fun items(d: List<Sample>, lowerWeight: Float): List<Item> = d.flatMap { s ->
    val wt = if (s.upper) 1f else lowerWeight
    if (wt == 0f) emptyList() else listOf(Item(s.ink, LETTERS.indexOf(s.label), false, wt)) +
        (1 until s.ink.size).map { Item(s.ink.take(it), -1, true, wt) }
}

fun train(data: List<Item>, hid: Int, epochs: Int, aug: Float, seed: Long, drop: Float = 0.25f, wd: Float = 1e-4f): Net {
    val net = Net(hid, seed); val r = Random(seed + 1)
    val params = arrayOf(net.w1, net.w2); val g = params.map { FloatArray(it.size) }; val m = params.map { FloatArray(it.size) }; val v = params.map { FloatArray(it.size) }
    val h = FloatArray(hid); val o = FloatArray(OUT); val dh = FloatArray(hid)
    val idx = data.indices.toMutableList(); var t = 0; val bs = 64; val total = epochs * ((data.size + bs - 1) / bs)
    for (ep in 0 until epochs) {
        idx.shuffle(r)
        for (b0 in idx.indices step bs) {
            val b1 = min(idx.size, b0 + bs); for (a in g) java.util.Arrays.fill(a, 0f)
            for (bi in b0 until b1) {
                val it = data[idx[bi]]; val x = features(if (aug > 0) augment(it.ink, r, aug) else it.ink)
                net.hidden(x, h); for (j in 0 until hid) h[j] = if (r.nextFloat() < drop) 0f else h[j] / (1 - drop)
                net.logits(h, o); soft(o)
                for (k in 0 until 27) o[k] = if (it.y < 0) 0f else (o[k] - (if (k == it.y) 0.95f else 0.05f / 26)) * it.weight
                o[27] = (o[27] - (if (it.more) 1f else 0f)) * it.weight * 0.5f
                for (j in 0 until hid) { var q = 0f; if (h[j] > 0) { val b = j * OUT; for (k in 0 until OUT) q += o[k] * net.w2[b + k] }; dh[j] = q }
                for (j in 0..hid) { val a = if (j == hid) 1f else h[j]; if (a != 0f) { val b = j * OUT; for (k in 0 until OUT) g[1][b + k] += a * o[k] } }
                for (i in 0..IN) { val a = if (i == IN) 1f else x[i]; if (a != 0f) { val b = i * hid; val gg = g[0]; for (j in 0 until hid) gg[b + j] += a * dh[j] } }
            }
            t++; val lr = 0.002f * 0.5f * (1 + cos(PI * t / total)).toFloat() + 1e-5f
            val c1 = 1 - 0.9.pow(t).toFloat(); val c2 = 1 - 0.999.pow(t).toFloat(); val n = 1f / (b1 - b0)
            for (p in 0..1) { val w = params[p]; val gg = g[p]; val mm = m[p]; val vv = v[p]
                for (i in w.indices) { val q = gg[i] * n; mm[i] = 0.9f * mm[i] + 0.1f * q; vv[i] = 0.999f * vv[i] + 0.001f * q * q
                    w[i] -= lr * (mm[i] / c1 / (sqrt(vv[i] / c2) + 1e-7f) + wd * 10 * w[i]) } }
        }
    }
    return net
}
fun argmax(o: FloatArray): Int { var b = 0; for (k in 1 until 27) if (o[k] > o[b]) b = k; return b }