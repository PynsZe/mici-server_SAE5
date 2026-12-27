package fr.univnantes.iut.info.mici.server.plugins

import fr.univnantes.iut.info.mici.server.testing.unreachableDatabase
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.HttpMethodRouteSelector
import io.ktor.server.routing.routingRoot
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiDocsTest {

    @TempDir
    lateinit var catalogFilesDirectory: Path

    private fun withApplication(
        vararg settings: Pair<String, String>,
        block: suspend ApplicationTestBuilder.(Application) -> Unit,
    ) {
        testApplication {
            environment { config = MapApplicationConfig(*settings) }
            lateinit var application: Application
            application {
                configureServer(unreachableDatabase(), catalogFilesDirectory = catalogFilesDirectory)
                application = this
            }
            startApplication()
            block(application)
        }
    }

    private suspend fun ApplicationTestBuilder.specification(): JsonObject =
        Json.parseToJsonElement(client.get(SPECIFICATION_URL).bodyAsText()).jsonObject

    // "GET /_health" for each route of the routing tree of the application, whatever wraps it (limitedPerIp)
    private fun Application.declaredRoutes(): List<String> = routingRoot
        .descendants()
        .mapNotNull { route ->
            val path = route.toString().replace(NOT_IN_THE_PATH, "").ifEmpty { "/" }
            (route.selector as? HttpMethodRouteSelector)?.let { "${it.method.value} $path" }
        }.toList()

    private fun JsonObject.operation(route: String): JsonObject? {
        val (method, path) = route.split(" ", limit = 2)
        val pathItem = this["paths"]?.jsonObject?.get(path)?.jsonObject
        return pathItem?.get(method.lowercase())?.jsonObject
    }

    private fun JsonObject?.missingFields(): List<String> = when (this) {
        null -> listOf("the whole operation")

        else -> listOfNotNull(
            "summary".takeIf { this["summary"]?.run { jsonPrimitive.content }.isNullOrBlank() },
            "Tag".takeIf { this["tags"]?.jsonArray.isNullOrEmpty() },
            "OperationId".takeIf { this["operationId"]?.run { jsonPrimitive.content }.isNullOrBlank() },
        )
    }

    // Each "METHOD path" of the specification with its operation
    private fun JsonObject.operations(): Map<String, JsonObject> = this["paths"]
        ?.jsonObject
        .orEmpty()
        .flatMap { (path, pathItem) ->
            pathItem.jsonObject.map { (method, operation) -> "${method.uppercase()} $path" to operation.jsonObject }
        }.toMap()

    // Request body and responses sent as JSON, with their schema (null when missing)
    private fun JsonObject.jsonBodies(): Map<String, JsonObject?> {
        val responses = this["responses"]?.jsonObject.orEmpty().mapKeys { (code, _) -> "response $code" }
        val requestBody = listOfNotNull(this["requestBody"]?.let { "request body" to it })
        return (responses + requestBody)
            .mapValues { (_, body) -> body.jsonObject["content"]?.run { jsonObject[JSON_CONTENT_TYPE] } }
            .filterValues { it != null }
            .mapValues { (_, content) -> content?.jsonObject?.get("schema")?.jsonObject }
    }

    private fun JsonObject.resolve(schema: JsonObject): JsonObject? {
        val reference = schema["\$ref"]?.run { jsonPrimitive.content } ?: return schema
        val components = this["components"]?.jsonObject?.get("schemas")?.jsonObject
        return components?.get(reference.substringAfterLast('/'))?.jsonObject
    }

    // An object with properties, a list of them, or a primitive type
    private fun JsonObject.isComplete(schema: JsonObject?): Boolean {
        val resolved = schema?.let { resolve(it) } ?: return false
        val items = resolved["items"]?.jsonObject
        return when {
            items != null -> isComplete(items)

            resolved["type"]?.run {
                jsonPrimitive.content
            } == "object" -> !resolved["properties"]?.jsonObject.isNullOrEmpty()

            else -> resolved["type"] != null
        }
    }

    private fun JsonObject.schemaFaults(operation: JsonObject): List<String> {
        val emptySchemas = operation
            .jsonBodies()
            .filterValues { !isComplete(it) }
            .keys
            .map { "$it: empty JSON schema" }
        val undescribedErrors = operation["responses"]
            ?.jsonObject
            .orEmpty()
            .filter { (code, response) ->
                code.startsWith("4") &&
                    response.jsonObject["description"]?.run { jsonPrimitive.content }.isNullOrBlank()
            }.keys
            .map { "response $it: no description" }
        val noSuccess = listOf("no success (2xx) response")
            .takeIf {
                operation["responses"]
                    ?.jsonObject
                    .orEmpty()
                    .keys
                    .none { code -> code.startsWith("2") }
            }.orEmpty()
        return noSuccess + emptySchemas + undescribedErrors
    }

    @Test
    fun `every route is in the specification with a summary, a tag and an operationId`() =
        withApplication { application ->
            val specification = specification()
            val undocumented = application
                .declaredRoutes()
                .filterNot { it in TECHNICAL_ROUTES }
                .associateWith { specification.operation(it).missingFields() }
                .filterValues { it.isNotEmpty() }
            assertTrue(
                actual = undocumented.isEmpty(),
                message = undocumented.entries.joinToString(
                    separator = "\n",
                    prefix = "Routes not documented in the OpenAPI specification:\n",
                    postfix = "\nDocument each route with describe { }, in the api package of its slice: " +
                        "summary, operationId, tag(...) and one response per error code. See $DOC_URL",
                ) { (route, missing) -> "  $route: missing ${missing.joinToString()}" },
            )
        }

    @Test
    fun `operations have a success response, JSON schemas with properties and described errors`() =
        withApplication { _ ->
            val specification = specification()
            val faults = specification
                .operations()
                .filterKeys { it !in TECHNICAL_ROUTES }
                .mapValues { (_, operation) -> specification.schemaFaults(operation) }
                .filterValues { it.isNotEmpty() }
            assertTrue(
                actual = faults.isEmpty(),
                message = faults.entries.joinToString(
                    separator = "\n",
                    prefix = "Incomplete operations in the OpenAPI specification:\n",
                    postfix = "\nBodies come from the @Serializable XxxRequest and XxxResponse classes " +
                        "(call.receive and call.respond), error descriptions from the responses { } of describe. See $DOC_URL",
                ) { (operation, faultList) -> "  $operation: ${faultList.joinToString()}" },
            )
        }

    @Test
    fun `technical routes are not in the specification`() = withApplication { application ->
        val specification = specification()
        val documented = application.declaredRoutes().filter { specification.operation(it) != null }
        assertEquals(expected = emptyList(), actual = documented.filter { it in TECHNICAL_ROUTES })
    }

    @Test
    fun `writes the specification to build-openapi for the CI artifact`() = withApplication {
        val response = client.get(SPECIFICATION_URL)
        assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        File(SPECIFICATION_ARTIFACT).apply { parentFile.mkdirs() }.writeText(response.bodyAsText())
    }

    @Test
    fun `API_DOCS_ENABLED false turns off the page and the specification`() =
        withApplication("apiDocs.enabled" to "false") {
            assertEquals(expected = HttpStatusCode.NotFound, actual = client.get(SWAGGER_URL).status)
            assertEquals(expected = HttpStatusCode.NotFound, actual = client.get(SPECIFICATION_URL).status)
        }

    @Test
    fun `the specification is served by default`() = withApplication {
        assertEquals(expected = HttpStatusCode.OK, actual = client.get(SWAGGER_URL).status)
        assertTrue("openapi" in specification())
    }

    private companion object {
        // Selectors that are not in the URL, such as (method:GET) or (RateLimit requests)
        val NOT_IN_THE_PATH = Regex("""/\([^)]*\)""")
        const val SWAGGER_URL = "/swagger"
        const val SPECIFICATION_URL = "/swagger/openapi.json"
        const val SPECIFICATION_ARTIFACT = "build/openapi/openapi.json"
        const val JSON_CONTENT_TYPE = "application/json"
        const val DOC_URL =
            "https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/docs/" +
                "api-docs.md#documentation-de-lapi"

        // Routes left out of the specification on purpose
        val TECHNICAL_ROUTES = setOf(
            "GET /_health",
            "GET /swagger",
            "GET /swagger/openapi.json",
            "GET /swagger/oauth2-redirect.html",
        )
    }
}
