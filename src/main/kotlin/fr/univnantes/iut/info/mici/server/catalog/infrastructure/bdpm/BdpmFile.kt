package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import kotlin.enums.EnumEntries

private val WINDOWS_1252: Charset = Charset.forName("windows-1252")

/**
 * Decodes a file of the BDPM. Its files do not share one encoding: CIS_CIP_bdpm.txt is in UTF-8, the others in
 * Windows-1252 (spike of 15/12/2026). A text with accents in Windows-1252 is almost never valid UTF-8, so the file is
 * read as UTF-8 when it is valid UTF-8, and as Windows-1252 otherwise.
 */
internal fun decodeBdpm(bytes: ByteArray): String = try {
    Charsets.UTF_8
        .newDecoder()
        .decode(ByteBuffer.wrap(bytes))
        .toString()
} catch (ignored: CharacterCodingException) {
    String(bytes, WINDOWS_1252)
}

/**
 * Reads a file of the BDPM: one line per row, fields separated by tabs, no header. Blank lines are skipped and every
 * field is trimmed. The file is read again each time the sequence is iterated.
 *
 * @throws IllegalStateException if a line does not have one field per entry of [columns] or [mapper] refuses it; the
 * message gives the file name and the line number.
 */
internal fun <T> readBdpmFile(path: Path, columns: EnumEntries<*>, mapper: (List<String>) -> T): Sequence<T> =
    sequence {
        decodeBdpm(Files.readAllBytes(path))
            .lineSequence() // cute the lines and handle \n and \r\n
            .forEachIndexed { index, line ->
                if (line.isNotBlank()) {
                    yield(
                        mapLine(
                            path = path,
                            lineNumber = index + 1,
                            line = line,
                            columnCount = columns.size,
                            mapper = mapper,
                        ),
                    )
                }
            }
    }

private fun <T> mapLine(path: Path, lineNumber: Int, line: String, columnCount: Int, mapper: (List<String>) -> T): T {
    val where = "${path.fileName}, line $lineNumber"
    val fields = line.split('\t').map(String::trim) // String::trim equals to { it.trim() }
    check(fields.size == columnCount) { "$where: $columnCount fields expected, ${fields.size} found" }
    return try {
        mapper(fields)
    } catch (e: IllegalArgumentException) {
        throw IllegalStateException("$where: ${e.message ?: e::class.simpleName}", e)
    }
}
