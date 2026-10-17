package fr.univnantes.iut.info.mici.plugins

import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

fun Application.configureRouting() {
    routing {
        get("/_health") {
            call.respondText("Hello, World!")
        }
    }
}
