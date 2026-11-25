package fr.univnantes.iut.info.mici.server.treatment.infrastructure

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentId
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

/**
 * [TreatmentRepository] in memory, safe to share between threads, which keeps the treatments in the order they were
 * saved and replaces the one with the same id. Temporary: replaced by an Exposed implementation once the database is
 * set up.
 */
class InMemoryTreatmentRepository : TreatmentRepository {
    private val treatments = LinkedHashMap<TreatmentId, Treatment>()

    override fun save(treatment: Treatment) {
        synchronized(treatments) { treatments[treatment.id] = treatment }
    }

    override fun findAll(): List<Treatment> = synchronized(treatments) { treatments.values.toList() }
}
