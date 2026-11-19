package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.callid.CallId
import java.util.UUID

/**
 * Gives each call an id: the X-Request-Id header of the client when it is not empty, a new UUID otherwise. The id is
 * sent back in the X-Request-Id header of the answer.
 */
fun Application.configureMonitoring() {
    install(CallId) {
        header(HttpHeaders.XRequestId)
        generate { UUID.randomUUID().toString() }
        verify { callId: String ->
            callId.isNotEmpty()
        }
    }
}
