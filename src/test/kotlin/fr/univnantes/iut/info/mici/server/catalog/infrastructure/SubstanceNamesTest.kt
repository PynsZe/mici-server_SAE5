package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Names and counts taken from CIS_COMPO_bdpm.txt of 27/11/2026
class SubstanceNamesTest {

    @Test
    fun `a single name is kept`() {
        assertEquals(expected = "MERCAPTOPURINE", actual = preferredSubstanceName(mapOf("MERCAPTOPURINE" to 2)))
    }

    @Test
    fun `the most frequent name wins`() {
        val names = mapOf("TRAMADOL (CHLORHYDRATE DE)" to 1, "CHLORHYDRATE DE TRAMADOL" to 97)

        assertEquals(expected = "CHLORHYDRATE DE TRAMADOL", actual = preferredSubstanceName(names))
    }

    @Test
    fun `the most frequent name wins even with parentheses`() {
        val names = mapOf("ACÉTYLSALICYLATE DE DL-LYSINE" to 1, "DL-LYSINE (ACÉTYLSALICYLATE DE)" to 10)

        assertEquals(expected = "DL-LYSINE (ACÉTYLSALICYLATE DE)", actual = preferredSubstanceName(names))
    }

    @Test
    fun `on a tie, the name without parentheses wins even when it comes later in alphabetical order`() {
        val names = mapOf("SODIUM (PHÉNYLBUTYRATE DE)" to 2, "PHÉNYLBUTYRATE DE SODIUM" to 2)
        val reversed = mapOf("CÉTHEXONIUM (BROMURE DE)" to 2, "BROMURE DE CÉTHEXONIUM" to 2)
        val laterInAlphabet = mapOf("ABC (SEL DE)" to 2, "SEL DE ABC" to 2)

        assertEquals(expected = "PHÉNYLBUTYRATE DE SODIUM", actual = preferredSubstanceName(names))
        assertEquals(expected = "BROMURE DE CÉTHEXONIUM", actual = preferredSubstanceName(reversed))
        assertEquals(expected = "SEL DE ABC", actual = preferredSubstanceName(laterInAlphabet))
    }

    @Test
    fun `on a tie without parentheses, the first name in alphabetical order wins`() {
        val names = mapOf("SULFATE DE ZINC HEPTAHYDRATÉ" to 2, "SULFATE DE ZINC" to 2)

        assertEquals(expected = "SULFATE DE ZINC", actual = preferredSubstanceName(names))
    }

    @Test
    fun `the choice does not depend on the order of the names`() {
        val names = listOf("L-CARNITINE" to 1, "LÉVOCARNITINE" to 1)

        assertEquals(
            expected = preferredSubstanceName(names.toMap()),
            actual = preferredSubstanceName(names.reversed().toMap()),
        )
    }

    @Test
    fun `a substance without a name is refused`() {
        assertFailsWith<IllegalArgumentException> { preferredSubstanceName(emptyMap()) }
    }
}
