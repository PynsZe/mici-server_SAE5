package fr.univnantes.iut.info.mici.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoImportDeclaration
import com.lemonappdev.konsist.api.provider.KoPackageProvider

// The only project-specific values: the rules are reused as is in mici_client
const val ROOT_PACKAGE = "fr.univnantes.iut.info.mici"
const val CONFIG_PACKAGE = "$ROOT_PACKAGE.plugins"
const val EXPOSED_PACKAGE = "org.jetbrains.exposed"
const val EXPOSED_TRANSACTIONS_PACKAGE = "org.jetbrains.exposed.v1.jdbc.transactions"
const val TRANSACTIONS_FILE = "$ROOT_PACKAGE.shared.infrastructure.Transactions"
const val ARCHITECTURE_DOC =
    "https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/README.md#architecture"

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

val productionScope: KoScope by lazy { Konsist.scopeFromProduction() }

fun String.isInPackage(packageName: String) = this == packageName || startsWith("$packageName.")

fun topPackageOf(packageName: String): String? {
    if (packageName == ROOT_PACKAGE || !packageName.isInPackage(ROOT_PACKAGE)) return null
    return packageName.removePrefix("$ROOT_PACKAGE.").substringBefore('.')
        .takeUnless { "$ROOT_PACKAGE.$it" == CONFIG_PACKAGE }
}

fun sliceOf(packageName: String): String? = topPackageOf(packageName)?.takeUnless { it == SHARED }

fun layerOf(packageName: String): String? {
    val topPackage = topPackageOf(packageName) ?: return null
    return packageName.removePrefix("$ROOT_PACKAGE.$topPackage").removePrefix(".").substringBefore('.')
        .takeIf { it in LAYERS }
}

val KoFileDeclaration.packageName: String get() = packagee?.name.orEmpty()

val KoPackageProvider.layer: String? get() = layerOf(packagee?.name.orEmpty())

val KoImportDeclaration.packageName: String get() = name.substringBeforeLast('.')

fun ruleMessage(rule: String, fix: String) = """
    |Broken rule: $rule
    |How to fix: $fix
    |Documentation: $ARCHITECTURE_DOC
""".trimMargin()
