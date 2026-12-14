package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ProductMarketingStatusTest {

    @Test
    fun `has the codes allowed by the database`() {
        val expected = listOf("marketed", "not_marketed")
        assertEquals(expected = expected, actual = ProductMarketingStatus.entries.map { it.code })
    }
}
