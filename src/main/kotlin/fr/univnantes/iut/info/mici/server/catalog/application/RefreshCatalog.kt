package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSourceFetcher

/**
 * Brings the catalog and the files the phone downloads up to date with their source, without a member of the team:
 * what the automatic import runs regularly.
 *
 * @param fetcher fetches the current version of the source.
 * @param catalogImport gives the fingerprint of the last successful import.
 * @param importCatalog imports the source when it changed.
 * @param generateCatalogFiles generates the files the phone downloads from the catalog.
 */
class RefreshCatalog(
    private val fetcher: CatalogueSourceFetcher,
    private val catalogImport: CatalogImportRepository,
    private val importCatalog: ImportCatalog,
    private val generateCatalogFiles: GenerateCatalogFiles,
) {
    /**
     * Fetches the source and imports it only when its fingerprint differs from the one of the last successful import,
     * so that an unchanged source records no import. Then generates the files, even when nothing was imported: a
     * generation that failed after the last import is done again, and an unchanged content creates no version.
     *
     * @return [CatalogRefresh.Unchanged] when the source did not change, [CatalogRefresh.Imported] with what the
     * import changed otherwise; both with the files published.
     * @throws Exception if the source cannot be fetched or imported, or the files cannot be generated: the published
     * files then stay as they were.
     */
    suspend operator fun invoke(): CatalogRefresh {
        val summary = fetcher.withSource { source ->
            if (source.fingerprint() == catalogImport.lastSucceededFingerprint()) null else importCatalog(source)
        }
        val publishedFiles = generateCatalogFiles()
        return if (summary == null) {
            CatalogRefresh.Unchanged(publishedFiles = publishedFiles)
        } else {
            CatalogRefresh.Imported(summary = summary, publishedFiles = publishedFiles)
        }
    }
}
