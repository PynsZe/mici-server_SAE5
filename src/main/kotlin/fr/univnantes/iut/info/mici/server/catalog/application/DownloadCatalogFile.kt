package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import java.nio.file.Path

/**
 * Finds a catalog file the phone asked for, among the published ones only.
 *
 * @param filesRepository published versions of the files.
 */
class DownloadCatalogFile(private val filesRepository: CatalogFileRepository) {
    /**
     * Looks for the name in the list of the kept versions whose file is still on the disk. The name is only compared
     * with that list, never turned into a path: a name such as `../.env` finds nothing.
     *
     * @param fileName name received in the download path, such as `catalog-42-9f2c41ab.db.gz`.
     * @return the place of the file to send; null when the name is not a published file.
     */
    suspend operator fun invoke(fileName: String): Path? {
        val file = CatalogFileName.entries.firstNotNullOfOrNull { name ->
            filesRepository
                .published(name)
                .firstOrNull { it.fileName == fileName && filesRepository.isAvailable(it) }
        } ?: return null
        return filesRepository.pathOf(file)
    }
}
