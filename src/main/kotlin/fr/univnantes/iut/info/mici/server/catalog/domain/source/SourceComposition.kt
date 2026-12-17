package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature

/**
 * One substance of a medicinal product, as published by a catalog source.
 *
 * @property cisCode official code of the medicinal product.
 * @property pharmaceuticalElement part of the product that contains the substance (tablet, solution...), never blank.
 * @property substanceCode official code of the substance, never blank.
 * @property substanceName name of the substance, never blank.
 * @property dosage amount of substance, null when the source gives none.
 * @property dosageReference quantity the dosage refers to ("one tablet"), null when the source gives none.
 * @property nature role of the substance.
 * @property linkNumber number that links an active substance to its therapeutic fraction in the source.
 * @throws IllegalArgumentException if a text that must not be blank is blank.
 */
data class SourceComposition(
    val cisCode: CisCode,
    val pharmaceuticalElement: String,
    val substanceCode: String,
    val substanceName: String,
    val dosage: String?,
    val dosageReference: String?,
    val nature: SubstanceNature,
    val linkNumber: Int,
) {
    init {
        require(pharmaceuticalElement.isNotBlank()) { "A composition of ${cisCode.value} has no element" }
        require(substanceCode.isNotBlank()) { "A composition of ${cisCode.value} has no substance code" }
        require(substanceName.isNotBlank()) { "The substance $substanceCode has a blank name" }
    }
}
