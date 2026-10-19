package fr.univnantes.iut.info.mici.treatment.api

import fr.univnantes.iut.info.mici.treatment.domain.Treatment
import kotlinx.serialization.Serializable

@Serializable
data class TreatmentResponse(val id: String, val name: String)

fun Treatment.toResponse() = TreatmentResponse(id = id.value.toString(), name = name)
