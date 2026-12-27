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

    /** ETag: version and source date of each file, such as `42-2026-11-20`. */
    val etag: String get() = files.joinToString("_") { "${it.version.value}-${it.sourceUpdatedOn ?: "unknown"}" }
}
