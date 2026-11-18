package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation

/** Reads and writes the request and response bodies as JSON. */
fun Application.configureSerialization() {
    install(ContentNegotiation) {
        json()
    }
}
