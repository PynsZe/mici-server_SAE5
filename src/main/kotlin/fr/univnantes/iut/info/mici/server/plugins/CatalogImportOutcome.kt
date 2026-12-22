package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportSummary
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile

/**
 * What the import command did.
 *
 * @property summary what the import changed in the catalog.
 * @property publishedFiles catalog files published after the import; empty when their content did not change.
 */
data class CatalogImportOutcome(val summary: ImportSummary, val publishedFiles: List<CatalogFile>)
