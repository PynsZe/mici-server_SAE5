package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import java.nio.file.Path
import java.time.LocalDate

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
     * Makes a built file downloadable: moves it to its final place and records it, replacing the record of the same
     * version if there is one. The former file of that version is deleted last, unless it has the same name. If the new
     * file cannot be put in place, the former file and its record stay as they were.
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

    /**
     * Tells whether the file of a published version is still on the disk.
     *
     * @param file published version to check.
     * @return false when its file was deleted outside the server, for example with its folder.
     */
    suspend fun isAvailable(file: CatalogFile): Boolean

    /**
     * Changes the date of the source of a published version, shown on the phone, without changing its file.
     *
     * @param file published version to update.
     * @param sourceUpdatedOn new date of the source; null when it is unknown.
     */
    suspend fun updateSourceDate(file: CatalogFile, sourceUpdatedOn: LocalDate?)

    /**
     * Gives where the file of a published version is on the disk, without checking if it exists.
     *
     * @param file published version.
     * @return the place of its gzipped file.
     */
    fun pathOf(file: CatalogFile): Path
}
