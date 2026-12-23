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
     * so that an unchanged source records no import. An unchanged source with a new date gives that date to the last
     * successful import, since the license asks to show it. Then generates the files, even when nothing was imported:
     * a generation that failed after the last import is done again, an unchanged content creates no version, and a new
     * date only updates the one of the last version.
     *
     * @return [CatalogRefresh.Unchanged] when the source did not change, [CatalogRefresh.Imported] with what the
     * import changed otherwise; both with the files published.
     * @throws Exception if the source cannot be fetched or imported, or the files cannot be generated: the published
     * files then stay as they were.
     */
    suspend operator fun invoke(): CatalogRefresh {
        val summary = fetcher.withSource { source ->
            if (source.fingerprint() == catalogImport.lastSucceededFingerprint()) {
                source.updatedOn()?.let { catalogImport.updateLastSucceededSourceDate(it) }
                null
            } else {
                importCatalog(source)
            }
        }
        val publishedFiles = generateCatalogFiles()
        return if (summary == null) {
            CatalogRefresh.Unchanged(publishedFiles = publishedFiles)
        } else {
            CatalogRefresh.Imported(summary = summary, publishedFiles = publishedFiles)
        }
    }
}
