package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.infrastructure.CatalogImportTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.MedicinalProductTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.SAMPLE_FILES
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase
import fr.univnantes.iut.info.mici.server.testing.IntegrationDatabase.transaction
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals

// The whole command, from the sample BDPM files of the unit tests to the database
class CatalogImportCommandIntegrationTest {

    // A new folder for each test, since JUnit creates an instance per test
    private val filesDirectory: Path = Files.createTempDirectory("catalog-files")

    @BeforeEach
    fun emptyCatalog() {
        IntegrationDatabase.truncateTables()
    }

    @AfterEach
    fun deleteFiles() {
        filesDirectory.toFile().deleteRecursively()
    }

    @Test
    fun `the command imports the sample BDPM files, records the date of the BDPM and publishes the catalog file`() {
        val arguments = CatalogImportArguments(directory = SAMPLE_FILES, sourceUpdatedOn = SOURCE_DATE)

        val outcome = runCatalogImport(
            settings = IntegrationDatabase.config.databaseSettings(),
            arguments = arguments,
            filesDirectory = filesDirectory,
        )

        assertEquals(expected = 3, actual = outcome.summary.importedProductCount)
        assertEquals(expected = 3, actual = transaction { MedicinalProductTable.selectAll().count().toInt() })
        val import = transaction { CatalogImportTable.selectAll().single() }
        assertEquals(expected = "succeeded", actual = import[CatalogImportTable.status])
        assertEquals(expected = SOURCE_DATE, actual = import[CatalogImportTable.sourceUpdatedOn])
        // #41 étape 9 : la commande publie bien le fichier catalog de l'import n° 1
        assertEquals(expected = listOf("catalog-1.db.gz"), actual = outcome.publishedFiles.map { it.fileName })
        assertEquals(expected = true, actual = filesDirectory.resolve("catalog-1.db.gz").exists())
    }

    private companion object {
        val SOURCE_DATE: LocalDate = LocalDate.of(2026, 11, 27)
    }
}
