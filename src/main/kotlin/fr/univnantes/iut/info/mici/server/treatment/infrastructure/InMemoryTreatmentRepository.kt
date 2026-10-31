package fr.univnantes.iut.info.mici.server.treatment.infrastructure

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentId
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

// Temporary: replaced by an Exposed implementation once the database is set up
class InMemoryTreatmentRepository : TreatmentRepository {
    private val treatments = LinkedHashMap<TreatmentId, Treatment>()

    override fun save(treatment: Treatment) {
        synchronized(treatments) { treatments[treatment.id] = treatment }
    }

    override fun findAll(): List<Treatment> = synchronized(treatments) { treatments.values.toList() }
}
