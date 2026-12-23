package fr.univnantes.iut.info.mici.server.catalog.domain.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SourceFingerprintTest {

    @Test
    fun `keeps a SHA-256 in lowercase hexadecimal`() {
        val sha256 = "0123456789abcdef".repeat(4)

        assertEquals(expected = sha256, actual = SourceFingerprint(sha256).value)
    }

    @Test
    fun `refuses a value that is not 64 lowercase hexadecimal digits`() {
        listOf("", "a".repeat(63), "a".repeat(65), "A".repeat(64), "g".repeat(64), " " + "a".repeat(63))
            .forEach { value ->
                assertFailsWith<IllegalArgumentException>(message = value) { SourceFingerprint(value) }
            }
    }
}
