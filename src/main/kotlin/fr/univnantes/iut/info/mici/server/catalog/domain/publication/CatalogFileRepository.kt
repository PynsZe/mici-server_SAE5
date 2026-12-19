package fr.univnantes.iut.info.mici.server.catalog.domain.publication

// #41 étape 3 : port de publication, implémenté par ExposedCatalogFileRepository (étape 6)
/** Published versions of the catalog files: the files the phone can download, and the list the manifest reads. */
interface CatalogFileRepository {
    /**
     * Lists the published versions of a file.
     *
     * @param name file to list.
     * @return its published versions, the most recent first; empty before the first publication.
     */
    suspend fun published(name: CatalogFileName): List<CatalogFile>

    /**
     * Makes a built file downloadable: moves it to its final place, then records it. Nothing is published if it
     * throws.
     *
     * @param draft file built by a [CatalogFileBuilder].
     * @return the published version.
     */
    suspend fun publish(draft: CatalogFileDraft): CatalogFile

    /**
     * Removes a published version: it leaves the list first, then its file is deleted.
     *
     * @param file version to remove.
     */
    suspend fun remove(file: CatalogFile)
}
