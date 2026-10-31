package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test

class LayerRulesTest {

    @Test
    fun `api depends on application and domain, application and infrastructure on domain, domain on nothing`() {
        // Konsist fails on a layer without files
        val layers = LAYERS
            .filter { filesInLayer(it).isNotEmpty() }
            .associateWith { Layer(name = it, rootPackage = "$ROOT_PACKAGE..$it..") }
        if (layers.isEmpty()) return
        productionScope.assertArchitecture(
            additionalMessage = ruleMessage(
                number = "4 to 7",
                rule = "dependencies go api -> application -> domain <- infrastructure",
                fix = "move the code to the right layer, or declare an interface in the domain " +
                    "and implement it in infrastructure",
            ),
        ) {
            // Konsist 0.18.1 dependsOn() ignores imports of unlisted layers: forbidden layers are explicit
            layers.forEach { (name, layer) ->
                val allowed = ALLOWED_LAYER_DEPENDENCIES.getValue(name)
                val forbidden = layers.filterKeys { it != name && it !in allowed }.values.toSet()
                when {
                    allowed.isEmpty() -> layer.dependsOnNothing()
                    forbidden.isEmpty() -> layer.include()
                    else -> layer.doesNotDependOn(layers = forbidden)
                }
            }
        }
    }

    @Test
    fun `application imports neither HTTP nor the database`() {
        assertNoImport(
            testName = "application imports neither HTTP nor the database",
            files = filesInLayer(APPLICATION),
            forbiddenPackages = APPLICATION_FORBIDDEN_LIBRARIES,
            message = ruleMessage(
                number = "5",
                rule = "$APPLICATION imports none of $APPLICATION_FORBIDDEN_LIBRARIES",
                fix = "handle HTTP in $API and use the database in $INFRASTRUCTURE, behind a domain interface",
            ),
        )
    }

    @Test
    fun `domain is plain Kotlin`() {
        assertNoImport(
            testName = "domain is plain Kotlin",
            files = filesInLayer(DOMAIN),
            forbiddenPackages = DOMAIN_FORBIDDEN_LIBRARIES,
            message = ruleMessage(
                number = "7",
                rule = "$DOMAIN is plain Kotlin: none of $DOMAIN_FORBIDDEN_LIBRARIES",
                fix = "put @Serializable classes in $API and database code in $INFRASTRUCTURE, " +
                    "then convert from and to the domain there",
            ),
        )
    }

    @Test
    fun `only infrastructure and the Ktor configuration import Exposed`() {
        productionScope.files
            .filter { it.importsAny(listOf(EXPOSED_PACKAGE)) }
            .filterNot { file -> file.packageName.isInAnyPackage(Allowlist.packagesWithDatabaseOutsideInfrastructure) }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "17",
                    rule = "a file that imports $EXPOSED_PACKAGE is in $INFRASTRUCTURE (of a slice or of $SHARED)",
                    fix = "move the database code to a XxxRepository implementation in $INFRASTRUCTURE",
                ),
            ) { it.layer == INFRASTRUCTURE }
    }

    @Test
    fun `api uses no repository`() {
        filesInLayer(API).assertFalse(
            additionalMessage = ruleMessage(
                number = "19",
                rule = "a file of $API uses no XxxRepository",
                fix = "call a use case of $APPLICATION, which uses the repository",
            ),
        ) { file -> file.imports.any { it.name.substringAfterLast('.').endsWith(REPOSITORY) } }
    }
}
