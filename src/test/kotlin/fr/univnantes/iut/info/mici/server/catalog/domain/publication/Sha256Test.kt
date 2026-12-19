package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// #41 étape 3 : test du domaine (règle Konsist 12 : chaque classe du domaine a sa classe XxxTest)
class Sha256Test {

    @Test
    fun `keeps 64 lowercase hexadecimal characters`() {
        val digest = "0123456789abcdef".repeat(4)

        assertEquals(expected = digest, actual = Sha256(digest).value)
    }

    @Test
    fun `refuses anything else`() {
        listOf("", "a".repeat(63), "a".repeat(65), "A".repeat(64), "g".repeat(64), " " + "a".repeat(63)).forEach {
            assertFailsWith<IllegalArgumentException>(message = it) { Sha256(it) }
        }
    }
}
