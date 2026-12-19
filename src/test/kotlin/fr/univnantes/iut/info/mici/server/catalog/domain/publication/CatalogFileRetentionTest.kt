package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// #41 étape 3 : test du domaine (règle Konsist 12 : chaque classe du domaine a sa classe XxxTest)
class CatalogFileRetentionTest {

    @Test
    fun `keeps the 3 most recent versions by default`() {
        val files = listOf(2L, 4L, 1L, 3L).map { catalogFile(version = it) }

        assertEquals(expected = listOf(catalogFile(version = 1)), actual = CatalogFileRetention().expired(files))
    }

    @Test
    fun `deletes nothing while there are not more versions than kept`() {
        val files = listOf(1L, 2L, 3L).map { catalogFile(version = it) }

        assertEquals(expected = emptyList(), actual = CatalogFileRetention().expired(files))
    }

    @Test
    fun `deletes the oldest versions first`() {
        val files = listOf(5L, 9L, 7L, 6L).map { catalogFile(version = it) }

        assertEquals(
            expected = listOf(catalogFile(version = 6), catalogFile(version = 5)),
            actual = CatalogFileRetention(keptVersions = 2).expired(files),
        )
    }

    @Test
    fun `keeps at least one version`() {
        assertEquals(expected = 1, actual = CatalogFileRetention(keptVersions = 1).keptVersions)
        listOf(0, -1).forEach { kept ->
            assertFailsWith<IllegalArgumentException>(message = "$kept") { CatalogFileRetention(keptVersions = kept) }
        }
    }
}
