package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

/**
 * What an import changed in the catalog, written in the logs so that a strange import is noticed at once.
 *
 * @property importedProductCount medicinal products the source publishes, added or updated.
 * @property importedPresentationCount presentations the source publishes, added or updated.
 * @property newlyWithdrawnCount medicinal products and presentations marked as withdrawn by this import, because the
 * source no longer publishes them.
 * @throws IllegalArgumentException if a count is negative.
 */
data class ImportSummary(
    val importedProductCount: Int,
    val importedPresentationCount: Int,
    val newlyWithdrawnCount: Int,
) {
    init {
        require(importedProductCount >= 0) { "importedProductCount is negative: $importedProductCount" }
        require(importedPresentationCount >= 0) {
            "importedPresentationCount is negative: $importedPresentationCount"
        }
        require(newlyWithdrawnCount >= 0) { "newlyWithdrawnCount is negative: $newlyWithdrawnCount" }
    }
}
