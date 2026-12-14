package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CisCodeTest {

    @Test
    fun `keeps a code of 8 digits`() {
        assertEquals(expected = "60234100", actual = CisCode("60234100").value)
    }

    @Test
    fun `refuses a code that is not 8 digits`() {
        listOf("", "6023410", "602341000", "6023410A", " 60234100").forEach { code ->
            assertFailsWith<IllegalArgumentException>(message = code) { CisCode(code) }
        }
    }
}
