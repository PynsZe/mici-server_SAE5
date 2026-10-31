package fr.univnantes.iut.info.mici.server.architecture

import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.jupiter.api.Test

class SliceRulesTest {

    @Test
    fun `every file is in a layer of a slice or of shared, except the entry point and the Ktor configuration`() {
        productionScope.files
            .filterNot { "${it.packageName}.${it.name}" in Allowlist.filesOutsideSlices }
            .filterNot { file -> file.packageName.isInAnyPackage(Allowlist.packagesOutsideSlices) }
            .assertTrue(
                additionalMessage = ruleMessage(
                    number = "1",
                    rule = "every file is in $ROOT_PACKAGE.<slice or $SHARED>.<layer>, the layers being $LAYERS",
                    fix = "move the file to the layer of its slice, or to $SHARED if several slices use it",
                ),
            ) { layerOf(it.packageName) != null }
    }

    @Test
    fun `a slice imports nothing from another slice but its domain`() {
        productionScope.files
            .filter { sliceOf(it.packageName) != null }
            .assertFalse(
                additionalMessage = ruleMessage(
                    number = "2",
                    rule = "a slice only imports the $DOMAIN package of another slice",
                    fix = "depend on the domain of the other slice, or move what both slices need to $SHARED",
                ),
            ) { file ->
                file.imports.any { import ->
                    val slice = sliceOf(import.packageName)
                    slice != null && slice != sliceOf(file.packageName) && layerOf(import.packageName) != DOMAIN
                }
            }
    }

    @Test
    fun `shared imports no slice`() {
        productionScope.files
            .filter { topPackageOf(it.packageName) == SHARED }
            .assertFalse(
                additionalMessage = ruleMessage(
                    number = "3",
                    rule = "$SHARED imports no slice",
                    fix = "move the code that needs the slice into that slice",
                ),
            ) { file -> file.imports.any { sliceOf(it.packageName) != null } }
    }

    @Test
    fun `no slice and no shared file imports the Ktor configuration`() {
        productionScope.files
            .filter { topPackageOf(it.packageName) != null }
            .assertFalse(
                additionalMessage = ruleMessage(
                    number = "16",
                    rule = "$CONFIG_PACKAGE is the composition root: it depends on the slices and $SHARED, " +
                        "nothing depends on it",
                    fix = "move what the slice needs into the slice or into $SHARED, then use it from $CONFIG_PACKAGE",
                ),
            ) { file -> file.importsAny(listOf(CONFIG_PACKAGE)) }
    }
}
