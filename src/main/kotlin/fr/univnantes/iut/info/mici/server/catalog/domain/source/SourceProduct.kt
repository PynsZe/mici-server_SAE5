package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import java.time.LocalDate

/**
 * Medicinal product as published by a catalog source.
 *
 * @property cisCode official code of the product.
 * @property name name of the product, never blank.
 * @property pharmaceuticalForm pharmaceutical form (tablet, injectable solution...), null when the source gives none.
 * @property administrationRoutes administration routes, empty when the source gives none.
 * @property authorizationStatus status of the marketing authorization.
 * @property marketingStatus whether the product is sold.
 * @property authorizationDate date of the marketing authorization, null when the source gives none.
 * @throws IllegalArgumentException if [name] is blank.
 */
data class SourceProduct(
    val cisCode: CisCode,
    val name: String,
    val pharmaceuticalForm: String?,
    val administrationRoutes: List<String>,
    val authorizationStatus: AuthorizationStatus,
    val marketingStatus: ProductMarketingStatus,
    val authorizationDate: LocalDate?,
) {
    init {
        require(name.isNotBlank()) { "A product of ${cisCode.value} has a blank name" }
    }
}
