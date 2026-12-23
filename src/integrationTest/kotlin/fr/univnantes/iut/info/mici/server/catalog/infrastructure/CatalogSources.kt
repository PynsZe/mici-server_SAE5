package fr.univnantes.iut.info.mici.server.catalog.infrastructure

import fr.univnantes.iut.info.mici.server.catalog.domain.AtcCode
import fr.univnantes.iut.info.mici.server.catalog.domain.AuthorizationStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.Cip13
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.PresentationMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.ProductMarketingStatus
import fr.univnantes.iut.info.mici.server.catalog.domain.SubstanceNature
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import java.nio.file.Path
import java.time.LocalDate

// Sources built in memory for the import tests: fictional medicines, valid by default.

// Sample BDPM files of the unit tests; Gradle runs the tests from the folder of the project
internal val SAMPLE_FILES: Path = Path.of("src/test/resources/bdpm")

internal class InMemoryCatalogueSource(
    private val products: List<SourceProduct> = emptyList(),
    private val presentations: List<SourcePresentation> = emptyList(),
    private val compositions: List<SourceComposition> = emptyList(),
    private val genericGroupMembers: List<SourceGenericGroupMember> = emptyList(),
    private val productAtcCodes: List<SourceProductAtc> = emptyList(),
    private val dispensingConditions: List<SourceDispensingCondition> = emptyList(),
) : CatalogueSource {
    override val name = "test"

    override fun updatedOn(): LocalDate? = null

    override fun products() = products.asSequence()

    override fun presentations() = presentations.asSequence()

    override fun compositions() = compositions.asSequence()

    override fun genericGroupMembers() = genericGroupMembers.asSequence()

    override fun fingerprint() = SourceFingerprint("0".repeat(64))

    override fun productAtcCodes() = productAtcCodes.asSequence()

    override fun dispensingConditions() = dispensingConditions.asSequence()
}

// A source dated by the BDPM
internal class DatedCatalogueSource(source: CatalogueSource, private val updatedOn: LocalDate) :
    CatalogueSource by source {
    override fun updatedOn() = updatedOn
}

// A source with its own fingerprint
internal class FingerprintedCatalogueSource(source: CatalogueSource, private val fingerprint: SourceFingerprint) :
    CatalogueSource by source {
    override fun fingerprint() = fingerprint
}

// A source whose last file is cut: reading it fails once the other files are stored
internal class CutCatalogueSource(source: CatalogueSource) : CatalogueSource by source {
    override fun dispensingConditions(): Sequence<SourceDispensingCondition> = sequence { error("the file is cut") }
}

internal fun product(cisCode: String, name: String = "MÉDICAMENT $cisCode, comprimé") = SourceProduct(
    cisCode = CisCode(cisCode),
    name = name,
    pharmaceuticalForm = "comprimé",
    administrationRoutes = listOf("orale"),
    authorizationStatus = AuthorizationStatus.ACTIVE,
    marketingStatus = ProductMarketingStatus.MARKETED,
    authorizationDate = LocalDate.of(2003, 9, 8),
)

internal fun presentation(cisCode: String, cip13: String) = SourcePresentation(
    cisCode = CisCode(cisCode),
    cip13 = Cip13(cip13),
    cip7 = cip13.substring(startIndex = 6),
    label = "plaquette de 30 comprimés",
    marketingStatus = PresentationMarketingStatus.DECLARED,
    reimbursementRatePercent = 65,
    priceEur = "1466.29".toBigDecimal(),
    priceWithFeesEur = "1467.31".toBigDecimal(),
    dispensingFeeEur = "1.02".toBigDecimal(),
)

internal fun composition(cisCode: String, substanceCode: String = "01", substanceName: String = "PARACÉTAMOL") =
    SourceComposition(
        cisCode = CisCode(cisCode),
        pharmaceuticalElement = "comprimé",
        substanceCode = substanceCode,
        substanceName = substanceName,
        dosage = "500 mg",
        dosageReference = "un comprimé",
        nature = SubstanceNature.ACTIVE_SUBSTANCE,
        linkNumber = 1,
    )

internal fun groupMember(groupCode: String, cisCode: String, genericType: Int = 1) = SourceGenericGroupMember(
    groupCode = groupCode,
    groupLabel = "GROUPE $groupCode",
    cisCode = CisCode(cisCode),
    genericType = genericType,
    sortOrder = 1,
)

internal fun productAtc(cisCode: String, atcCode: String) =
    SourceProductAtc(cisCode = CisCode(cisCode), atcCode = AtcCode(atcCode))

internal fun dispensingCondition(cisCode: String, label: String) =
    SourceDispensingCondition(cisCode = CisCode(cisCode), label = label)
