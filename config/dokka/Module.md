# Module mici-server

Server of the MICI project, which gives the catalogue of medicines to the app and stores no personal data of the
patients. The code is split into vertical slices, each in four layers: api, application, domain and infrastructure, as
described in the [docs/architecture.md, section Architecture](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/docs/architecture.md#architecture).

# Package fr.univnantes.iut.info.mici.server

Entry point of the server: the Ktor module named in application.yaml, which opens the database and installs the plugins
and the slices.

# Package fr.univnantes.iut.info.mici.server.catalog.api

HTTP routes of the catalog, public and without authentication: they only serve the list of the published files. No
route receives a query parameter, a cookie or a body, so the server never learns which medication a phone looks for.

# Package fr.univnantes.iut.info.mici.server.catalog.application

Use cases of the catalog. One imports it from a source: it records the import, stores what the source publishes, then
marks the import as succeeded, or as failed without changing the catalog. One generates the files the phone downloads
after a successful import, unless their content did not change. The last one fetches the source, imports it only when
its fingerprint changed since the last successful import, then generates the files.

# Package fr.univnantes.iut.info.mici.server.catalog.domain

Vocabulary shared by the whole catalog slice, whatever the source: official codes (CIS, CIP13) and normalized
statuses.

# Package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

Imports of the catalog: their identifier, their summary, the check that refuses an empty or truncated source, the
repository that stores an import in one transaction, and what an automatic refresh did.

# Package fr.univnantes.iut.info.mici.server.catalog.domain.publication

Catalog files published for the phone after each import: their names, their versions with size and SHA-256, the
interfaces that build and publish them, and how many versions stay downloadable, so that a phone that just read the
manifest can still download its file.

# Package fr.univnantes.iut.info.mici.server.catalog.domain.source

What a catalog source publishes, line by line, its fingerprint, and the interfaces the import reads and fetches it
through: a new source (Info Médicament) implements them without changing the import.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure

Storage of the medicine catalog in PostgreSQL: the Exposed mapping of the tables created by the Flyway migrations, and
the import that writes a source into them in one transaction. It never creates or changes the schema.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

Catalog source that reads the files of the BDPM: their columns, their encodings (UTF-8 or Windows-1252, depending on
the file), the formats of their values and the translation of their status labels. Also downloads them, with the date
of the last update read on the download page.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure.publication

Catalog files as gzipped SQLite databases: read from the catalog of PostgreSQL with only the columns the app uses,
written with sqlite-jdbc, then moved into CATALOG_FILES_DIR and listed in the table catalog_file.

# Package fr.univnantes.iut.info.mici.server.plugins

Ktor configuration and composition root: the plugins, the database connection and its migrations, the routing where
the slices are wired, the automatic refresh of the catalog and of its files, the generation of the files, and the
command that imports the catalog outside the server. Nothing depends on it.

# Package fr.univnantes.iut.info.mici.server.shared.infrastructure

Technical code shared by every slice: the only way to open a database transaction.
