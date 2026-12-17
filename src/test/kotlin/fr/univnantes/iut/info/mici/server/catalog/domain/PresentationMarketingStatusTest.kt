package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class PresentationMarketingStatusTest {

    @Test
    fun `has the codes allowed by the database`() {
        val expected = listOf("declared", "discontinued", "suspended", "resumed")
        assertEquals(expected = expected, actual = PresentationMarketingStatus.entries.map { it.code })
    }
}
