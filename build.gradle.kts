import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.FailOnSeverity
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jlleitschuh.gradle.ktlint.reporter.ReporterType
import org.jlleitschuh.gradle.ktlint.tasks.KtLintCheckTask
import org.jlleitschuh.gradle.ktlint.tasks.KtLintFormatTask

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.pitest)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dokka)
    jacoco
    `maven-publish`
}

group = "fr.univnantes.iut.info.mici"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

// OpenAPI specification inferred from the routes at compile time, completed by describe { } on each route
ktor {
    openApi {
        enabled = true
    }
}

// ./gradlew importCatalog --args="<folder of the BDPM files> <date of the BDPM, yyyy-MM-dd>"
val importCatalog = tasks.register<JavaExec>("importCatalog") {
    group = "application"
    description = "Imports the BDPM files of a folder into the catalog of the database of .env"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "fr.univnantes.iut.info.mici.server.plugins.CatalogImportCommandKt"
}

// ./gradlew run and importCatalog read .env like scripts/runServer.sh, on every system; a variable already set in the
// shell wins
listOf(tasks.named<JavaExec>("run"), importCatalog).forEach { task ->
    task.configure {
        val dotEnv = layout.projectDirectory.file(".env").asFile
        if (dotEnv.exists()) {
            dotEnv
                .readLines()
                .map(String::trim)
                .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
                .map { it.substringBefore('=').trim() to it.substringAfter('=').trim().removeSurrounding("\"") }
                .filter { (name, _) -> System.getenv(name) == null }
                .forEach { (name, value) -> environment(name, value) }
        }
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    // Ktor server
    implementation(ktorLibs.server.core)
    implementation(ktorLibs.server.netty)
    implementation(ktorLibs.server.config.yaml)
    implementation(ktorLibs.server.callId)
    implementation(ktorLibs.server.contentNegotiation)
    implementation(ktorLibs.server.resources)
    implementation(ktorLibs.server.statusPages)
    implementation(ktorLibs.server.rateLimit)
    implementation(ktorLibs.server.forwardedHeader)
    implementation(ktorLibs.server.routingOpenapi)
    implementation(ktorLibs.server.swagger)
    implementation(ktorLibs.serialization.kotlinx.json)

    // Ktor client, to download the BDPM
    implementation(ktorLibs.client.core)
    implementation(ktorLibs.client.cio)

    // Logging
    implementation(libs.logback.classic)

    // Database
    implementation(libs.postgresql)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.sqlite.jdbc)

    // Tests (JUnit 5)
    testImplementation(kotlin("test"))
    testImplementation(ktorLibs.server.testHost)
    testImplementation(ktorLibs.client.mock)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

val buildInfo = tasks.register<WriteProperties>("buildInfo") {
    destinationFile = layout.buildDirectory.file("generated/build-info/build-info.properties")
    property("name", rootProject.name)
    property("version", project.version)
}

tasks.processResources {
    from(buildInfo)
}

tasks.test {
    useJUnitPlatform()
    outputs.file(layout.buildDirectory.file("openapi/openapi.json"))
    testLogging {
        exceptionFormat = TestExceptionFormat.FULL
    }
    finalizedBy(tasks.jacocoTestReport)
}

testing {
    suites {
        register<JvmTestSuite>("konsistTest") {
            useJUnitJupiter(libs.versions.junit)
            dependencies {
                implementation(libs.konsist)
            }
            // Konsist pulls a newer kotlin-stdlib, unreadable by the IntelliJ Kotlin plugin of the project version
            listOf(
                sources.compileClasspathConfigurationName,
                sources.runtimeClasspathConfigurationName,
            ).forEach { classpath ->
                configurations.named(classpath) {
                    resolutionStrategy.eachDependency {
                        if (requested.group == "org.jetbrains.kotlin" &&
                            (requested.name.startsWith("kotlin-stdlib") || requested.name == "kotlin-reflect")
                        ) {
                            useVersion(libs.versions.kotlin.get())
                        }
                    }
                }
            }
            targets.configureEach {
                testTask.configure {
                    // Konsist reads the sources, not the compiled classes
                    inputs.dir("src/main/kotlin").withPropertyName("productionSources")
                    inputs.dir("src/test/kotlin").withPropertyName("testSources")
                    inputs.file("config/dokka/Module.md").withPropertyName("moduleDescription")
                    testLogging {
                        events("failed")
                        exceptionFormat = TestExceptionFormat.FULL
                        // The pre-push hook runs Gradle with --warn, which hides the lifecycle level above
                        warn {
                            events("failed")
                            exceptionFormat = TestExceptionFormat.FULL
                        }
                    }
                }
            }
        }
        register<JvmTestSuite>("integrationTest") {
            useJUnitJupiter(libs.versions.junit)
            dependencies {
                implementation(project())
                implementation(libs.kotlin.test.junit5)
                implementation(ktorLibs.server.testHost)
                implementation(libs.exposed.jdbc)
                implementation(libs.flyway.core)
            }
            // Like src/test, sees the internal declarations of main (the Exposed tables of each slice)
            kotlin.target.compilations.named(name) {
                associateWith(kotlin.target.compilations.getByName("main"))
            }
            targets.configureEach {
                testTask.configure {
                    shouldRunAfter(tasks.test)
                    // Depends on an external database, which Gradle cannot see: never consider the result up to date
                    outputs.upToDateWhen { false }
                    testLogging {
                        exceptionFormat = TestExceptionFormat.FULL
                    }
                }
            }
        }
    }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        // Read by GitLab to highlight covered lines in merge requests
        xml.required = true
        // Read by the CI to print the total coverage
        csv.required = true
        html.required = true
    }
}

