package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentId
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

class CreateTreatment(private val repository: TreatmentRepository) {
    operator fun invoke(name: String): Treatment =
        Treatment(id = TreatmentId.random(), name = name).also(repository::save)
}
