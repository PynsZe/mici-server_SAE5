package fr.univnantes.iut.info.mici.server.catalog.application

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogImportRepository
import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.CatalogRefresh
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSourceFetcher

/**
 * Brings the catalog up to date with its source, without a member of the team: what the automatic import runs
 * regularly.
 *
 * @param fetcher fetches the current version of the source.
 * @param catalogImport gives the fingerprint of the last successful import.
 * @param importCatalog imports the source when it changed.
 */
class RefreshCatalog(
    private val fetcher: CatalogueSourceFetcher,
    private val catalogImport: CatalogImportRepository,
    private val importCatalog: ImportCatalog,
) {
    /**
     * Fetches the source and imports it only when its fingerprint differs from the one of the last successful import,
     * so that an unchanged source records no import.
     *
     * @return [CatalogRefresh.Unchanged] when the source did not change, [CatalogRefresh.Imported] with what the
     * import changed otherwise.
     * @throws Exception if the source cannot be fetched or imported: the catalog then stays as the last successful
     * import left it.
     */
    suspend operator fun invoke(): CatalogRefresh = fetcher.withSource { source ->
        if (source.fingerprint() == catalogImport.lastSucceededFingerprint()) {
            CatalogRefresh.Unchanged
        } else {
            CatalogRefresh.Imported(summary = importCatalog(source))
        }
    }
}
