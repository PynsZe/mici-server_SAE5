package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AtcCodeTest {

    @Test
    fun `keeps a code of level 5 or 4`() {
        val codes = listOf("L04AB04", "A02AH")

        assertEquals(expected = codes, actual = codes.map { AtcCode(it).value })
    }

    @Test
    fun `refuses a code that is not of level 4 or 5`() {
        listOf("", "L", "L04", "L04A", "L04AB0", "L04AB045", "l04ab04", "L04AB04 ", "104AB04").forEach { code ->
            assertFailsWith<IllegalArgumentException>(message = code) { AtcCode(code) }
        }
    }
}
