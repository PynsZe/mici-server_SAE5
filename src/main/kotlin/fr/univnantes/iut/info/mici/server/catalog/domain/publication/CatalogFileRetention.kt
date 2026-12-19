package fr.univnantes.iut.info.mici.server.catalog.domain.publication

// #41 étape 3 : règle métier « garder les 3 dernières versions », testée sans base ni disque
/**
 * How many versions of each catalog file stay downloadable: a phone that read the manifest just before a new version
 * can still download the file it was given.
 *
 * @property keptVersions number of versions kept for each file, the most recent ones.
 * @throws IllegalArgumentException if [keptVersions] is less than 1.
 */
data class CatalogFileRetention(val keptVersions: Int = DEFAULT_KEPT_VERSIONS) {
    init {
        require(keptVersions >= 1) { "At least one version of a file is kept: $keptVersions" }
    }

    /**
     * Picks the versions to delete.
     *
     * @param files published versions of one file, in any order.
     * @return the versions older than the [keptVersions] most recent ones.
     */
    fun expired(files: List<CatalogFile>): List<CatalogFile> =
        files.sortedByDescending { it.version.value }.drop(keptVersions)

    private companion object {
        const val DEFAULT_KEPT_VERSIONS = 3
    }
}
