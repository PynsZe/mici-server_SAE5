package fr.univnantes.iut.info.mici.server.catalog.domain.publication

/**
 * The files the phone can download now: the last available version of each catalog file.
 *
 * @property files one version per file, at least one.
 * @throws IllegalArgumentException if [files] is empty or names a file twice.
 */
data class CatalogManifest(val files: List<CatalogFile>) {
    init {
        require(files.isNotEmpty()) { "A manifest lists at least one file" }
        require(files.distinctBy { it.name }.size == files.size) {
            "A manifest lists one version per file: ${files.map { it.fileName }}"
        }
    }

    /**
     * ETag: version, source date and start of the sha256 of each file, such as `42-2026-11-20-9f2c41ab`. The sha256
     * tells apart two contents published under the same version.
     */
    val etag: String
        get() = files.joinToString("_") { file ->
            "${file.version.value}-${file.sourceUpdatedOn ?: "unknown"}-${file.sha256.value.take(ETAG_SHA256_LENGTH)}"
        }

    private companion object {
        const val ETAG_SHA256_LENGTH = 8
    }
}
