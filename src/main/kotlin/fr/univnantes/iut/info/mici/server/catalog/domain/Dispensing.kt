package fr.univnantes.iut.info.mici.server.catalog.domain

/**
 * Where and how a medicinal product is dispensed, deduced from the conditions of prescription and dispensing its source
 * publishes: what the medication sheet shows under « Délivrance ». A product without condition has none: the source
 * says nothing about it, which never means « without prescription ».
 *
 * @property isHospitalOnly dispensed by a hospital only: « réservé à l'usage HOSPITALIER » or « délivrance réservée
 * aux pharmacies à usage intérieur ».
 * @property isPrescriptionOnly dispensed on prescription only: liste I, liste II, stupéfiants or a condition of
 * prescription, such as « prescription hospitalière ».
 */
data class Dispensing(val isHospitalOnly: Boolean, val isPrescriptionOnly: Boolean) {

    companion object {
        private val HOSPITAL_CONDITIONS = setOf(
            "réservé à l'usage HOSPITALIER",
            "délivrance réservée aux pharmacies à usage intérieur",
        )
        private val PRESCRIPTION_LISTS = setOf("liste I", "liste II", "stupéfiants")
        private val PRESCRIPTION_PREFIXES = listOf("prescription ", "médicament soumis à prescription médicale")

        /**
         * Deduces the dispensing of a product from its conditions.
         *
         * @param conditions every condition of the product, as the source writes them.
         * @return whether the product is kept for the hospital, and whether it needs a prescription.
         * @throws IllegalArgumentException if [conditions] is empty.
         */
        fun fromConditions(conditions: Collection<String>): Dispensing {
            require(conditions.isNotEmpty()) { "A product without condition has no dispensing" }
            return Dispensing(
                isHospitalOnly = conditions.any(::isHospitalCondition),
                isPrescriptionOnly = conditions.any(::isPrescriptionCondition),
            )
        }

        /**
         * Tells whether a condition counts in the rule. The rule compares exact texts: a text the source changes, even
         * by one capital letter, no longer counts.
         *
         * @param condition a condition, as the source writes it.
         * @return true if [condition] keeps the product for the hospital or asks for a prescription.
         */
        fun hasEffect(condition: String): Boolean = isHospitalCondition(condition) || isPrescriptionCondition(condition)

        private fun isHospitalCondition(condition: String) = condition in HOSPITAL_CONDITIONS

        private fun isPrescriptionCondition(condition: String) =
            condition in PRESCRIPTION_LISTS || PRESCRIPTION_PREFIXES.any { condition.startsWith(it) }
    }
}
