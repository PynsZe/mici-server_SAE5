package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import java.time.LocalDate

/**
 * Stored imports of the catalog and the catalog they fill. Each function runs in its own transaction, so that a
 * failed import can still be recorded as failed.
 */
interface CatalogImportRepository {
    /**
     * Records the start of an import, with the status `running`.
     *
     * @param source name of the source, such as `bdpm`.
     * @return the identifier of the new import.
     */
    suspend fun start(source: String): ImportId

    /**
     * Stores what the source publishes, in one transaction: adds and updates the lines, replaces the compositions, the
     * generic group members and the ATC codes, then marks as withdrawn what the source no longer publishes. Nothing is
     * changed if it throws. Throws as well if another import is running.
     *
     * @param importId import that sees the lines, from [start].
     * @param source source to read.
     * @return the numbers of lines imported and newly withdrawn.
     */
    suspend fun store(importId: ImportId, source: CatalogueSource): ImportSummary

    /**
     * Marks an import as succeeded.
     *
     * @param importId import to mark, from [start].
     * @param sourceUpdatedOn date the source was last updated, shown for the licence; null when it is unknown, the
     * date of the last successful import is then kept, so that the phone does not lose a known date.
     * @param fingerprint fingerprint of the imported source, compared by the next imports.
     */
    suspend fun succeed(importId: ImportId, sourceUpdatedOn: LocalDate?, fingerprint: SourceFingerprint)

    /**
     * Marks an import as failed; the catalog keeps what the last successful import stored.
     *
     * @param importId import to mark, from [start].
     * @param message why the import failed.
     */
    suspend fun fail(importId: ImportId, message: String)

    /**
     * Counts the medicinal products that are not withdrawn, to compare a new source with the stored catalog.
     *
     * @return the number of medicinal products whose `withdrawn_at` is null; 0 before the first import.
     */
    suspend fun activeProductCount(): Int

    /**
     * Reads the fingerprint of the last successful import, to skip a source that did not change.
     *
     * @return the fingerprint of the last successful import; null before the first one, or when that import was made
     * before the fingerprints were recorded.
     */
    suspend fun lastSucceededFingerprint(): SourceFingerprint?

    /**
     * Changes the date of the source of the last successful import, when the source did not change but its date did:
     * the license asks to show the right date, and the files the phone downloads read it from that import. Does
     * nothing before the first successful import, or when the date is already the same.
     *
     * @param sourceUpdatedOn new date the source was last updated.
     */
    suspend fun updateLastSucceededSourceDate(sourceUpdatedOn: LocalDate)
}
