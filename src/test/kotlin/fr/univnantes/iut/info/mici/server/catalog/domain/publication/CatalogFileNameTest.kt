package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals

// #41 étape 3 : test du domaine (règle Konsist 12 : chaque classe du domaine a sa classe XxxTest)
class CatalogFileNameTest {

    @Test
    fun `gives the names of docs api-catalog md`() {
        assertEquals(expected = listOf("catalog"), actual = CatalogFileName.entries.map { it.value })
    }
}
