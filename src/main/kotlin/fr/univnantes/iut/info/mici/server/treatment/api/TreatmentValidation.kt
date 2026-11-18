package fr.univnantes.iut.info.mici.server.treatment.api

import io.ktor.server.plugins.requestvalidation.RequestValidationConfig
import io.ktor.server.plugins.requestvalidation.ValidationResult

/**
 * Rejects a [TreatmentRequest] with a blank name: the call answers 400 with the reason, through the status pages.
 */
fun RequestValidationConfig.treatmentValidation() {
    validate<TreatmentRequest> { request ->
        if (request.name.isBlank()) {
            ValidationResult.Invalid("name must not be blank")
        } else {
            ValidationResult.Valid
        }
    }
}
