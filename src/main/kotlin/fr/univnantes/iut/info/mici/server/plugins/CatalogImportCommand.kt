package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ExposedCatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmCatalogueSource
import io.ktor.server.config.ConfigLoader
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.Database
import org.slf4j.LoggerFactory

/**
 * Imports the BDPM files of a folder into the catalog: opens the database, applies the migrations, runs the import,
 * then closes the database. A failed import is recorded in catalog_import, then thrown again.
 *
 * @param settings where the database is.
 * @param arguments folder and date of the BDPM files.
 */
fun runCatalogImport(settings: DatabaseSettings, arguments: CatalogImportArguments): ImportSummary =
    openDataSource(settings).use { dataSource ->
        migrate(dataSource)
        val importCatalog = ImportCatalog(ExposedCatalogImportRepository(Database.connect(dataSource)))
        val source = BdpmCatalogueSource(directory = arguments.directory, updatedOn = arguments.sourceUpdatedOn)
        runBlocking { importCatalog(source) }
    }

/**
 * Entry point of `./gradlew importCatalog`, outside the server: reads the database from application.yaml, like the
 * server, then imports the BDPM files. Ends with an exception, and a non-zero exit code, when the import fails.
 */
fun main(args: Array<String>) {
    val arguments = CatalogImportArguments.parse(args.toList())
    val settings = ConfigLoader.load("application.yaml").databaseSettings()
    val summary = runCatalogImport(settings = settings, arguments = arguments)
    LoggerFactory
        .getLogger("CatalogImport")
        .info("Catalog imported from {}, BDPM of {}: {}", arguments.directory, arguments.sourceUpdatedOn, summary)
}
