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

private const val DEFAULT_WINDOW_SECONDS = 60

/**
 * A limit per IP address, each with its own counter, set by rateLimit.<name>.limit requests per
 * rateLimit.<name>.windowSeconds, one minute by default.
 *
 * @property defaultLimit requests allowed per window when the configuration does not set it.
 */
enum class IpLimit(internal val defaultLimit: Int) {
    /** Light requests, such as the manifest: 60 a minute by default. */
    REQUESTS(defaultLimit = 60),

    /** Downloads of the catalog files, about 1.26 MB each: 10 a minute by default. */
    DOWNLOADS(defaultLimit = 10),
    ;

    internal val configName = name.lowercase()
    internal val rateLimitName = RateLimitName(configName)
}

/**
 * Limits the requests of each IP address on the routes wrapped in [limitedPerIp], with one counter per [IpLimit].
 * Beyond its limit, the answer is 429 with Retry-After. The counter of an address stays in memory until the end of its
 * window, then is forgotten; it is never written.
 */
fun Application.configureRateLimiting() {
    val config = environment.config
    install(RateLimit) {
        IpLimit.entries.forEach { ipLimit ->
            val path = "rateLimit.${ipLimit.configName}"
            val limit = config.intOrNull("$path.limit") ?: ipLimit.defaultLimit
            val windowSeconds = config.intOrNull("$path.windowSeconds") ?: DEFAULT_WINDOW_SECONDS
            register(ipLimit.rateLimitName) {
                rateLimiter(limit = limit, refillPeriod = windowSeconds.seconds)
                requestKey { call -> call.request.origin.remoteAddress }
            }
        }
    }
}

/**
 * Puts the routes of [build] under one of the limits per IP address of [configureRateLimiting].
 *
 * @param limit limit that counts these routes.
 * @param build routes to limit.
 * @return the route that holds them.
 */
fun Route.limitedPerIp(limit: IpLimit, build: Route.() -> Unit): Route = rateLimit(limit.rateLimitName, build)

private fun ApplicationConfig.intOrNull(path: String): Int? = propertyOrNull(path)?.run { getString().toInt() }
