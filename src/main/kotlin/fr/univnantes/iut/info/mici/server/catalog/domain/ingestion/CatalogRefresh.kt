package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

/** What an automatic refresh of the catalog did. A failed refresh throws instead. */
sealed interface CatalogRefresh {
    /** The source has the fingerprint of the last successful import: nothing was imported. */
    data object Unchanged : CatalogRefresh

    /**
     * The source changed and was imported.
     *
     * @property summary what the import changed in the catalog.
     */
    data class Imported(val summary: ImportSummary) : CatalogRefresh
}
