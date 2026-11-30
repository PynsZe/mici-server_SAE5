package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.callid.callId
import io.ktor.server.plugins.requestvalidation.RequestValidationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respondText

/**
 * Answers 400 with the reasons of a rejected request, and 400 without details to a malformed one (invalid JSON,
 * parameter of the wrong type). Any other error is logged with the id of the call and answered 500 with that id only,
 * since its text can hold SQL or table names.
 */
fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<RequestValidationException> { call, cause ->
            call.respondText(text = cause.reasons.joinToString(separator = "; "), status = HttpStatusCode.BadRequest)
        }
        exception<BadRequestException> { call, _ ->
            call.respondText(text = "Malformed request", status = HttpStatusCode.BadRequest)
        }
        exception<Throwable> { call, cause ->
            val requestId = call.callId ?: "without id"
            call.application.log.error("Unexpected error, request $requestId", cause)
            call.respondText(
                text = "Internal server error, request $requestId",
                status = HttpStatusCode.InternalServerError,
            )
        }
    }
}
