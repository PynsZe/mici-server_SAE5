package fr.univnantes.iut.info.mici.server.catalog.domain.source

import fr.univnantes.iut.info.mici.server.catalog.domain.Cip13
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import java.math.BigDecimal

/**
 * Presentation (box sold in pharmacies) as published by a catalog source. A null price or rate means that the source
 * gives none, for instance for a medicine only dispensed in hospitals.
 *
 * @property cisCode official code of the medicinal product of the box.
 * @property cip13 official code of the box.
 * @property cip7 former 7-digit code of the box, null when the source gives none.
 * @property label description of the box, never blank.
 * @property marketingStatus last marketing declaration of the box.
 * @property reimbursementRatePercent reimbursement rate, from 0 to 100.
 * @property priceEur price of the medicine, in euros, not negative.
 * @property priceWithFeesEur price with the dispensing fee, in euros, not negative.
 * @property dispensingFeeEur dispensing fee of the pharmacist, in euros, not negative.
 * @throws IllegalArgumentException if [label] is blank, the rate is outside 0..100 or a price is negative.
 */
data class SourcePresentation(
    val cisCode: CisCode,
    val cip13: Cip13,
    val cip7: String?,
    val label: String,
    val marketingStatus: PresentationMarketingStatus,
    val reimbursementRatePercent: Int?,
    val priceEur: BigDecimal?,
    val priceWithFeesEur: BigDecimal?,
    val dispensingFeeEur: BigDecimal?,
) {
    init {
        require(label.isNotBlank()) { "The presentation ${cip13.value} has a blank label" }
        reimbursementRatePercent?.let { rate ->
            require(rate in RATE_RANGE) {
                "The presentation ${cip13.value} has a reimbursement rate outside 0..100: $rate"
            }
        }
        listOfNotNull(priceEur, priceWithFeesEur, dispensingFeeEur).forEach { amount ->
            require(amount.signum() >= 0) { "The presentation ${cip13.value} has a negative amount: $amount" }
        }
    }

    private companion object {
        const val MAX_RATE_PERCENT = 100
        val RATE_RANGE = 0..MAX_RATE_PERCENT
    }
}
