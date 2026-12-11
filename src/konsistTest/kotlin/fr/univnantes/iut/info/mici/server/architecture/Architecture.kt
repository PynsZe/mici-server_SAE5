package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoImportDeclaration
import com.lemonappdev.konsist.api.provider.KoPackageProvider
import com.lemonappdev.konsist.api.verify.assertFalse

const val ROOT_PACKAGE = "fr.univnantes.iut.info.mici.server"
const val CONFIG_PACKAGE = "$ROOT_PACKAGE.plugins"
const val EXPOSED_PACKAGE = "org.jetbrains.exposed"
const val EXPOSED_TRANSACTIONS_PACKAGE = "org.jetbrains.exposed.v1.jdbc.transactions"
const val TRANSACTIONS_FILE = "$ROOT_PACKAGE.shared.infrastructure.Transactions"
const val ARCHITECTURE_DOC =
    "https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/docs/architecture.md#architecture"

const val SHARED = "shared"
const val API = "api"
const val APPLICATION = "application"
const val DOMAIN = "domain"
const val INFRASTRUCTURE = "infrastructure"

val ALLOWED_LAYER_DEPENDENCIES = mapOf(
    API to setOf(APPLICATION, DOMAIN),
    APPLICATION to setOf(DOMAIN),
    DOMAIN to emptySet(),
    INFRASTRUCTURE to setOf(DOMAIN),
)
val LAYERS = ALLOWED_LAYER_DEPENDENCIES.keys

// Layers whose public declarations document every parameter and their result (rule 29)
val DOCUMENTED_LAYERS = setOf(DOMAIN, APPLICATION)

const val REPOSITORY = "Repository"

const val SERIALIZATION_LIBRARY = "kotlinx.serialization"
const val ROUTING_LIBRARY = "io.ktor.server.routing"
val APPLICATION_FORBIDDEN_LIBRARIES = listOf("io.ktor", EXPOSED_PACKAGE)
val DOMAIN_FORBIDDEN_LIBRARIES = APPLICATION_FORBIDDEN_LIBRARIES + SERIALIZATION_LIBRARY

val productionScope: KoScope by lazy { Konsist.scopeFromProduction() }

fun String.isInPackage(packageName: String) = this == packageName || startsWith("$packageName.")

fun String.isInAnyPackage(packageNames: Collection<String>) = packageNames.any(::isInPackage)

fun topPackageOf(packageName: String): String? {
    if (packageName == ROOT_PACKAGE || !packageName.isInPackage(ROOT_PACKAGE)) return null
    return packageName
        .removePrefix("$ROOT_PACKAGE.")
        .substringBefore('.')
        .takeUnless { "$ROOT_PACKAGE.$it" == CONFIG_PACKAGE }
}

fun sliceOf(packageName: String): String? = topPackageOf(packageName)?.takeUnless { it == SHARED }

fun layerOf(packageName: String): String? {
    val topPackage = topPackageOf(packageName) ?: return null
    return packageName
        .removePrefix("$ROOT_PACKAGE.$topPackage")
        .removePrefix(".")
        .substringBefore('.')
        .takeIf { it in LAYERS }
}

val KoFileDeclaration.packageName: String get() = packagee?.name.orEmpty()

val KoPackageProvider.layer: String? get() = layerOf(packagee?.name.orEmpty())

val KoImportDeclaration.packageName: String get() = name.substringBeforeLast('.')

fun KoFileDeclaration.importsAny(packageNames: Collection<String>) =
    imports.any { it.name.isInAnyPackage(packageNames) }

fun filesInLayer(layer: String) = productionScope.files.filter { it.layer == layer }

// Konsist names a failure after the calling function: the test name is passed on
fun assertNoImport(
    testName: String,
    files: List<KoFileDeclaration>,
    forbiddenPackages: Collection<String>,
    message: String,
) {
    files.assertFalse(additionalMessage = message, testName = testName) { it.importsAny(forbiddenPackages) }
}

fun ruleMessage(number: String, rule: String, fix: String) = """
    |Broken rule $number: $rule
    |How to fix: $fix
    |Documentation: $ARCHITECTURE_DOC
""".trimMargin()
