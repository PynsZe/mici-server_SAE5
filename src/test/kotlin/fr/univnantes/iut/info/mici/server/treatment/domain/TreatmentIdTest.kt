package fr.univnantes.iut.info.mici.server.treatment.domain

import kotlin.test.Test
import kotlin.test.assertNotEquals

class TreatmentIdTest {

    @Test
    fun `random ids are distinct`() {
        assertNotEquals(illegal = TreatmentId.random(), actual = TreatmentId.random())
    }
}
