package fr.univnantes.iut.info.mici.treatment.application

import fr.univnantes.iut.info.mici.treatment.domain.Treatment
import fr.univnantes.iut.info.mici.treatment.domain.TreatmentRepository

class ListTreatments(private val repository: TreatmentRepository) {
    operator fun invoke(): List<Treatment> = repository.findAll()
}
