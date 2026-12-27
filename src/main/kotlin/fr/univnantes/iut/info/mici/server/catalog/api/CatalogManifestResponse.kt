package fr.univnantes.iut.info.mici.server.catalog.api

import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogFile
import fr.univnantes.iut.info.mici.server.catalog.domain.publication.CatalogManifest
import kotlinx.serialization.Serializable

/**
 * The catalog files the phone can download (docs/api-catalog.md, « Manifeste »).
 *
 * @property format version of the schema of the files, in their PRAGMA user_version.
 * @property files one version per file.
 */
@Serializable
data class CatalogManifestResponse(val format: Int, val files: List<CatalogFileResponse>)

/**
 * One file of the manifest.
 *
 * @property name which file it is, such as `catalog`.
 * @property version version of the content: the phone downloads the file when it changes.
 * @property sourceUpdatedOn ISO date the source was last updated, shown on the phone; null when it is unknown.
 * @property path where to download the file.
 * @property sizeBytes size of the gzipped file.
 * @property sha256 SHA-256 digest of the gzipped file, in lowercase hexadecimal.
 */
@Serializable
data class CatalogFileResponse(
    val name: String,
    val version: Long,
    val sourceUpdatedOn: String?,
    val path: String,
    val sizeBytes: Long,
    val sha256: String,
)

/** Converts the manifest to its JSON body. */
fun CatalogManifest.toResponse(): CatalogManifestResponse = CatalogManifestResponse(
    format = CatalogFile.FILE_FORMAT,
    files = files.map { it.toResponse() },
)

private fun CatalogFile.toResponse() = CatalogFileResponse(
    name = name.value,
    version = version.value,
    sourceUpdatedOn = sourceUpdatedOn?.toString(),
    path = "$CATALOG_PATH/files/$fileName",
    sizeBytes = sizeBytes,
    sha256 = sha256.value,
)
