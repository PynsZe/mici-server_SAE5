package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ImportSummaryTest {

    private fun summary(products: Int = 0, presentations: Int = 0, withdrawn: Int = 0) = ImportSummary(
        importedProductCount = products,
        importedPresentationCount = presentations,
        newlyWithdrawnCount = withdrawn,
    )

    @Test
    fun `keeps its counts`() {
        val summary =
            ImportSummary(importedProductCount = 15_845, importedPresentationCount = 20_000, newlyWithdrawnCount = 3)
        assertEquals(
            expected = listOf(15_845, 20_000, 3),
            actual = summary.run {
                listOf(importedProductCount, importedPresentationCount, newlyWithdrawnCount)
            },
        )
    }

    @Test
    fun `accepts an import that changes nothing`() {
        assertEquals(
            expected = 0,
            actual = ImportSummary(
                importedProductCount = 0,
                importedPresentationCount = 0,
                newlyWithdrawnCount = 0,
            ).newlyWithdrawnCount,
        )
    }

    @Test
    fun `refuses a negative count`() {
        assertFailsWith<IllegalArgumentException> { summary(products = -1) }
        assertFailsWith<IllegalArgumentException> { summary(presentations = -1) }
        assertFailsWith<IllegalArgumentException> { summary(withdrawn = -1) }
    }
}
