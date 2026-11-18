package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

/**
 * Lists the saved treatments.
 *
 * @param repository reads the treatments.
 */
class ListTreatments(private val repository: TreatmentRepository) {
    /**
     * Reads every saved treatment.
     *
     * @return the saved treatments, empty when none is saved.
     */
    operator fun invoke(): List<Treatment> = repository.findAll()
}
