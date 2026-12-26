package io.github.l3utterfishlab.gesturezap

import java.text.Normalizer
import java.util.Locale

private val marks = Regex("\\p{M}+")

// Letters that Unicode does not split into a base letter and an accent.
private val spelled = mapOf('ß' to "ss", 'œ' to "oe", 'æ' to "ae", 'ø' to "o", 'ł' to "l", 'đ' to "d", 'ı' to "i")

/** Reduces a name to what can be drawn: Strauß is found with STRAUSS, D’Angelo with DANGELO. */
internal fun normalize(text: String): String = buildString {
    for (char in Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(marks, "")) {
        when (char) {
            '\'', '’', '‘', '`', '´' -> Unit
            '-', '‐', '‑', '–' -> append(' ')
            else -> append(spelled[char] ?: char)
        }
    }
}
