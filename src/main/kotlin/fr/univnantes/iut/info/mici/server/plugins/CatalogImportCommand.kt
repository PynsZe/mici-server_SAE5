package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.application.ImportCatalog
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ExposedCatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmCatalogueSource
import io.ktor.server.config.ConfigLoader
import io.ktor.server.config.configLoaders
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.Database
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * Imports the BDPM files of a folder into the catalog, then generates the files the phone downloads: opens the
 * database, applies the migrations, runs the import and the generation, then closes the database. A failed import is
 * recorded in catalog_import, then thrown again; a failed generation is thrown, and the import stays succeeded.
 *
 * @param settings where the database is.
 * @param arguments folder and date of the BDPM files.
 * @param filesDirectory folder of the published catalog files.
 */
fun runCatalogImport(
    settings: DatabaseSettings,
    arguments: CatalogImportArguments,
    filesDirectory: Path,
): CatalogImportOutcome = openDataSource(settings).use { dataSource ->
    migrate(dataSource)
    val database = Database.connect(dataSource)
    val importCatalog = ImportCatalog(ExposedCatalogImportRepository(database = database))

    val generateCatalogFiles = generateCatalogFiles(database = database, directory = filesDirectory)
    val source = BdpmCatalogueSource(directory = arguments.directory, updatedOn = arguments.sourceUpdatedOn)

    runBlocking {
        val summary = importCatalog(source)
        CatalogImportOutcome(summary = summary, publishedFiles = generateCatalogFiles())
    }
}

/**
 * Entry point of `./gradlew importCatalog`, outside the server: reads the database from application.yaml, like the
 * server, then imports the BDPM files. Ends with an exception, and a non-zero exit code, when the import fails.
 */
fun main(args: Array<String>) {
    val arguments = CatalogImportArguments.parse(args.toList())
    val config = ConfigLoader.load("application.yaml")

    val outcome = runCatalogImport(
        settings = config.databaseSettings(),
        arguments = arguments,
        filesDirectory = config.catalogFilesDirectory(),
    )
    val logger = LoggerFactory.getLogger("CatalogImport")
    logger.info(
        "Catalog imported from {}, BDPM of {}: {}",
        arguments.directory,
        arguments.sourceUpdatedOn,
        outcome.summary,
    )
    if (outcome.publishedFiles.isEmpty()) logger.info("Catalog files unchanged: no new version")
    outcome.publishedFiles.forEach { file ->
        logger.info("Published {}: {} bytes, sha256 {}", file.fileName, file.sizeBytes, file.sha256.value)
    }
}
