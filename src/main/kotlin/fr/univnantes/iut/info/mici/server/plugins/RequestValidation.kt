package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.treatment.api.treatmentValidation
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.requestvalidation.RequestValidation

fun Application.configureRequestValidation() {
    install(RequestValidation) {
        treatmentValidation()
    }
}
