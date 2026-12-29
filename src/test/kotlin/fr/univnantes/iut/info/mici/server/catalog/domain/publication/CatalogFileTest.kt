package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class CatalogFileTest {

    @Test
    fun `is named after its file, its version and the start of its sha256`() {
        assertEquals(expected = "catalog-42-aaaaaaaa.db.gz", actual = catalogFile(version = 42).fileName)
    }

    @Test
    fun `two contents of the same version have two names`() {
        assertNotEquals(
            illegal = catalogFile(version = 42).fileName,
            actual = catalogFile(version = 42, sha256 = "c".repeat(64)).fileName,
        )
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
