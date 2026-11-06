pluginManagement {
    repositories {
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("ktorLibs").from("io.ktor:ktor-version-catalog:3.6.0")
    }
}

rootProject.name = "mici-server"

// Git hooks of .githooks, installed by the first Gradle build of a clone, never in CI
if (System.getenv("CI") == null && rootDir.resolve(".git").exists()) {
    runCatching {
        val hooksPath = providers
            .exec {
                commandLine("git", "config", "--get", "core.hooksPath")
                isIgnoreExitValue = true
            }.standardOutput.asText
            .get()
            .trim()
        if (hooksPath != ".githooks") {
            providers.exec { commandLine("git", "config", "core.hooksPath", ".githooks") }.result.get()
        }
    }
}
