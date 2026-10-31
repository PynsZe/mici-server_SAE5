package fr.univnantes.iut.info.mici.server.treatment.api

import kotlinx.serialization.Serializable

@Serializable
data class TreatmentRequest(val name: String)
