package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.infrastructure.InMemoryTreatmentRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CreateTreatmentTest {

    private val repository = InMemoryTreatmentRepository()
    private val createTreatment = CreateTreatment(repository)

    @Test
    fun `creates the treatment and saves it`() {
        val treatment = createTreatment("Pentasa")
        assertEquals(expected = "Pentasa", actual = treatment.name)
        assertEquals(expected = listOf(treatment), actual = repository.findAll())
    }

    @Test
    fun `saves nothing when the name is blank`() {
        assertFailsWith<IllegalArgumentException> { createTreatment(" ") }
        assertTrue(repository.findAll().isEmpty())
    }
}
