package fr.univnantes.iut.info.mici.server.treatment.api

import kotlinx.serialization.Serializable

/**
 * JSON body of POST /treatments, checked by [treatmentValidation] before the route reads it.
 *
 * @property name name of the treatment to create.
 */
@Serializable
data class TreatmentRequest(val name: String)
