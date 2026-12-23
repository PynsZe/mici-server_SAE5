package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile

/** What an automatic refresh of the catalog did. A failed refresh throws instead. */
sealed interface CatalogRefresh {
    /** Catalog files published by the refresh; empty when their content did not change. */
    val publishedFiles: List<CatalogFile>

    /**
     * The source has the fingerprint of the last successful import: nothing was imported. The files are generated
     * anyway, so that a generation that failed after the last import is done again.
     *
     * @property publishedFiles catalog files published by the refresh; empty when their content did not change.
     */
    data class Unchanged(override val publishedFiles: List<CatalogFile>) : CatalogRefresh

    /**
     * The source changed and was imported.
     *
     * @property summary what the import changed in the catalog.
     * @property publishedFiles catalog files published after the import; empty when their content did not change.
     */
    data class Imported(val summary: ImportSummary, override val publishedFiles: List<CatalogFile>) : CatalogRefresh
}
