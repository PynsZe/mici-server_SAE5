package fr.univnantes.iut.info.mici.server.treatment.api

import io.ktor.server.plugins.requestvalidation.RequestValidationConfig
import io.ktor.server.plugins.requestvalidation.ValidationResult

fun RequestValidationConfig.treatmentValidation() {
    validate<TreatmentRequest> { request ->
        if (request.name.isBlank()) {
            ValidationResult.Invalid("name must not be blank")
        } else {
            ValidationResult.Valid
        }
    }
}
