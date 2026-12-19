package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// #41 étape 3 : test du domaine (règle Konsist 12 : chaque classe du domaine a sa classe XxxTest)
class CatalogFileTest {

    @Test
    fun `is named after its file and its version`() {
        assertEquals(expected = "catalog-42.db.gz", actual = catalogFile(version = 42).fileName)
    }

    @Test
    fun `keeps a file of one byte`() {
        assertEquals(expected = 1, actual = catalogFile(sizeBytes = 1).sizeBytes)
    }

    @Test
    fun `refuses an empty file`() {
        listOf(0L, -1L).forEach { size ->
            assertFailsWith<IllegalArgumentException>(message = "$size") { catalogFile(sizeBytes = size) }
        }
    }
}
