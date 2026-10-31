package fr.univnantes.iut.info.mici.server.treatment.api

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import kotlinx.serialization.Serializable

@Serializable
data class TreatmentResponse(val id: String, val name: String)

fun Treatment.toResponse() = TreatmentResponse(id = id.value.toString(), name = name)
