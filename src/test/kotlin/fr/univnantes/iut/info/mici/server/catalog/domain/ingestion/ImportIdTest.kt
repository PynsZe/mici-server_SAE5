package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ImportIdTest {

    @Test
    fun `keeps its value`() {
        assertEquals(expected = 42L, actual = ImportId(42L).value)
    }

    @Test
    fun `is equal to an id of the same value only`() {
        assertEquals(expected = ImportId(1L), actual = ImportId(1L))
        assertNotEquals(illegal = ImportId(1L), actual = ImportId(2L))
    }
}
