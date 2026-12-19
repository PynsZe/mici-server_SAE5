package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

import fr.univnantes.iut.info.mici.server.catalog.domain.AtcCode
import fr.univnantes.iut.info.mici.server.catalog.domain.Cip13
import fr.univnantes.iut.info.mici.server.catalog.domain.CisCode
import fr.univnantes.iut.info.mici.server.catalog.domain.source.CatalogueSource
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceComposition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceDispensingCondition
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceFingerprint
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceGenericGroupMember
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourcePresentation
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProduct
import fr.univnantes.iut.info.mici.server.catalog.domain.source.SourceProductAtc
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.date
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.integer
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.optional
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.optionalInteger
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.price
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.rate
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm.BdpmFormats.routes
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.LocalDate
import java.util.HexFormat

/**
 * Catalog read from the files of the BDPM (base de données publique des médicaments), downloaded beforehand into one
 * directory. Columns used are listed in docs/data-model.md; the others are ignored.
 *
 * @param directory directory that holds CIS_bdpm.txt, CIS_CIP_bdpm.txt, CIS_COMPO_bdpm.txt, CIS_GENER_bdpm.txt,
 * CIS_MITM.txt and CIS_CPD_bdpm.txt.
 * @param updatedOn date of the files, shown on the BDPM site: the files themselves do not contain it.
 */
class BdpmCatalogueSource(private val directory: Path, private val updatedOn: LocalDate?) : CatalogueSource {
    override val name: String = "bdpm"

    override fun updatedOn(): LocalDate? = updatedOn

    override fun products(): Sequence<SourceProduct> = readBdpmFile(
        path = directory.resolve(BdpmFileNames.PRODUCTS),
        columns = ProductColumn.entries,
        mapper = { field ->
            SourceProduct(
                cisCode = CisCode(field[ProductColumn.CIS_CODE]),
                name = field[ProductColumn.NAME],
                pharmaceuticalForm = optional(field[ProductColumn.PHARMACEUTICAL_FORM]),
                administrationRoutes = routes(field[ProductColumn.ADMINISTRATION_ROUTES]),
                authorizationStatus = BdpmLabels.authorizationStatus(field[ProductColumn.AUTHORIZATION_STATUS]),
                marketingStatus = BdpmLabels.productMarketingStatus(field[ProductColumn.MARKETING_STATUS]),
                authorizationDate = date(field[ProductColumn.AUTHORIZATION_DATE]),
            )
        },
    )

    override fun presentations(): Sequence<SourcePresentation> = readBdpmFile(
        path = directory.resolve(BdpmFileNames.PRESENTATIONS),
        columns = PresentationColumn.entries,
        mapper = { field ->
            SourcePresentation(
                cisCode = CisCode(field[PresentationColumn.CIS_CODE]),
                cip13 = Cip13(field[PresentationColumn.CIP13]),
                cip7 = optional(field[PresentationColumn.CIP7]),
                label = field[PresentationColumn.LABEL],
                marketingStatus = BdpmLabels.presentationMarketingStatus(field[PresentationColumn.MARKETING_STATUS]),
                reimbursementRatePercent = rate(field[PresentationColumn.REIMBURSEMENT_RATE]),
                priceEur = price(field[PresentationColumn.PRICE]),
                priceWithFeesEur = price(field[PresentationColumn.PRICE_WITH_FEES]),
                dispensingFeeEur = price(field[PresentationColumn.DISPENSING_FEE]),
            )
        },
    )

    override fun compositions(): Sequence<SourceComposition> = readBdpmFile(
        path = directory.resolve(BdpmFileNames.COMPOSITIONS),
        columns = CompositionColumn.entries,
        mapper = { field ->
            SourceComposition(
                cisCode = CisCode(field[CompositionColumn.CIS_CODE]),
                pharmaceuticalElement = field[CompositionColumn.PHARMACEUTICAL_ELEMENT],
                substanceCode = field[CompositionColumn.SUBSTANCE_CODE],
                substanceName = field[CompositionColumn.SUBSTANCE_NAME],
                dosage = optional(field[CompositionColumn.DOSAGE]),
                dosageReference = optional(field[CompositionColumn.DOSAGE_REFERENCE]),
                nature = BdpmLabels.substanceNature(field[CompositionColumn.NATURE]),
                linkNumber = integer(field[CompositionColumn.LINK_NUMBER]),
            )
        },
    )

    override fun genericGroupMembers(): Sequence<SourceGenericGroupMember> = readBdpmFile(
        path = directory.resolve(BdpmFileNames.GENERIC_GROUPS),
        columns = GenericGroupColumn.entries,
        mapper = { field ->
            SourceGenericGroupMember(
                groupCode = field[GenericGroupColumn.GROUP_CODE],
                groupLabel = field[GenericGroupColumn.GROUP_LABEL],
                cisCode = CisCode(field[GenericGroupColumn.CIS_CODE]),
                genericType = integer(field[GenericGroupColumn.GENERIC_TYPE]),
                sortOrder = optionalInteger(field[GenericGroupColumn.SORT_ORDER]),
            )
        },
    )

    override fun productAtcCodes(): Sequence<SourceProductAtc> = readBdpmFile(
        path = directory.resolve(PRODUCT_ATC_FILE),
        columns = ProductAtcColumn.entries,
        mapper = { field ->
            SourceProductAtc(
                cisCode = CisCode(field[ProductAtcColumn.CIS_CODE]),
                atcCode = AtcCode(field[ProductAtcColumn.ATC_CODE]),
            )
        },
    )

    override fun dispensingConditions(): Sequence<SourceDispensingCondition> = readBdpmFile(
        path = directory.resolve(DISPENSING_CONDITIONS_FILE),
        columns = DispensingConditionColumn.entries,
        mapper = { field ->
            SourceDispensingCondition(
                cisCode = CisCode(field[DispensingConditionColumn.CIS_CODE]),
                label = field[DispensingConditionColumn.LABEL],
            )
        },
    )

    // SHA-256 of the SHA-256 of each file, in a fixed order: a line moved from one file to another changes it too
    override fun fingerprint(): SourceFingerprint {
        val digest = MessageDigest.getInstance(SHA_256)
        BdpmFileNames.ALL.forEach { file ->
            digest.update(
                MessageDigest
                    .getInstance(SHA_256)
                    .digest(Files.readAllBytes(directory.resolve(file))),
            )
        }
        return SourceFingerprint(HexFormat.of().formatHex(digest.digest()))
    }

    private companion object {
        const val PRODUCTS_FILE = "CIS_bdpm.txt"
        const val PRESENTATIONS_FILE = "CIS_CIP_bdpm.txt"
        const val COMPOSITIONS_FILE = "CIS_COMPO_bdpm.txt"
        const val GENERIC_GROUPS_FILE = "CIS_GENER_bdpm.txt"
        const val PRODUCT_ATC_FILE = "CIS_MITM.txt"
        const val DISPENSING_CONDITIONS_FILE = "CIS_CPD_bdpm.txt"
        const val SHA_256 = "SHA-256"
    }
}
