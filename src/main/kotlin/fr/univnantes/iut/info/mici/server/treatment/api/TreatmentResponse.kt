package fr.univnantes.iut.info.mici.server.treatment.api

import fr.univnantes.iut.info.mici.server.treatment.domain.Treatment
import kotlinx.serialization.Serializable

/**
 * A treatment as the API returns it.
 *
 * @property id id of the treatment, as a UUID string.
 * @property name name of the treatment.
 */
@Serializable
data class TreatmentResponse(val id: String, val name: String)

/**
 * Converts a treatment of the domain to its JSON form.
 *
 * @return the response with the id and the name of the treatment.
 */
fun Treatment.toResponse() = TreatmentResponse(id = id.value.toString(), name = name)
