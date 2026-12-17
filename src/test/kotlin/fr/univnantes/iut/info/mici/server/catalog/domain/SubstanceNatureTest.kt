package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SubstanceNatureTest {

    @Test
    fun `has the codes allowed by the database`() {
        val expected = listOf("SA", "FT")
        assertEquals(expected = expected, actual = SubstanceNature.entries.map { it.code })
    }
}
