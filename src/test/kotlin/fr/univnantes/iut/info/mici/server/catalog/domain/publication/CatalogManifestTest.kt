package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class CatalogManifestTest {

    @Test
    fun `lists one version of a file`() {
        assertEquals(
            expected = listOf(catalogFile(version = 42)),
            actual = CatalogManifest(listOf(catalogFile(version = 42))).files,
        )
    }

    @Test
    fun `the etag holds the version and the source date of the file`() {
        assertEquals(expected = "42-2026-11-20", actual = CatalogManifest(listOf(catalogFile(version = 42))).etag)
    }

    @Test
    fun `the etag tells an unknown source date`() {
        assertEquals(
            expected = "42-unknown",
            actual = CatalogManifest(listOf(catalogFile(version = 42, sourceUpdatedOn = null))).etag,
        )
    }

    @Test
    fun `the etag changes when only the source date changes`() {
        assertNotEquals(
            illegal = CatalogManifest(listOf(catalogFile(version = 42))).etag,
            actual = CatalogManifest(
                listOf(catalogFile(version = 42, sourceUpdatedOn = LocalDate.of(2026, 12, 1))),
            ).etag,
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
