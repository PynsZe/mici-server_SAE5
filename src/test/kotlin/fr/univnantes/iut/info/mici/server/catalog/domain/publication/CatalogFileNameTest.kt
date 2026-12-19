package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogFileNameTest {

    @Test
    fun `gives the names of docs api-catalog md`() {
        assertEquals(expected = listOf("catalog"), actual = CatalogFileName.entries.map { it.value })
    }
}
