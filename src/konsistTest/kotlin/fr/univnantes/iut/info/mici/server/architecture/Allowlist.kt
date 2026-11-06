package fr.univnantes.iut.info.mici.server.architecture

object Allowlist {
    // Entry point referenced by application.yaml
    val filesOutsideSlices = setOf("$ROOT_PACKAGE.Application")

    // Ktor configuration and composition root, which wires the slices
    val packagesOutsideSlices = setOf(CONFIG_PACKAGE)

    // The Ktor configuration installs the routing plugin and the health route
    val packagesWithRoutingOutsideApi = setOf(CONFIG_PACKAGE)

    // The Ktor configuration opens the connection pool and runs the migrations
    val packagesWithDatabaseOutsideInfrastructure = setOf(CONFIG_PACKAGE)

    // Session cookie of the Sessions plugin, not an HTTP body
    val serializableClassesOutsideApi = setOf("$CONFIG_PACKAGE.MySession")
}