// Mutation testing: ./gradlew pitest
// Report: build/reports/pitest/index.html
pitest {
    pitestVersion.set(libs.versions.pitest.asProvider())
    junit5PluginVersion.set(libs.versions.pitest.junit5.plugin)

    // Classes to mutate and tests to run against them
    targetClasses.set(setOf("fr.univnantes.iut.info.mici.server.*"))
    targetTests.set(setOf("fr.univnantes.iut.info.mici.server.*"))

    // The integration tests also kill mutants: ./gradlew pitest needs postgres-test, like ./gradlew integrationTest
    testSourceSets.set(listOf(sourceSets.test.get(), sourceSets.getByName("integrationTest")))

    // Ktor configuration has no business logic worth mutating
    excludedClasses.set(setOf("fr.univnantes.iut.info.mici.server.plugins.*"))

    // Methods generated by Kotlin for data classes
    excludedMethods.set(setOf("toString", "hashCode", "equals", "copy", "component*"))

    // Skip the null checks and the result checks of suspend functions inserted by the Kotlin compiler, and the OpenAPI
    // descriptions of the routes, which ApiDocsTest checks
    avoidCallsTo.set(setOf("kotlin.jvm.internal", "kotlin.ResultKt", "io.ktor.openapi"))

    // Broader set of mutators than the default one
    mutators.set(setOf("STRONGER"))

    threads.set(minOf(Runtime.getRuntime().availableProcessors(), 8))
    outputFormats.set(setOf("HTML", "XML"))
    timestampedReports.set(false)

    // Do not fail while there is no business logic to mutate yet
    failWhenNoMutations.set(false)

    mutationThreshold.set(85)
    testStrengthThreshold.set(85)
}

// Online docs linked from the HTML documentation, each with its package list in config/dokka/package-lists/<name>
val dokkaDocumentationLinks = mapOf(
    "kotlin-stdlib" to "https://kotlinlang.org/api/core/",
    "jdk" to "https://docs.oracle.com/en/java/javase/21/docs/api/",
    "ktor" to "https://api.ktor.io/",
    "kotlinx-coroutines" to "https://kotlinlang.org/api/kotlinx.coroutines/",
    "kotlinx-serialization" to "https://kotlinlang.org/api/kotlinx.serialization/",
    "exposed" to "https://jetbrains.github.io/Exposed/api/",
)

// HTML documentation of the KDoc: ./gradlew dokkaGenerate, in build/dokka/html
dokka {
    moduleName.set("mici-server")
    moduleVersion.set(providers.environmentVariable("DOCS_VERSION").orElse(version.toString()))
    dokkaPublications.html {
        // Zero warning: an unresolved type or a broken link fails the build
        failOnWarning.set(true)
        suppressInheritedMembers.set(true)
    }
    pluginsConfiguration.html {
        customStyleSheets.from("config/dokka/mici.css")
        footerMessage.set("MICI, SAE5, Équipe 2 (TD1)")
    }
    dokkaSourceSets.configureEach {
        // Description of the module and of each package
        includes.from("config/dokka/Module.md")
        sourceLink {
            localDirectory.set(file("src/main/kotlin"))
            remoteUrl(
                "https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/src/main/kotlin",
            )
            remoteLineSuffix.set("#L")
        }
        // The package lists of the linked docs are read from config/dokka/package-lists, never downloaded: a failed
        // download silently drops the links
        enableKotlinStdLibDocumentationLink.set(false)
        enableJdkDocumentationLink.set(false)
        enableAndroidDocumentationLink.set(false)
        dokkaDocumentationLinks.forEach { (name, docsUrl) ->
            externalDocumentationLinks.register("local-$name") {
                url(docsUrl)
                packageListUrl(file("config/dokka/package-lists/$name").toURI().toString())
            }
        }
    }
}

