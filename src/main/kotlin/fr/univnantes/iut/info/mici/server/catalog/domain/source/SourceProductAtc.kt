package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.AtcCode
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode

/**
 * ATC code of a medicinal product, as published by a catalog source.
 *
 * @property cisCode official code of the medicinal product.
 * @property atcCode code of the product in the ATC classification.
 */
data class SourceProductAtc(val cisCode: CisCode, val atcCode: AtcCode)
