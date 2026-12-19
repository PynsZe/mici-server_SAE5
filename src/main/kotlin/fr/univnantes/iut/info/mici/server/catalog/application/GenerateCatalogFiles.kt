package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileBuilder
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileName
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileRetention
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Generates the files the phone downloads, after a successful import.
 *
 * @param builder builds each file from the stored catalog.
 * @param filesRepository published versions of the files.
 * @param retention how many versions of each file stay downloadable.
 */
class GenerateCatalogFiles(
    private val builder: CatalogFileBuilder,
    private val filesRepository: CatalogFileRepository,
    private val retention: CatalogFileRetention = CatalogFileRetention(),
) {
    /**
     * Builds each file from the last successful import and publishes it, unless its content is the same as its last
     * published version: an import that changes nothing creates no version. Then deletes the versions beyond the
     * retention. A file built but not published is deleted.
     *
     * @return the versions published by this call; empty when nothing changed or no import has succeeded yet.
     */
    suspend operator fun invoke(): List<CatalogFile> = CatalogFileName.entries.mapNotNull { publish(it) }

    private suspend fun publish(name: CatalogFileName): CatalogFile? {
        val draft = builder.build(name) ?: return null
        val published = try {
            val latest = filesRepository.published(name).firstOrNull()

            if (latest?.contentFingerprint == draft.file.contentFingerprint) {
                null
            } else {
                filesRepository.publish(draft)
            }
        } finally {
            withContext(NonCancellable) { builder.discard(draft) }
        }

        if (published != null) {
            retention.expired(filesRepository.published(name)).forEach {
                filesRepository.remove(it)
            }
        }

        return published
    }
}
