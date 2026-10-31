package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test

class ConventionRulesTest {

    @Test
    fun `files that declare routes are in api`() {
        productionScope.files
            .filter { it.importsAny(listOf(ROUTING_LIBRARY)) }
            .filterNot { file -> file.packageName.isInAnyPackage(Allowlist.packagesWithRoutingOutsideApi) }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "13",
                    rule = "a file that imports $ROUTING_LIBRARY is in $API",
                    fix = "move the routes to the $API package of the slice, in a Route.xxxRoutes() function",
                ),
            ) { it.layer == API }
    }

    @Test
    fun `serializable classes are requests or responses of api`() {
        productionScope
            .classes(includeNested = true, includeLocal = false)
            .filter { it.hasAnnotationWithName("$SERIALIZATION_LIBRARY.Serializable") }
            .filterNot { it.fullyQualifiedName in Allowlist.serializableClassesOutsideApi }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "14",
                    rule = "a @Serializable class is in $API and its name ends with Request or Response",
                    fix = "keep the domain free of serialization: declare a XxxRequest or XxxResponse in $API " +
                        "and convert it from or to the domain",
                ),
            ) { serializable ->
                serializable.layer == API && listOf("Request", "Response").any(serializable.name::endsWith)
            }
    }

    @Test
    fun `transactions are opened only by the query function of Transactions`() {
        productionScope.files
            .filter { it.importsAny(listOf(EXPOSED_TRANSACTIONS_PACKAGE)) }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "18",
                    rule = "only $TRANSACTIONS_FILE imports $EXPOSED_TRANSACTIONS_PACKAGE",
                    fix = "call database.query { ... } instead of transaction { ... }: it runs outside the threads " +
                        "of Ktor",
                ),
            ) { "${it.packageName}.${it.name}" == TRANSACTIONS_FILE }
    }

    @Test
    fun `use cases have a single public function, operator fun invoke`() {
        productionScope
            .classes(includeNested = false, includeLocal = false)
            .filter { it.layer == APPLICATION }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "15",
                    rule = "a class of $APPLICATION is one use case, with operator fun invoke as only public function",
                    fix = "split the class into one use case per action, named after it (CreateTreatment), " +
                        "and make the other functions private",
                ),
            ) { useCase ->
                val publicFunctions = useCase
                    .functions(includeNested = false, includeLocal = false)
                    .filter { it.hasPublicOrDefaultModifier }
                publicFunctions.singleOrNull()?.let { it.name == "invoke" && it.hasOperatorModifier } == true
            }
    }
}
