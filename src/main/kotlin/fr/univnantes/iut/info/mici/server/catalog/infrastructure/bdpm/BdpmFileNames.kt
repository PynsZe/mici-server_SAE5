package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

/** Names of the BDPM files the catalog is read from, as the BDPM site publishes them. */
internal object BdpmFileNames {
    const val PRODUCTS = "CIS_bdpm.txt"
    const val PRESENTATIONS = "CIS_CIP_bdpm.txt"
    const val COMPOSITIONS = "CIS_COMPO_bdpm.txt"
    const val GENERIC_GROUPS = "CIS_GENER_bdpm.txt"

    /** The four files, always in this order, which the fingerprint depends on. */
    val ALL = listOf(PRODUCTS, PRESENTATIONS, COMPOSITIONS, GENERIC_GROUPS)
}
