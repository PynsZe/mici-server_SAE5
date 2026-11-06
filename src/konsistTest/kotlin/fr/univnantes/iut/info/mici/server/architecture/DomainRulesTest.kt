package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoPropertyDeclaration
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test

class DomainRulesTest {

    private val domainProperties
        get() = productionScope.properties(includeNested = true).filter { it.layer == DOMAIN }

    private val KoPropertyDeclaration.typeName: String?
        get() = type?.run { text.substringBefore('<').removeSuffix("?").substringAfterLast('.') }

    @Test
    fun `domain properties are read only`() {
        domainProperties.assertTrue(
            additionalMessage = ruleMessage(
                number = "8",
                rule = "$DOMAIN properties are val",
                fix = "use val and return a modified copy (copy() of a data class) instead of changing the object",
            ),
        ) { it.isVal }
    }

    @Test
    fun `domain properties have no mutable type`() {
        domainProperties.assertFalse(
            additionalMessage = ruleMessage(
                number = "9",
                rule = "$DOMAIN properties have no mutable type (MutableList, ArrayList, HashMap, arrays...)",
                fix = "use List, Set or Map, built with listOf, setOf or mapOf",
            ),
        ) { property ->
            property.typeName?.let(MUTABLE_TYPE::matches) == true ||
                property.value?.let(MUTABLE_FACTORY::containsMatchIn) == true
        }
    }

    @Test
    fun `classes named Id are value classes and domain ids are not of a raw type`() {
        val message = ruleMessage(
            number = "10",
            rule = "a class named XxxId is a value class, and an id of the $DOMAIN is not a String, Int, Long or UUID",
            fix = "declare @JvmInline value class XxxId(val value: ...) and use it for the id, " +
                "so that two kinds of ids cannot be mixed up",
        )
        productionScope
            .classes(includeNested = true, includeLocal = false)
            .filter { it.name.endsWith("Id") }
            .assertTrue(additionalMessage = message) { it.hasValueModifier }
        domainProperties
            .filter { it.name == "id" || it.name.endsWith("Id") }
            .assertFalse(additionalMessage = message) { it.typeName in RAW_ID_TYPES }
    }

    @Test
    fun `repository interfaces are in the domain and their implementations in infrastructure`() {
        val message = ruleMessage(
            number = "11",
            rule = "a XxxRepository interface is in $DOMAIN, a class named XxxRepository or implementing one " +
                "is in $INFRASTRUCTURE",
            fix = "move the interface to the $DOMAIN package of its slice, " +
                "and the class to its $INFRASTRUCTURE package",
        )
        productionScope
            .interfaces(includeNested = true)
            .filter { it.name.endsWith(REPOSITORY) }
            .assertTrue(additionalMessage = message) { it.layer == DOMAIN }
        productionScope
            .classes(includeNested = true, includeLocal = false)
            .filter { repository ->
                repository.name.endsWith(REPOSITORY) || repository.parents().any { it.name.endsWith(REPOSITORY) }
            }.assertTrue(additionalMessage = message) { it.layer == INFRASTRUCTURE }
    }

    @Test
    fun `every domain class has a test class`() {
        val testClasses = Konsist
            .scopeFromSourceSet(TEST_SOURCE_SET)
            .classes()
            .mapNotNull { it.fullyQualifiedName }
            .toSet()
        productionScope
            .classes(includeNested = false, includeLocal = false)
            .filter { it.layer == DOMAIN }
            .filterNot { it.hasAbstractModifier || it.hasSealedModifier }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "12",
                    rule = "every class of the $DOMAIN has a XxxTest class in the same package of src/$TEST_SOURCE_SET",
                    fix = "add the test class in src/$TEST_SOURCE_SET/kotlin, in the same package as the class",
                ),
            ) { it.fullyQualifiedName?.plus("Test") in testClasses }
    }

    private companion object {
        const val TEST_SOURCE_SET = "test"
        val MUTABLE_TYPE = Regex("""Mutable\w*|ArrayList|HashMap|HashSet|LinkedHashMap|LinkedHashSet|Array|\w+Array""")
        val MUTABLE_FACTORY = Regex(
            """\b(mutable\w*Of|arrayListOf|hashMapOf|hashSetOf|linkedMapOf|linkedSetOf|arrayOf|\w+ArrayOf)\s*[(<]|""" +
                """\b(ArrayList|HashMap|HashSet|LinkedHashMap|LinkedHashSet)\s*[(<]""",
        )
        val RAW_ID_TYPES = setOf("String", "Int", "Long", "UUID", "Uuid")
    }
}
