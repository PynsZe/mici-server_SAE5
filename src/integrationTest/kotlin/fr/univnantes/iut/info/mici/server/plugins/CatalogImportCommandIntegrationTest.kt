package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogImportTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.MedicinalProductTable
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.junit.jupiter.api.BeforeEach
import java.nio.file.Path
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

// The whole command, from the sample BDPM files of the unit tests to the database
class CatalogImportCommandIntegrationTest {

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @Test
    fun `the command imports the sample BDPM files and records the date of the BDPM`() {
        val arguments = CatalogImportArguments(directory = SAMPLE_FILES, sourceUpdatedOn = SOURCE_DATE)

        val summary = runCatalogImport(settings = IntegrationDatabase.config.databaseSettings(), arguments = arguments)

        assertEquals(expected = 3, actual = summary.importedProductCount)
        assertEquals(expected = 3, actual = transaction { MedicinalProductTable.selectAll().count().toInt() })
        val import = transaction { CatalogImportTable.selectAll().single() }
        assertEquals(expected = "succeeded", actual = import[CatalogImportTable.status])
        assertEquals(expected = SOURCE_DATE, actual = import[CatalogImportTable.sourceUpdatedOn])
    }

    private companion object {
        // Gradle runs the tests from the folder of the project
        val SAMPLE_FILES: Path = Path.of("src/test/resources/bdpm")
        val SOURCE_DATE: LocalDate = LocalDate.of(2026, 11, 27)
    }
}
