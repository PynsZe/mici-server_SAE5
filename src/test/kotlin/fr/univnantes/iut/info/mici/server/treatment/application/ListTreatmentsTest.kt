package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.infrastructure.InMemoryTreatmentRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ListTreatmentsTest {

    private val repository = InMemoryTreatmentRepository()
    private val listTreatments = ListTreatments(repository)

    @Test
    fun `returns nothing when no treatment exists`() {
        assertTrue(listTreatments().isEmpty())
    }

    @Test
    fun `returns the created treatments`() {
        val createTreatment = CreateTreatment(repository)
        val created = listOf(createTreatment("Pentasa"), createTreatment("Humira"))
        assertEquals(expected = created, actual = listTreatments())
    }
}
