package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRules
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import kotlinx.coroutines.CancellationException

/**
 * Imports the catalog from a source, recording each import in `catalog_import`.
 *
 * @param catalogImport records the import and stores the catalog.
 */
class ImportCatalog(private val catalogImport: CatalogImportRepository) {
    /**
     * Records the import, checks that the source is not empty or truncated, stores it, then marks the import as
     * succeeded with the date and the fingerprint of the source.
     * When a step after the start fails, the import is marked as failed with
     * the reason, the catalog stays as the last successful import left it, and the exception is thrown again.
     *
     * @param source source to import.
     * @return what the import changed in the catalog.
     * @throws IllegalStateException if the source has no medicinal product, or more than 10 % fewer than the stored
     * catalog.
     */
    // Every error is recorded in catalog_import, then thrown again: catching them all is on purpose.
    @Suppress("TooGenericExceptionCaught")
    suspend operator fun invoke(source: CatalogueSource): ImportSummary {
        val importId = catalogImport.start(source = source.name)

        return try {
            CatalogImportRules(
                sourceProductCount = source.products().count(),
                activeProductCount = catalogImport.activeProductCount(),
            ).check()

            // compute the fingerprint before the store to avoid crash if it fails
            val fingerprint = source.fingerprint()
            catalogImport
                .store(importId = importId, source = source)
                .also {
                    catalogImport.succeed(
                        importId = importId,
                        sourceUpdatedOn = source.updatedOn(),
                        fingerprint = fingerprint,
                    )
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            recordFailure(importId = importId, error = e)
            throw e
        }
    }

    // Marks the import as failed; if that fails too, the new error is attached to the first one, which stays the cause.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun recordFailure(importId: ImportId, error: Exception) {
        val reason = error.message ?: error::class.simpleName ?: "unknown error"
        try {
            catalogImport.fail(importId = importId, message = reason)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failError: Exception) {
            error.addSuppressed(failError)
        }
    }
}
