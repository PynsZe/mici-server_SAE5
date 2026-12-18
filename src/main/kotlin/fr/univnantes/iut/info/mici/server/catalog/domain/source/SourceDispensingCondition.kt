package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode

/**
 * Condition of prescription or dispensing of a medicinal product, as published by a catalog source, such as
 * « liste I » or « réservé à l'usage HOSPITALIER ». A product can have several, or none.
 *
 * @property cisCode official code of the medicinal product.
 * @property label text of the condition, as the source writes it, never blank.
 * @throws IllegalArgumentException if [label] is blank.
 */
data class SourceDispensingCondition(val cisCode: CisCode, val label: String) {
    init {
        require(label.isNotBlank()) { "The product ${cisCode.value} has a blank dispensing condition" }
    }
}
