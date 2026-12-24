package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CatalogManifestTest {

    @Test
    fun `lists one version of a file`() {
        assertEquals(
            expected = listOf(catalogFile(version = 42)),
            actual = CatalogManifest(listOf(catalogFile(version = 42))).files,
        )
    }

    @Test
    fun `refuses an empty manifest`() {
        assertFailsWith<IllegalArgumentException> { CatalogManifest(emptyList()) }
    }

    @Test
    fun `refuses two versions of the same file`() {
        assertFailsWith<IllegalArgumentException> {
            CatalogManifest(listOf(catalogFile(version = 41), catalogFile(version = 42)))
        }
    }
}
