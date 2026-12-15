package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature

/**
 * Translates the labels of the BDPM into the normalized statuses (docs/data-model.md, « Correspondance des statuts
 * BDPM »). An unknown label throws [IllegalArgumentException], so that the import fails instead of storing a wrong
 * status: the label must then be added here and in the documentation.
 */
internal object BdpmLabels {
    private val AUTHORIZATION = mapOf(
        "Autorisation active" to AuthorizationStatus.ACTIVE,
        "Autorisation abrogée" to AuthorizationStatus.ABROGATED,
        "Autorisation suspendue" to AuthorizationStatus.SUSPENDED,
        "Autorisation retirée" to AuthorizationStatus.WITHDRAWN,
        "Autorisation archivée" to AuthorizationStatus.ARCHIVED,
    )

    private val PRODUCT_MARKETING = mapOf(
        "Commercialisée" to ProductMarketingStatus.MARKETED,
        "Non commercialisée" to ProductMarketingStatus.NOT_MARKETED,
    )

    // The last label means that the product lost its authorization: its own status already says so (decided on
    // 15/12/2026, 164 of the 165 presentations belong to a product that is not active).
    private val PRESENTATION_MARKETING = mapOf(
        "Déclaration de commercialisation" to PresentationMarketingStatus.DECLARED,
        "Déclaration d'arrêt de commercialisation" to PresentationMarketingStatus.DISCONTINUED,
        "Déclaration de suspension de commercialisation" to PresentationMarketingStatus.SUSPENDED,
        "Reprise de commercialisation" to PresentationMarketingStatus.RESUMED,
        "Arrêt de commercialisation (le médicament n'a plus d'autorisation)" to
            PresentationMarketingStatus.DISCONTINUED,
    )

    /** Status of the marketing authorization, column 5 of CIS_bdpm.txt. */
    fun authorizationStatus(label: String): AuthorizationStatus = translate(AUTHORIZATION, label, "authorization")

    /** Marketing status of a product, column 7 of CIS_bdpm.txt. */
    fun productMarketingStatus(label: String): ProductMarketingStatus =
        translate(PRODUCT_MARKETING, label, "product marketing")

    /** Marketing status of a presentation, column 5 of CIS_CIP_bdpm.txt. */
    fun presentationMarketingStatus(label: String): PresentationMarketingStatus =
        translate(PRESENTATION_MARKETING, label, "presentation marketing")

    /** Nature of a substance, `SA` or `FT`, column 7 of CIS_COMPO_bdpm.txt. */
    fun substanceNature(code: String): SubstanceNature =
        requireNotNull(SubstanceNature.entries.find { it.code == code }) { "unknown substance nature '$code'" }

    private fun <T> translate(labels: Map<String, T>, label: String, kind: String): T =
        requireNotNull(labels[label]) { "unknown $kind status '$label'" }
}
