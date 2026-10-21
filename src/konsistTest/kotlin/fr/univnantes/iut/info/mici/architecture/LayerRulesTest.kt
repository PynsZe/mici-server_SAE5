package fr.univnantes.iut.info.mici.architecture

import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test

class LayerRulesTest {

    private fun assertNoImport(testName: String, layer: String, forbiddenPackages: List<String>, message: String) {
        productionScope.files
            .filter { layerOf(it.packageName) == layer }
            .assertFalse(additionalMessage = message, testName = testName) { file ->
                file.imports.any { import -> forbiddenPackages.any(import.name::isInPackage) }
            }
    }

    @Test
    fun `api depends on application and domain, application and infrastructure on domain, domain on nothing`() {
        // Konsist fails on a layer without files
        val layers = LAYERS
            .filter { layer -> productionScope.files.any { layerOf(it.packageName) == layer } }
            .associateWith { Layer(name = it, rootPackage = "$ROOT_PACKAGE..$it..") }
        if (layers.isEmpty()) return
        productionScope.assertArchitecture(
            additionalMessage = ruleMessage(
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
    fun `only infrastructure and the Ktor configuration import Exposed`() {
        productionScope.files
            .filter { file -> file.imports.any { it.name.isInPackage(EXPOSED_PACKAGE) } }
            .filterNot { file ->
                Allowlist.packagesWithDatabaseOutsideInfrastructure.any(file.packageName::isInPackage)
            }
            .assertTrue(
                additionalMessage = ruleMessage(
                    rule = "a file that imports $EXPOSED_PACKAGE is in $INFRASTRUCTURE (of a slice or of $SHARED)",
                    fix = "move the database code to a XxxRepository implementation in $INFRASTRUCTURE",
                ),
            ) { layerOf(it.packageName) == INFRASTRUCTURE }
    }

    @Test
    fun `application imports neither Ktor nor Exposed`() {
        assertNoImport(
            testName = "application imports neither Ktor nor Exposed",
            layer = APPLICATION,
            forbiddenPackages = listOf("io.ktor", "org.jetbrains.exposed"),
            message = ruleMessage(
                rule = "$APPLICATION imports neither io.ktor nor org.jetbrains.exposed",
                fix = "handle HTTP in $API and the database in $INFRASTRUCTURE, behind a domain interface",
            ),
        )
    }

    @Test
    fun `domain imports neither Ktor, nor Exposed, nor kotlinx serialization`() {
        assertNoImport(
            testName = "domain imports neither Ktor, nor Exposed, nor kotlinx serialization",
            layer = DOMAIN,
            forbiddenPackages = listOf("io.ktor", "org.jetbrains.exposed", "kotlinx.serialization"),
            message = ruleMessage(
                rule = "$DOMAIN is plain Kotlin: no io.ktor, org.jetbrains.exposed or kotlinx.serialization",
                fix = "put @Serializable classes in $API and database code in $INFRASTRUCTURE, " +
                    "then convert from and to the domain there",
            ),
        )
    }
}
