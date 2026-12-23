package fr.univnantes.iut.info.mici.server.catalog.domain.publication

/**
 * Files the server publishes for the phone, each a gzipped SQLite database (docs/api-catalog.md, « Fichiers publiés »).
 * `availability` will be added once its table is imported.
 *
 * @property value name of the file in the manifest, in catalog_info and in the name of the file on the disk.
 */
enum class CatalogFileName(val value: String) {
    /** Medicinal products, presentations, substances, generic groups and ATC classes. */
    CATALOG("catalog"),
}
