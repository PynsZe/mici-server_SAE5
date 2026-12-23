package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.application.GenerateCatalogFiles
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication.ExposedCatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication.SqliteCatalogFileBuilder
import io.ktor.server.config.ApplicationConfig
import org.jetbrains.exposed.v1.jdbc.Database
import org.slf4j.Logger
import java.nio.file.Files
import java.nio.file.Path

/**
* Reads the folder of the catalog files from the catalogFiles section of the configuration (CATALOG_FILES_DIR), and
* creates it when it is missing.
*/
fun ApplicationConfig.catalogFilesDirectory(): Path =
    Files.createDirectories(Path.of(property("catalogFiles.directory").getString()))

/**
 * Wires the generation of the catalog files: built and published in the same folder, so that publishing is a rename.
 *
 * @param database database that holds the catalog and the list of the published files.
 * @param directory folder of the published files.
 */
fun generateCatalogFiles(database: Database, directory: Path) = GenerateCatalogFiles(
    builder = SqliteCatalogFileBuilder(database = database, directory = directory),
    filesRepository = ExposedCatalogFileRepository(database = database, directory = directory),
)

// Same lines for the import command and the automatic refresh
internal fun Logger.logPublishedFiles(files: List<CatalogFile>) {
    if (files.isEmpty()) info("Catalog files unchanged: no new version")
    files.forEach { file ->
        info(
            "Published {}: {} bytes, sha256 {}",
            file.fileName,
            file.sizeBytes,
            file.sha256.value,
        )
    }
}
