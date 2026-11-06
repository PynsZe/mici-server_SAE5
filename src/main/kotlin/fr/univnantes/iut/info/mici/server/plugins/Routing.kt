package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.treatment.api.treatmentRoutes
import fr.univnantes.iut.info.mici.server.treatment.application.CreateTreatment
import fr.univnantes.iut.info.mici.server.treatment.application.ListTreatments
import fr.univnantes.iut.info.mici.server.treatment.infrastructure.InMemoryTreatmentRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

// Composition root: the only place where the slices get their repositories and use cases
fun Application.configureRouting(database: AppDatabase) {
    routing {
        get("/_health") {
            if (database.isReachable()) {
                call.respondText("OK")
            } else {
                call.respondText(text = "Database unreachable", status = HttpStatusCode.ServiceUnavailable)
            }
        }

        val treatmentRepository = InMemoryTreatmentRepository()
        treatmentRoutes(
            createTreatment = CreateTreatment(treatmentRepository),
            listTreatments = ListTreatments(treatmentRepository),
        )
    }
}
