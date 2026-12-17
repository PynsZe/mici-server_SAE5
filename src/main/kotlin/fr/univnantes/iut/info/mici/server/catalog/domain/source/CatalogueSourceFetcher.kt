package fr.univnantes.iut.info.mici.server.catalog.domain.source

/**
 * Fetches the current version of a source, such as the files of the BDPM, so that the catalog is imported without a
 * member of the team.
 */
interface CatalogueSourceFetcher {
    /**
     * Fetches the source, gives it to [block], then deletes what was fetched, even when [block] throws.
     *
     * @param T what [block] returns.
     * @param block work to do on the fetched source.
     * @return what [block] returns.
     * @throws Exception if the source cannot be fetched; [block] is not called then.
     */
    suspend fun <T> withSource(block: suspend (CatalogueSource) -> T): T
}
