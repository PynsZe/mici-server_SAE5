package fr.univnantes.iut.info.mici.server.plugins

import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Arguments of the import command.
 *
 * @property directory folder that holds the six BDPM files: CIS_bdpm.txt, CIS_CIP_bdpm.txt, CIS_COMPO_bdpm.txt,
 * CIS_GENER_bdpm.txt, CIS_MITM.txt and CIS_CPD_bdpm.txt.
 * @property sourceUpdatedOn date the BDPM was last updated, given on its download page; shown for the licence.
 */
data class CatalogImportArguments(val directory: Path, val sourceUpdatedOn: LocalDate) {
    companion object {
        private const val USAGE = "Usage: importCatalog <folder of the BDPM files> <date of the BDPM, yyyy-MM-dd>"

        /**
         * Reads the arguments of the command line. Throws an IllegalArgumentException that recalls the usage when the
         * folder does not exist or the date is unreadable or in the future.
         *
         * @param args the folder, then the date.
         * @param today date of the day, to refuse a date in the future.
         */
        fun parse(args: List<String>, today: LocalDate = LocalDate.now()): CatalogImportArguments {
            require(args.size == 2) { USAGE }
            val (folder, date) = args
            val directory = Path.of(folder)
            require(Files.isDirectory(directory)) { "No folder $folder. $USAGE" }
            val sourceUpdatedOn = try {
                LocalDate.parse(date)
            } catch (exception: DateTimeParseException) {
                throw IllegalArgumentException("Unreadable date $date. $USAGE", exception)
            }
            require(!sourceUpdatedOn.isAfter(today)) { "The date $date is in the future. $USAGE" }
            return CatalogImportArguments(directory = directory, sourceUpdatedOn = sourceUpdatedOn)
        }
    }
}
