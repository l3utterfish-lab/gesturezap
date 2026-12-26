package io.github.l3utterfishlab.gesturezap

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTextTest {
    @Test
    fun reducesNamesToLettersThatCanBeDrawn() {
        val names = mapOf(
            "Begoña Núñez" to "BEGOÑA NUÑEZ", "Müller" to "MULLER", "Strauß" to "STRAUSS",
            "STRAẞE" to "STRASSE", "François" to "FRANCOIS", "Conceição" to "CONCEICAO",
            "João" to "JOAO", "Cœur" to "COEUR", "D’Angelo" to "DANGELO", "L'Équipe" to "LEQUIPE",
            "Niccolò" to "NICCOLO", "Jean-Pierre" to "JEAN PIERRE"
        )
        for ((name, drawn) in names) assertEquals(normalize(drawn), normalize(name))
        assertEquals("begona", normalize("BEGOÑA"))
    }
}
