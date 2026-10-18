package fr.univnantes.iut.info.mici.architecture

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
                rule = "$DOMAIN properties are val",
                fix = "use val and return a modified copy (copy() of a data class) instead of changing the object",
            ),
        ) { it.isVal }
    }

    @Test
    fun `domain properties have no mutable type`() {
        domainProperties.assertFalse(
            additionalMessage = ruleMessage(
                rule = "$DOMAIN properties have no mutable type (MutableList, ArrayList, HashMap, arrays...)",
                fix = "use List, Set or Map, built with listOf, setOf or mapOf",
            ),
        ) { property ->
            property.typeName?.let(MUTABLE_TYPE::matches) == true ||
                property.value?.let(MUTABLE_FACTORY::containsMatchIn) == true
        }
    }

    @Test
    fun `classes named Id are value classes`() {
        productionScope.classes(includeNested = true, includeLocal = false)
            .filter { it.name.endsWith("Id") }
            .assertTrue(
                additionalMessage = ruleMessage(
                    rule = "a class named XxxId is a value class",
                    fix = "declare it as @JvmInline value class XxxId(val value: ...)",
                ),
            ) { it.hasValueModifier }
    }

    @Test
    fun `domain id properties are not of a raw type`() {
        domainProperties
            .filter { it.name == "id" || it.name.endsWith("Id") }
            .assertFalse(
                additionalMessage = ruleMessage(
                    rule = "an id of the $DOMAIN is not a String, Int, Long or UUID",
                    fix = "wrap it in a value class XxxId, so that two kinds of ids cannot be mixed up",
                ),
            ) { it.typeName in RAW_ID_TYPES }
    }

    @Test
    fun `repository interfaces are in the domain`() {
        productionScope.interfaces(includeNested = true)
            .filter { it.name.endsWith(REPOSITORY) }
            .assertTrue(
                additionalMessage = ruleMessage(
                    rule = "a XxxRepository interface is in $DOMAIN",
                    fix = "move the interface to the $DOMAIN package of its slice",
                ),
            ) { it.layer == DOMAIN }
    }

    @Test
    fun `repository implementations are in infrastructure`() {
        productionScope.classes(includeNested = true, includeLocal = false)
            .filter { repository ->
                repository.name.endsWith(REPOSITORY) || repository.parents().any { it.name.endsWith(REPOSITORY) }
            }
            .assertTrue(
                additionalMessage = ruleMessage(
                    rule = "a class named XxxRepository or implementing one is in $INFRASTRUCTURE",
                    fix = "move the class to the $INFRASTRUCTURE package of its slice",
                ),
            ) { it.layer == INFRASTRUCTURE }
    }

    @Test
    fun `every domain class has a test class`() {
        val testClasses = Konsist.scopeFromSourceSet("test").classes().mapNotNull { it.fullyQualifiedName }.toSet()
        productionScope.classes(includeNested = false, includeLocal = false)
            .filter { it.layer == DOMAIN }
            .filterNot { it.hasAbstractModifier || it.hasSealedModifier }
            .assertTrue(
                additionalMessage = ruleMessage(
                    rule = "every class of the $DOMAIN has a XxxTest class in the same package of src/test",
                    fix = "add the test class in src/test/kotlin, in the same package as the class",
                ),
            ) { it.fullyQualifiedName?.plus("Test") in testClasses }
    }

    private companion object {
        const val REPOSITORY = "Repository"
        val MUTABLE_TYPE = Regex("""Mutable\w*|ArrayList|HashMap|HashSet|LinkedHashMap|LinkedHashSet|Array|\w+Array""")
        val MUTABLE_FACTORY = Regex(
            """\b(mutable\w*Of|arrayListOf|hashMapOf|hashSetOf|linkedMapOf|linkedSetOf|arrayOf|\w+ArrayOf)\s*[(<]|""" +
                """\b(ArrayList|HashMap|HashSet|LinkedHashMap|LinkedHashSet)\s*[(<]""",
        )
        val RAW_ID_TYPES = setOf("String", "Int", "Long", "UUID", "Uuid")
    }
}
