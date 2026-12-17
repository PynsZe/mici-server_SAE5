package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class AuthorizationStatusTest {

    @Test
    fun `has the codes allowed by the database`() {
        val expected = listOf("active", "abrogated", "suspended", "withdrawn", "archived")
        assertEquals(expected = expected, actual = AuthorizationStatus.entries.map { it.code })
    }
}
