package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentId
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

/**
 * Creates a treatment with a new id and saves it.
 *
 * @param repository stores the new treatment.
 */
class CreateTreatment(private val repository: TreatmentRepository) {
    /**
     * Creates the treatment, then saves it.
     *
     * @param name name of the treatment, not blank.
     * @return the saved treatment, with its new id.
     * @throws IllegalArgumentException if [name] is blank; nothing is saved then.
     */
    operator fun invoke(name: String): Treatment =
        Treatment(id = TreatmentId.random(), name = name).also(repository::save)
}
