package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogManifest

/**
 * Tells the phone which catalog files it can download, and their versions.
 *
 * @param filesRepository published versions of the files.
 */
class GetCatalogManifest(private val filesRepository: CatalogFileRepository) {
    /**
     * Takes the most recent published version of each file whose file is still on the disk: the manifest never names a
     * file that the phone could not download.
     *
     * @return the manifest; null when no file is published yet.
     */
    suspend operator fun invoke(): CatalogManifest? {
        val files = CatalogFileName.entries.mapNotNull { name ->
            filesRepository.published(name).firstOrNull { filesRepository.isAvailable(it) }
        }
        return if (files.isEmpty()) null else CatalogManifest(files)
    }
}
