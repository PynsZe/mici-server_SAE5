package fr.univnantes.iut.info.mici.server.treatment.api

import fr.univnantes.iut.info.mici.server.treatment.application.CreateTreatment
import fr.univnantes.iut.info.mici.server.treatment.application.ListTreatments
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/**
 * Mounts GET and POST /treatments, documented in the OpenAPI specification by the comments above each route.
 *
 * @param createTreatment use case behind POST.
 * @param listTreatments use case behind GET.
 */
fun Route.treatmentRoutes(createTreatment: CreateTreatment, listTreatments: ListTreatments) {
    route("/treatments") {
        // Lists the treatments.
        // OperationId: listTreatments
        // Tag: treatments
        get {
            call.respond(listTreatments().map { it.toResponse() })
        }

        // Creates a treatment.
        // OperationId: createTreatment
        // Tag: treatments
        // Response: 400 text/plain The name is blank.
        post {
            val request = call.receive<TreatmentRequest>()
            call.respond(HttpStatusCode.Created, createTreatment(request.name).toResponse())
        }
    }
}
