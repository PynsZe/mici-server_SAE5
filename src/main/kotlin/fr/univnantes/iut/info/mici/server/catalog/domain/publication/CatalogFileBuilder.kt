package fr.univnantes.iut.info.mici.server.catalog.domain.publication

// #41 étape 3 : port (interface) de génération, implémenté par SqliteCatalogFileBuilder (étape 5)
/** Builds the catalog files from the stored catalog, without publishing them. */
interface CatalogFileBuilder {
    /**
     * Builds a file from the catalog of the last successful import, in a temporary place.
     *
     * @param name file to build.
     * @return the file built, or null when no import has succeeded yet.
     */
    suspend fun build(name: CatalogFileName): CatalogFileDraft?

    /**
     * Deletes a file built but not published, such as a file whose content did not change.
     *
     * @param draft file returned by [build].
     */
    suspend fun discard(draft: CatalogFileDraft)
}
