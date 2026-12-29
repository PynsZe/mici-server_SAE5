package fr.univnantes.iut.info.mici.server.catalog.domain.publication

import fr.univnantes.iut.info.mici.server.catalog.domain.ingestion.ImportId
import java.time.Instant
import java.time.LocalDate

/**
 * One version of a catalog file, as the manifest describes it to the phone.
 *
 * @property name which file it is.
 * @property version version of the content: the import that produced the file.
 * @property sizeBytes size of the gzipped file, checked by the phone after the download.
 * @property sha256 digest of the gzipped file, checked by the phone after the download.
 * @property contentFingerprint digest of the rows of the file, without its generation date: two files with the same
 * fingerprint hold the same catalog.
 * @property sourceUpdatedOn date the source was last updated, shown on the phone; null when it is unknown.
 * @property generatedAt when the server generated the file.
 * @throws IllegalArgumentException if [sizeBytes] is not positive.
 */
data class CatalogFile(
    val name: CatalogFileName,
    val version: ImportId,
    val sizeBytes: Long,
    val sha256: Sha256,
    val contentFingerprint: Sha256,
    val sourceUpdatedOn: LocalDate?,
    val generatedAt: Instant,
) {
    init {
        require(sizeBytes > 0) { "A catalog file is never empty: $sizeBytes bytes" }
    }

    /**
     * Name of the file on the disk and in its download path, such as `catalog-42-9f2c41ab.db.gz`: two contents
     * published under the same version have two names.
     */
    val fileName: String get() = "${name.value}-${version.value}-${sha256.prefix}.db.gz"

    companion object {

        /** Version of the schema of the files, in PRAGMA user_version and in the download path (/catalog/v1/). */
        internal const val FILE_FORMAT = 1
    }
}
