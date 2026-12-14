package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CatalogImportRulesTest {

    private fun check(source: Int, active: Int) =
        CatalogImportRules(sourceProductCount = source, activeProductCount = active).check()

    @Test
    fun `accepts the first import`() {
        check(source = 15_845, active = 0)
    }

    @Test
    fun `accepts a source as big as the catalog, or bigger`() {
        check(source = 1_000, active = 1_000)
        check(source = 1_200, active = 1_000)
    }

    @Test
    fun `accepts a source with exactly 10 percent fewer products`() {
        check(source = 900, active = 1_000)
    }

    @Test
    fun `refuses a source with more than 10 percent fewer products`() {
        assertFailsWith<IllegalStateException> { check(source = 899, active = 1_000) }
    }

    @Test
    fun `refuses an empty source, even for the first import`() {
        assertFailsWith<IllegalStateException> { check(source = 0, active = 1_000) }
        assertFailsWith<IllegalStateException> { check(source = 0, active = 0) }
    }

    @Test
    fun `gives both counts when it refuses, for the import log`() {
        val error = assertFailsWith<IllegalStateException> { check(source = 8_000, active = 15_845) }
        val message = error.message.orEmpty()
        assertContains(charSequence = message, other = "8000")
        assertContains(charSequence = message, other = "15845")
    }

    @Test
    fun `accepts zero and positive counts`() {
        listOf(0 to 0, 0 to 1_000, 1_000 to 0, 1_000 to 1_000).forEach { (source, active) ->
            val rules = CatalogImportRules(sourceProductCount = source, activeProductCount = active)
            assertEquals(expected = source to active, actual = rules.sourceProductCount to rules.activeProductCount)
        }
    }

    @Test
    fun `refuses a negative number of products in the source`() {
        assertFailsWith<IllegalArgumentException> {
            CatalogImportRules(sourceProductCount = -1, activeProductCount = 1_000)
        }
    }

    @Test
    fun `refuses a negative number of active products`() {
        val error = assertFailsWith<IllegalArgumentException> {
            CatalogImportRules(sourceProductCount = 1_000, activeProductCount = -1)
        }
        assertContains(charSequence = error.message.orEmpty(), other = "activeProductCount")
    }
}
