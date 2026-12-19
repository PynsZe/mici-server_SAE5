package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

// Columns of each BDPM file, in the order of the file (description of the files on the BDPM site). The import checks
// that a line has exactly as many fields as its enum has entries, so a change of format fails instead of shifting.

/** Columns of CIS_bdpm.txt: one medicinal product per line. */
internal enum class ProductColumn {
    CIS_CODE,
    NAME,
    PHARMACEUTICAL_FORM,
    ADMINISTRATION_ROUTES,
    AUTHORIZATION_STATUS,
    AUTHORIZATION_PROCEDURE,
    MARKETING_STATUS,
    AUTHORIZATION_DATE,
    BDM_STATUS,
    EUROPEAN_AUTHORIZATION_NUMBER,
    HOLDERS,
    REINFORCED_MONITORING,
}

/** Columns of CIS_CIP_bdpm.txt: one presentation per line. */
internal enum class PresentationColumn {
    CIS_CODE,
    CIP7,
    LABEL,
    ADMINISTRATIVE_STATUS,
    MARKETING_STATUS,
    MARKETING_DECLARATION_DATE,
    CIP13,
    COMMUNITY_APPROVAL,
    REIMBURSEMENT_RATE,
    PRICE,
    PRICE_WITH_FEES,
    DISPENSING_FEE,
    REIMBURSEMENT_INDICATIONS,
}

/** Columns of CIS_COMPO_bdpm.txt: one substance of one medicinal product per line. */
internal enum class CompositionColumn {
    CIS_CODE,
    PHARMACEUTICAL_ELEMENT,
    SUBSTANCE_CODE,
    SUBSTANCE_NAME,
    DOSAGE,
    DOSAGE_REFERENCE,
    NATURE,
    LINK_NUMBER,
}

/** Columns of CIS_GENER_bdpm.txt: one medicinal product of one generic group per line. */
internal enum class GenericGroupColumn {
    GROUP_CODE,
    GROUP_LABEL,
    CIS_CODE,
    GENERIC_TYPE,
    SORT_ORDER,
}

/** Columns of CIS_MITM.txt: one medicinal product of major therapeutic interest per line, with its ATC code. */
internal enum class ProductAtcColumn {
    CIS_CODE,
    ATC_CODE,
    NAME,
    HOLDER,
    OPERATOR,
    DATE,
    BDPM_LINK,
}

/** Columns of CIS_CPD_bdpm.txt: one condition of prescription or dispensing of a medicinal product per line. */
internal enum class DispensingConditionColumn {
    CIS_CODE,
    LABEL,
}

/** Field of [column] in a line already split by [readBdpmFile], read by column name rather than by index. */
internal operator fun <C : Enum<C>> List<String>.get(column: C): String = this[column.ordinal]
