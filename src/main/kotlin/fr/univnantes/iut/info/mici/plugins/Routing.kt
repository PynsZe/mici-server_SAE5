package fr.univnantes.iut.info.mici.plugins

import MySession
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.resources.*
import io.ktor.server.resources.*
import io.ktor.server.auth.*
import io.ktor.server.sessions.*

fun Application.configureRouting() {
    routing {
        get("/_health") {
            call.respondText("Hello, World!")
        }
    }
}