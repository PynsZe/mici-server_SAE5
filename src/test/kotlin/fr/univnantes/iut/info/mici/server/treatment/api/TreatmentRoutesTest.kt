package fr.univnantes.iut.info.mici.server.treatment.api

import fr.univnantes.iut.info.mici.server.plugins.configureSerialization
import fr.univnantes.iut.info.mici.server.plugins.configureStatusPages
import fr.univnantes.iut.info.mici.server.treatment.application.CreateTreatment
import fr.univnantes.iut.info.mici.server.treatment.application.ListTreatments
import fr.univnantes.iut.info.mici.server.treatment.infrastructure.InMemoryTreatmentRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TreatmentRoutesTest {

    private fun treatmentTest(block: suspend (HttpClient) -> Unit) {
        testApplication {
            application {
                configureSerialization()
                configureStatusPages()
                install(RequestValidation) { treatmentValidation() }
                routing {
                    val repository = InMemoryTreatmentRepository()
                    treatmentRoutes(
                        createTreatment = CreateTreatment(repository),
                        listTreatments = ListTreatments(repository),
                    )
                }
            }
            createClient { install(ContentNegotiation) { json() } }.use { block(it) }
        }
    }

    private suspend fun create(client: HttpClient, name: String): HttpResponse =
        client.post(urlString = "/treatments") {
            contentType(ContentType.Application.Json)
            setBody(TreatmentRequest(name = name))
        }

    @Test
    fun `POST creates a treatment and returns it with 201`() = treatmentTest { client ->
        val response = create(client = client, name = "Pentasa")
        assertEquals(expected = HttpStatusCode.Created, actual = response.status)
        val treatment = response.body<TreatmentResponse>()
        assertEquals(expected = "Pentasa", actual = treatment.name)
        assertTrue(treatment.id.isNotBlank())
    }

    @Test
    fun `GET returns the created treatments`() = treatmentTest { client ->
        val created = create(client = client, name = "Pentasa").body<TreatmentResponse>()
        val response = client.get(urlString = "/treatments")
        assertEquals(expected = HttpStatusCode.OK, actual = response.status)
        assertEquals(expected = listOf(created), actual = response.body<List<TreatmentResponse>>())
    }

    @Test
    fun `POST with a blank name gives 400 and creates nothing`() = treatmentTest { client ->
        val response = create(client = client, name = " ")
        assertEquals(expected = HttpStatusCode.BadRequest, actual = response.status)
        assertTrue(client.get(urlString = "/treatments").body<List<TreatmentResponse>>().isEmpty())
    }
}
