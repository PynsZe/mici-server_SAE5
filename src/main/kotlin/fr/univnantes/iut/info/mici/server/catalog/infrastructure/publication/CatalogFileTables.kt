package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

import fr.univnantes.iut.info.mici.server.catalog.infrastructure.AtcClassTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.GenericGroupMemberTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.GenericGroupTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.MedicinalProductTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ProductAtcTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ProductDispensingTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ProductPresentationTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.ProductSubstanceTable
import fr.univnantes.iut.info.mici.server.catalog.infrastructure.SubstanceTable
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll

// SQLite has no boolean: 1 or 0
private fun Boolean.toSqlite() = if (this) 1 else 0

// docs/api-catalog.md, « Fichiers publiés »: only the columns the app uses, without index (built by the phone)
internal val CATALOG_TABLES = listOf(
    PublishedTable(
        name = "medicinal_product",

        definition = "medicinal_product(cis_code TEXT PRIMARY KEY, name TEXT NOT NULL, pharmaceutical_form TEXT, " +
            "administration_routes TEXT, authorization_status TEXT NOT NULL, marketing_status TEXT NOT NULL, " +
            "withdrawn_at TEXT, hospital_only INTEGER, prescription_only INTEGER) WITHOUT ROWID",
    ) {
        // Withdrawn products are published too, for the « médicament retiré » alert. Without dispensing condition,
        // hospital_only and prescription_only are null: the sheet shows nothing.
        MedicinalProductTable
            .join(
                otherTable = ProductDispensingTable,
                joinType = JoinType.LEFT,
                onColumn = MedicinalProductTable.id,
                otherColumn = ProductDispensingTable.productId,
            ).selectAll()
            .orderBy(MedicinalProductTable.cisCode)
            .map { row ->
                listOf(
                    row[MedicinalProductTable.cisCode],
                    row[MedicinalProductTable.name],
                    row[MedicinalProductTable.pharmaceuticalForm],
                    row[MedicinalProductTable.administrationRoutes].takeIf { it.isNotEmpty() }?.joinToString(";"),
                    row[MedicinalProductTable.authorizationStatus],
                    row[MedicinalProductTable.marketingStatus],
                    row[MedicinalProductTable.withdrawnAt]?.toInstant()?.toString(),
                    row.getOrNull(ProductDispensingTable.hospitalOnly)?.toSqlite(),
                    row.getOrNull(ProductDispensingTable.prescriptionOnly)?.toSqlite(),
                )
            }
    },
    PublishedTable(
        name = "product_presentation",

        definition = "product_presentation(cip13 TEXT PRIMARY KEY, cis_code TEXT NOT NULL, label TEXT NOT NULL, " +
            "marketing_status TEXT NOT NULL, reimbursement_rate_percent INTEGER, price_with_fees_eur REAL) " +
            "WITHOUT ROWID",
    ) {
        // Withdrawn presentations are not published
        ProductPresentationTable
            .join(
                otherTable = MedicinalProductTable,
                joinType = JoinType.INNER,
                onColumn = ProductPresentationTable.productId,
                otherColumn = MedicinalProductTable.id,
            ).selectAll()
            .where { ProductPresentationTable.withdrawnAt.isNull() }
            .orderBy(ProductPresentationTable.cip13)
            .map { row ->
                listOf(
                    row[ProductPresentationTable.cip13],
                    row[MedicinalProductTable.cisCode],
                    row[ProductPresentationTable.label],
                    row[ProductPresentationTable.marketingStatus],
                    row[ProductPresentationTable.reimbursementRatePercent]?.toInt(),
                    row[ProductPresentationTable.priceWithFeesEur]?.toDouble(),
                )
            }
    },
    PublishedTable(
        name = "substance",
        definition = "substance(substance_code TEXT PRIMARY KEY, name TEXT NOT NULL) WITHOUT ROWID",
    ) {
        SubstanceTable
            .selectAll()
            .orderBy(SubstanceTable.substanceCode)
            .map { row -> listOf(row[SubstanceTable.substanceCode], row[SubstanceTable.name]) }
    },
    PublishedTable(
        name = "product_substance",

        definition = "product_substance(cis_code TEXT NOT NULL, substance_code TEXT NOT NULL, nature TEXT NOT NULL, " +
            "PRIMARY KEY (cis_code, substance_code, nature)) WITHOUT ROWID",
    ) {
        // Lines that differ only by the columns left out (element, dosage, link number) become one
        ProductSubstanceTable
            .join(
                otherTable = MedicinalProductTable,
                joinType = JoinType.INNER,
                onColumn = ProductSubstanceTable.productId,
                otherColumn = MedicinalProductTable.id,
            ).join(
                otherTable = SubstanceTable,
                joinType = JoinType.INNER,
                onColumn = ProductSubstanceTable.substanceId,
                otherColumn = SubstanceTable.id,
            ).select(MedicinalProductTable.cisCode, SubstanceTable.substanceCode, ProductSubstanceTable.nature)
            .withDistinct()
            .orderBy(
                MedicinalProductTable.cisCode to SortOrder.ASC,
                SubstanceTable.substanceCode to SortOrder.ASC,
                ProductSubstanceTable.nature to SortOrder.ASC,
            ).map { row ->
                listOf(
                    row[MedicinalProductTable.cisCode],
                    row[SubstanceTable.substanceCode],
                    row[ProductSubstanceTable.nature],
                )
            }
    },
    PublishedTable(
        name = "generic_group_member",
        definition = "generic_group_member(group_code TEXT NOT NULL, cis_code TEXT NOT NULL, " +
            "generic_type INTEGER NOT NULL, PRIMARY KEY (group_code, cis_code)) WITHOUT ROWID",
    ) {
        GenericGroupMemberTable
            .join(
                otherTable = GenericGroupTable,
                joinType = JoinType.INNER,
                onColumn = GenericGroupMemberTable.groupId,
                otherColumn = GenericGroupTable.id,
            ).join(
                otherTable = MedicinalProductTable,
                joinType = JoinType.INNER,
                onColumn = GenericGroupMemberTable.productId,
                otherColumn = MedicinalProductTable.id,
            ).selectAll()
            .orderBy(GenericGroupTable.groupCode to SortOrder.ASC, MedicinalProductTable.cisCode to SortOrder.ASC)
            .map { row ->
                listOf(
                    row[GenericGroupTable.groupCode],
                    row[MedicinalProductTable.cisCode],
                    row[GenericGroupMemberTable.genericType].toInt(),
                )
            }
    },
    PublishedTable(
        name = "product_atc",
        definition = "product_atc(cis_code TEXT PRIMARY KEY, atc_code TEXT NOT NULL) WITHOUT ROWID",
    ) {
        ProductAtcTable
            .join(
                otherTable = MedicinalProductTable,
                joinType = JoinType.INNER,
                onColumn = ProductAtcTable.productId,
                otherColumn = MedicinalProductTable.id,
            ).selectAll()
            .orderBy(MedicinalProductTable.cisCode)
            .map { row -> listOf(row[MedicinalProductTable.cisCode], row[ProductAtcTable.atcCode]) }
    },
    PublishedTable(
        name = "atc_class",
        definition = "atc_class(atc_prefix TEXT PRIMARY KEY, label TEXT NOT NULL, is_biotherapy INTEGER NOT NULL) " +
            "WITHOUT ROWID",
    ) {
        AtcClassTable
            .selectAll()
            .orderBy(AtcClassTable.atcPrefix)
            .map { row ->
                listOf(row[AtcClassTable.atcPrefix], row[AtcClassTable.label], row[AtcClassTable.biotherapy].toSqlite())
            }
    },
)
