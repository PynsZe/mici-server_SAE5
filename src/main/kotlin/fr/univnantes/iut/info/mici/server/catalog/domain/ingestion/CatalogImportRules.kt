package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

/**
 * Refuses a source that looks empty or truncated, before the import marks as withdrawn every medicinal product the
 * source no longer publishes: a cut file would otherwise withdraw most of the catalog.
 *
 * @property sourceProductCount medicinal products the new source publishes.
 * @property activeProductCount medicinal products of the stored catalog that are not withdrawn, 0 before the first
 * import.
 * @throws IllegalArgumentException if a count is negative.
 */
class CatalogImportRules(val sourceProductCount: Int, val activeProductCount: Int) {

    init {
        require(sourceProductCount >= 0) { "sourceProductCount is negative" }
        require(activeProductCount >= 0) { "activeProductCount is negative" }
    }

    /**
     * Checks that the source can be imported: it has at least one medicinal product, and at least 90 % of the active
     * ones (any number for the first import).
     *
     * @throws IllegalStateException if the source has no medicinal product, or more than 10 % fewer than the stored
     * catalog; the message gives both counts.
     */
    fun check() {
        check(sourceProductCount != 0) { "The source has no medicinal product" }
        check(sourceProductCount * TOTAL_PERCENTAGE >= activeProductCount * APPROBATION_PERCENTAGE) {
            "The source has $sourceProductCount medicinal products, $activeProductCount are active: over 10 % fewer"
        }
    }

    private companion object {
        const val TOTAL_PERCENTAGE = 100
        const val APPROBATION_PERCENTAGE = 90
    }
}
