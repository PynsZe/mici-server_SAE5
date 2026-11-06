package fr.univnantes.iut.info.mici.server.treatment.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TreatmentTest {

    @Test
    fun `keeps its name`() {
        assertEquals(expected = "Pentasa", actual = Treatment(id = TreatmentId.random(), name = "Pentasa").name)
    }

    @Test
    fun `refuses a blank name`() {
        assertFailsWith<IllegalArgumentException> { Treatment(id = TreatmentId.random(), name = " ") }
    }
}
