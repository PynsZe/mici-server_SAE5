package fr.univnantes.iut.info.mici.server.plugins

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.routing.Route
import kotlin.time.Duration.Companion.seconds

private val PER_IP = RateLimitName("perIp")
private const val DEFAULT_REQUESTS = 60
private const val DEFAULT_WINDOW_SECONDS = 60

/**
 * Limits the requests of each IP address on the routes wrapped in [limitedPerIp]: rateLimit.requests per
 * rateLimit.windowSeconds, 60 per minute by default. Beyond, the answer is 429 with Retry-After. The counter of an
 * address stays in memory until the end of its window, then is forgotten; it is never written.
 */
fun Application.configureRateLimiting() {
    val requests = environment.config.intOrNull("rateLimit.requests") ?: DEFAULT_REQUESTS
    val windowSeconds = environment.config.intOrNull("rateLimit.windowSeconds") ?: DEFAULT_WINDOW_SECONDS
    install(RateLimit) {
        register(PER_IP) {
            rateLimiter(limit = requests, refillPeriod = windowSeconds.seconds)
            requestKey { call -> call.request.origin.remoteAddress }
        }
    }
}

/**
 * Puts the routes of [build] under the limit per IP address of [configureRateLimiting].
 *
 * @param build routes to limit.
 * @return the route that holds them.
 */
fun Route.limitedPerIp(build: Route.() -> Unit): Route = rateLimit(PER_IP, build)

private fun ApplicationConfig.intOrNull(path: String): Int? = propertyOrNull(path)?.run { getString().toInt() }
