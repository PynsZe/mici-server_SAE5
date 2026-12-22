package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileBuilder
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFileDraft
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
     * published version: an import that changes nothing creates no version. A file missing from the disk is published
     * again, so that the manifest never names an absent file. When only the date of the source changed, the date of the
     * last version is updated: the phone shows the right date without downloading the file again. Then deletes the versions beyond the retention. A file
     * built but not published is deleted.
     *
     * @return the versions published by this call; empty when nothing changed or no import has succeeded yet.
     */
    suspend operator fun invoke(): List<CatalogFile> = CatalogFileName.entries.mapNotNull { publish(it) }

    private suspend fun publish(name: CatalogFileName): CatalogFile? {
        val draft = builder.build(name) ?: return null
        val published = try {
            val latest = filesRepository.published(name).firstOrNull()

            when {
                latest == null || latest.contentFingerprint != draft.file.contentFingerprint -> {
                    filesRepository.publish(draft)
                }

                !filesRepository.isAvailable(latest) -> {
                    republish(latest, draft)
                }

                latest.sourceUpdatedOn != draft.file.sourceUpdatedOn -> {
                    filesRepository.updateSourceDate(latest, draft.file.sourceUpdatedOn)
                    null
                }

                else -> {
                    null
                }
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

    // Same version without a new import: its record is replaced. Otherwise the new version takes the place of the
    // version whose file is gone.
    private suspend fun republish(missing: CatalogFile, draft: CatalogFileDraft): CatalogFile {
        val published = filesRepository.publish(draft)
        if (published.version != missing.version) {
            filesRepository.remove(missing)
        }
        return published
    }
}
