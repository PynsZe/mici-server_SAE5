package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class Sha256Test {

    @Test
    fun `keeps 64 lowercase hexadecimal characters`() {
        val digest = "0123456789abcdef".repeat(4)

        assertEquals(expected = digest, actual = Sha256(digest).value)
    }

    @Test
    fun `its prefix is its first 8 characters`() {
        assertEquals(expected = "01234567", actual = Sha256("0123456789abcdef".repeat(4)).prefix)
    }

    @Test
    fun `refuses anything else`() {
        listOf("", "a".repeat(63), "a".repeat(65), "A".repeat(64), "g".repeat(64), " " + "a".repeat(63)).forEach {
            assertFailsWith<IllegalArgumentException>(message = it) { Sha256(it) }
        }
    }
}
