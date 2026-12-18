package fr.univnantes.iut.info.mici.server.catalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DispensingTest {

    @Test
    fun `a listed product is dispensed on prescription`() {
        listOf(LIST_I, "liste II", "stupéfiants").forEach { condition ->
            assertEquals(
                expected = ON_PRESCRIPTION,
                actual = Dispensing.fromConditions(listOf(condition)),
                message = condition,
            )
        }
    }

    @Test
    fun `a condition of prescription is enough for a prescription`() {
        listOf(
            "prescription réservée aux spécialistes et services HEPATO/GASTRO-ENTEROLOGIE",
            "médicament soumis à prescription médicale, en attente de notification de la Blue Box",
        ).forEach { condition ->
            assertEquals(
                expected = ON_PRESCRIPTION,
                actual = Dispensing.fromConditions(listOf(condition)),
                message = condition,
            )
        }
    }

    @Test
    fun `a listed product kept for the hospital is dispensed by a hospital on prescription`() {
        assertEquals(
            expected = Dispensing(isHospitalOnly = true, isPrescriptionOnly = true),
            actual = Dispensing.fromConditions(listOf(HOSPITAL_USE, LIST_I)),
        )
    }

    @Test
    fun `a product kept for the hospital without list is dispensed by a hospital only`() {
        listOf(HOSPITAL_USE, "délivrance réservée aux pharmacies à usage intérieur").forEach { condition ->
            assertEquals(
                expected = Dispensing(isHospitalOnly = true, isPrescriptionOnly = false),
                actual = Dispensing.fromConditions(listOf(condition)),
                message = condition,
            )
        }
    }

    @Test
    fun `other conditions say neither`() {
        assertEquals(
            expected = Dispensing(isHospitalOnly = false, isPrescriptionOnly = false),
            actual = Dispensing.fromConditions(
                listOf("à ne prendre que sur instructions des autorités compétentes"),
            ),
        )
    }

    @Test
    fun `only the conditions of the rule have an effect, written exactly as the source does`() {
        mapOf(
            LIST_I to true,
            HOSPITAL_USE to true,
            "prescription hospitalière" to true,
            "renouvellement non restreint" to false,
            "réservé à l'usage hospitalier" to false,
        ).forEach { (condition, hasEffect) ->
            assertEquals(expected = hasEffect, actual = Dispensing.hasEffect(condition), message = condition)
        }
    }

    @Test
    fun `a product without condition has no dispensing`() {
        assertFailsWith<IllegalArgumentException> { Dispensing.fromConditions(emptyList()) }
    }

    private companion object {
        const val LIST_I = "liste I"
        const val HOSPITAL_USE = "réservé à l'usage HOSPITALIER"
        val ON_PRESCRIPTION = Dispensing(isHospitalOnly = false, isPrescriptionOnly = true)
    }
}
