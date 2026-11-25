package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoKDocDeclaration
import com.lemonappdev.konsist.api.ext.provider.hasValidKDocReturnTag
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ConventionRulesTest {

    private fun KoKDocDeclaration?.documents(name: String) =
        this != null && (paramTags + propertyTags).any { it.value == name }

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

    @Test
    fun `public functions of domain and application document their parameters and result`() {
        productionScope
            .functions(includeNested = true, includeLocal = false)
            .filter { it.layer in DOCUMENTED_LAYERS && it.hasPublicOrDefaultModifier && !it.hasOverrideModifier }
            .assertTrue(additionalMessage = KDOC_TAGS_MESSAGE) { function ->
                function.parameters.all { function.kDoc.documents(it.name) } &&
                    function.hasValidKDocReturnTag() &&
                    (!function.hasExpressionBody || function.returnType != null)
            }
    }

    @Test
    fun `public classes of domain and application document their constructor parameters`() {
        productionScope
            .classes(includeNested = true, includeLocal = false)
            .filter { it.layer in DOCUMENTED_LAYERS && it.hasPublicOrDefaultModifier }
            .assertTrue(additionalMessage = KDOC_TAGS_MESSAGE) { klass ->
                klass.primaryConstructor
                    ?.parameters
                    .orEmpty()
                    .all { klass.kDoc.documents(it.name) }
            }
    }

    @Test
    fun `every package of the production code is described in Module md`() {
        val packageTitles = File(Konsist.projectRootPath, MODULE_DOC).readLines().toSet()
        productionScope.files.assertTrue(
            additionalMessage = ruleMessage(
                number = "30",
                rule = "every package of the production code has its title '# Package <name>' in $MODULE_DOC",
                fix = "add '# Package <name>' to $MODULE_DOC, followed by one or two sentences on the role " +
                    "of the package and what it guarantees, without listing its classes",
            ),
        ) { "# Package ${it.packageName}" in packageTitles }
    }

    private companion object {
        const val MODULE_DOC = "config/dokka/Module.md"

        val KDOC_TAGS_MESSAGE = ruleMessage(
            number = "29",
            rule = "a public declaration of $DOMAIN or $APPLICATION, override excepted, has a @param or @property " +
                "per parameter (constructor parameters in the KDoc of the class), and a @return unless it returns " +
                "Unit; a function with an expression body writes its return type",
            fix = "complete its KDoc: @property for a val of the constructor, @param for any other parameter, " +
                "@return for the result; write the return type of a function with an expression body " +
                "(fun xxx(): Type = ...), which Konsist cannot read when it is inferred",
        )
    }
}
