package fr.univnantes.iut.info.mici.server.plugins

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CatalogImportArgumentsTest {

    @TempDir
    lateinit var folder: Path

    @Test
    fun `a folder and a date are read`() {
        val arguments = CatalogImportArguments.parse(listOf(folder.toString(), "2026-11-27"), today = TODAY)

        assertEquals(expected = CatalogImportArguments(folder, LocalDate.of(2026, 11, 27)), actual = arguments)
    }

    @Test
    fun `the date of today is accepted`() {
        val arguments = CatalogImportArguments.parse(listOf(folder.toString(), TODAY.toString()), today = TODAY)

        assertEquals(expected = TODAY, actual = arguments.sourceUpdatedOn)
    }

    @Test
    fun `a missing or extra argument is refused with the usage`() {
        listOf(
            emptyList(),
            listOf(folder.toString()),
            listOf(folder.toString(), "2026-11-27", "extra"),
        ).forEach { args ->
            val error = assertFailsWith<IllegalArgumentException> { CatalogImportArguments.parse(args, today = TODAY) }
            assertContains(charSequence = error.message.orEmpty(), other = "Usage")
        }
    }

    @Test
    fun `a folder that does not exist is refused`() {
        val missing = folder.resolve("missing").toString()

        val error = assertFailsWith<IllegalArgumentException> {
            CatalogImportArguments.parse(listOf(missing, "2026-11-27"), today = TODAY)
        }

        assertContains(charSequence = error.message.orEmpty(), other = missing)
    }

    @Test
    fun `a date that is not yyyy-MM-dd is refused`() {
        listOf("27/11/2026", "2026-02-30", "hier").forEach { date ->
            val error = assertFailsWith<IllegalArgumentException> {
                CatalogImportArguments.parse(listOf(folder.toString(), date), today = TODAY)
            }
            assertContains(charSequence = error.message.orEmpty(), other = date)
        }
    }

    @Test
    fun `a date in the future is refused`() {
        assertFailsWith<IllegalArgumentException> {
            CatalogImportArguments.parse(listOf(folder.toString(), "2026-12-17"), today = TODAY)
        }
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 16)
    }
}