// Code style, rules in .editorconfig: ./gradlew ktlintCheck, fixed by ./gradlew ktlintFormat
ktlint {
    version = libs.versions.ktlint.asProvider()
    // Shows the rule of each finding
    verbose = true
    // Read by the code-quality job of the CI
    if (providers.environmentVariable("CI").isPresent) {
        reporters { reporter(ReporterType.SARIF) }
    }
}

// Static analysis: ./gradlew detekt (fast, without types) or detektMain and detektTest (with types)
detekt {
    config.setFrom("config/detekt/detekt.yml")
    buildUponDefaultConfig = true
    allRules = true
    failOnSeverity = FailOnSeverity.Info
    // Also checked by the pre-commit hook, which runs detekt without types
    source.from("src/konsistTest/kotlin", "src/integrationTest/kotlin")
}

val detektScripts = tasks.register<Detekt>("detektScripts") {
    description = "Runs detekt analysis on the Gradle build scripts"
    config.setFrom(detekt.config)
    buildUponDefaultConfig = detekt.buildUponDefaultConfig
    allRules = detekt.allRules
    failOnSeverity = detekt.failOnSeverity
    setSource(fileTree(layout.projectDirectory) { include("*.gradle.kts") })
}

val kotlinLint = tasks.register("kotlinLint") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs ktlint, detekt with types and the architecture rules on all the Kotlin code, as the CI lint job"
    dependsOn(
        tasks.ktlintCheck,
        tasks.named("detektMain"),
        tasks.named("detektTest"),
        tasks.named("detektKonsistTest"),
        tasks.named("detektIntegrationTest"),
        detektScripts,
        tasks.named("konsistTest"),
    )
}

tasks.check {
    dependsOn(kotlinLint)
}

tasks.withType<Detekt>().configureEach {
    mustRunAfter(tasks.withType<KtLintFormatTask>())
}

// Set by the pre-commit hook: files listing the staged files to check (lintFiles) and, among them, the ones to format
fun stagedFiles(property: String): Set<File>? = providers.gradleProperty(property).orNull?.let { listFile ->
    file(listFile)
        .readLines()
        .filter(String::isNotBlank)
        .map { file(it).canonicalFile }
        .toSet()
}

fun onlyFiles(type: Class<out Task>, files: Set<File>) {
    tasks.withType(type).configureEach {
        (this as PatternFilterable).exclude { !it.isDirectory && it.file.canonicalFile !in files }
    }
}

stagedFiles("lintFiles")?.let { lintFiles ->
    val formatFiles = stagedFiles("formatFiles").orEmpty()
    onlyFiles(KtLintFormatTask::class.java, formatFiles)
    onlyFiles(KtLintCheckTask::class.java, lintFiles - formatFiles)
    onlyFiles(Detekt::class.java, lintFiles)
}

if (providers.gradleProperty("lintFiles").isPresent ||
    providers.gradleProperty("noLintReports").isPresent ||
    providers.environmentVariable("CI").isPresent
) {
    tasks.withType<Detekt>().configureEach {
        reports {
            checkstyle.required = false
            html.required = false
            markdown.required = false
            // Read by the code-quality job of the CI
            sarif.required = providers.environmentVariable("CI").isPresent
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("fatJar") {
            artifact(tasks.shadowJar) {
                // Main artifact of the package, without the "-all" suffix of the fat jar
                classifier = null
            }
        }
    }
    repositories {
        // Only in GitLab CI: locally, there is no repository to publish to
        System.getenv("CI_API_V4_URL")?.let { apiUrl ->
            maven {
                url = uri("$apiUrl/projects/${System.getenv("CI_PROJECT_ID")}/packages/maven")
                credentials(HttpHeaderCredentials::class) {
                    name = "Job-Token"
                    value = System.getenv("CI_JOB_TOKEN")
                }
                authentication {
                    create<HttpHeaderAuthentication>("header")
                }
            }
        }
    }
}
