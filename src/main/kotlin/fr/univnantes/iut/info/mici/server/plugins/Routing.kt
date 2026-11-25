package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

/** Composition root: the only place where the slices get their repositories and use cases; also serves /_health. */
fun Application.configureRouting(database: AppDatabase) {
    routing {
        get("/_health") {
            if (database.isReachable()) {
                call.respondText("OK")
            } else {
                call.respondText(text = "Database unreachable", status = HttpStatusCode.ServiceUnavailable)
            }
        }
    }
}
