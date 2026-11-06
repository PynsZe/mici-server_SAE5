package fr.univnantes.iut.info.mici.server.treatment.infrastructure

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentId
import kotlin.test.Test
import kotlin.test.assertEquals

class InMemoryTreatmentRepositoryTest {

    private val repository = InMemoryTreatmentRepository()

    @Test
    fun `finds the saved treatments in saving order`() {
        val first = Treatment(id = TreatmentId.random(), name = "Pentasa")
        val second = Treatment(id = TreatmentId.random(), name = "Humira")
        repository.save(first)
        repository.save(second)
        assertEquals(expected = listOf(first, second), actual = repository.findAll())
    }

    @Test
    fun `saving a treatment with the same id replaces it`() {
        val id = TreatmentId.random()
        repository.save(Treatment(id = id, name = "Pentasa"))
        repository.save(Treatment(id = id, name = "Pentasa 1 g"))
        assertEquals(expected = listOf(Treatment(id = id, name = "Pentasa 1 g")), actual = repository.findAll())
    }
}
