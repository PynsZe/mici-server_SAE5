package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.verify.assertFalse
import org.junit.jupiter.api.Test

class SecurityRulesTest {

    @Test
    fun `production code uses no predictable random`() {
        productionScope.files
            .assertFalse(
                additionalMessage = ruleMessage(
                    number = "31",
                    rule = "the production code uses neither java.util.Random nor kotlin.random.Random",
                    fix = "use java.security.SecureRandom: the other two are predictable, never safe for a key, " +
                        "a passphrase, a token or an identifier",
                ),
            ) { file ->
                file.imports.any { it.name in PREDICTABLE_RANDOMS } ||
                    PREDICTABLE_RANDOM_CALL.containsMatchIn(file.text)
            }
    }

    @Test
    fun `production code runs no raw SQL`() {
        productionScope.files
            .assertFalse(
                additionalMessage = ruleMessage(
                    number = "32",
                    rule = "the production code never calls Exposed exec, which runs a SQL string",
                    fix = "write the query with the Exposed DSL, which passes the values as parameters",
                ),
            ) { file -> EXPOSED_EXEC_CALL.containsMatchIn(file.text) }
    }

    private companion object {
        val PREDICTABLE_RANDOMS = setOf("java.util.Random", "kotlin.random.Random", "kotlin.random.*")
        val PREDICTABLE_RANDOM_CALL = Regex("""\b(java\.util|kotlin\.random)\.Random\b""")

        // exec( or exec { of a transaction, not execute( of JDBC
        val EXPOSED_EXEC_CALL = Regex("""\bexec\s*[({]""")
    }
}
