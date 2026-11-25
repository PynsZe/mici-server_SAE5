package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.requestvalidation.RequestValidation

/** Installs the validation of the request bodies; each slice adds its own rules here. */
fun Application.configureRequestValidation() {
    install(RequestValidation)
}
