package fr.univnantes.iut.info.mici.server.treatment.application

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.server.treatment.domain.TreatmentRepository

class ListTreatments(private val repository: TreatmentRepository) {
    operator fun invoke(): List<Treatment> = repository.findAll()
}
