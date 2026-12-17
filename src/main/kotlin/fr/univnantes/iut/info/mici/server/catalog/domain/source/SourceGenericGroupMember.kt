package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode

/**
 * Medicinal product of a generic group, as published by a catalog source.
 *
 * @property groupCode official code of the generic group, never blank.
 * @property groupLabel label of the group, never blank.
 * @property cisCode official code of the medicinal product.
 * @property genericType role of the product in the group, from 0 to 4 (0 for the reference product, 1 for a generic).
 * @property sortOrder position of the product in the group, null when the source gives none.
 * @throws IllegalArgumentException if a code or label is blank, or [genericType] is outside 0..4.
 */
data class SourceGenericGroupMember(
    val groupCode: String,
    val groupLabel: String,
    val cisCode: CisCode,
    val genericType: Int,
    val sortOrder: Int?,
) {
    init {
        require(groupCode.isNotBlank()) { "A generic group has a blank code" }
        require(groupLabel.isNotBlank()) { "The generic group $groupCode has a blank label" }
        require(genericType in GENERIC_TYPE_RANGE) {
            "The product ${cisCode.value} has a generic type outside 0..4: $genericType"
        }
    }

    private companion object {
        const val MAX_GENERIC_TYPE = 4
        val GENERIC_TYPE_RANGE = 0..MAX_GENERIC_TYPE
    }
}
