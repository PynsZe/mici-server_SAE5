package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class Cip13Test {

    @Test
    fun `keeps a code of 13 digits`() {
        assertEquals(expected = "3400936403114", actual = Cip13("3400936403114").value)
    }

    @Test
    fun `refuses a code that is not 13 digits`() {
        listOf("", "340093640311", "34009364031145", "340093640311X").forEach { code ->
            assertFailsWith<IllegalArgumentException>(message = code) { Cip13(code) }
        }
    }
}
