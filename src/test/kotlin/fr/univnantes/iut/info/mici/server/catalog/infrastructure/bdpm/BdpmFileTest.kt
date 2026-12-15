package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class BdpmFileTest {

    @TempDir
    lateinit var directory: Path

    private enum class TwoColumns { FIRST, SECOND }

    private fun file(content: ByteArray): Path = directory.resolve("CIS_test.txt").also { Files.write(it, content) }

    private fun readPairs(path: Path): List<Pair<String, String>> = readBdpmFile(
        path = path,
        columns = TwoColumns.entries,
    ) { it[TwoColumns.FIRST] to it[TwoColumns.SECOND] }.toList()

    @Test
    fun `decodes a file in UTF-8`() {
        assertEquals(
            expected = "Présentation d’un médicament",
            actual = decodeBdpm("Présentation d’un médicament".toByteArray()),
        )
    }

    @Test
    fun `decodes a file in Windows-1252, as most BDPM files are`() {
        val bytes = "Médicament d’exemple".toByteArray(charset("windows-1252"))
        assertEquals(expected = "Médicament d’exemple", actual = decodeBdpm(bytes))
    }

    @Test
    fun `reads the fields separated by tabs, trimmed, with CRLF line endings and blank lines`() {
        val path = file("a$TAB b $CRLF${CRLF}c${TAB}d$CRLF".toByteArray())
        assertEquals(expected = listOf("a" to "b", "c" to "d"), actual = readPairs(path))
    }

    @Test
    fun `reads the file again each time the lines are read`() {
        val lines = readBdpmFile(path = file("a${TAB}b$LF".toByteArray()), columns = TwoColumns.entries) { it.first() }
        assertEquals(expected = listOf("a", "a"), actual = lines.toList() + lines.toList())
    }

    @Test
    fun `refuses a line without the expected number of fields, with the file and the line`() {
        val path = file("a${TAB}b${LF}c${TAB}d${TAB}e$LF".toByteArray())
        val error = assertFailsWith<IllegalStateException> { readPairs(path) }
        assertContains(charSequence = error.message.orEmpty(), other = "CIS_test.txt, line 2")
    }

    @Test
    fun `refuses a line the mapper cannot read, with the file, the line and the cause`() {
        val path = file("1${TAB}2${LF}three${TAB}4$LF".toByteArray())
        val error = assertFailsWith<IllegalStateException> {
            readBdpmFile(
                path = path,
                columns = TwoColumns.entries,
            ) { BdpmFormats.integer(it[TwoColumns.FIRST]) }.toList()
        }
        assertContains(
            charSequence = error.message.orEmpty(),
            other = "CIS_test.txt, line 2: unreadable number 'three'",
        )
        assertIs<IllegalArgumentException>(error.cause)
    }

    private companion object {
        const val TAB = "\t"
        const val LF = "\n"
        const val CRLF = "\r\n"
    }
}
