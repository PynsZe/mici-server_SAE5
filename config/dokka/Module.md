# Module mici-server

Server of the MICI project, which gives the catalogue of medicines to the app and stores no personal data of the
patients. The code is split into vertical slices, each in four layers: api, application, domain and infrastructure, as
described in the [docs/architecture.md, section Architecture](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/docs/architecture.md#architecture).

# Package fr.univnantes.iut.info.mici.server

Entry point of the server: the Ktor module named in application.yaml, which opens the database and installs the plugins
and the slices.

# Package fr.univnantes.iut.info.mici.server.catalog.application

Use case that imports the catalog from a source: it records the import, stores what the source publishes, then marks
the import as succeeded, or as failed without changing the catalog.

# Package fr.univnantes.iut.info.mici.server.catalog.domain

Vocabulary shared by the whole catalog slice, whatever the source: official codes (CIS, CIP13) and normalized
statuses.

# Package fr.univnantes.iut.info.mici.server.catalog.domain.ingestion

Imports of the catalog: their identifier, their summary, the check that refuses an empty or truncated source, and the
repository that stores an import in one transaction.

# Package fr.univnantes.iut.info.mici.server.catalog.domain.source

What a catalog source publishes, line by line, and the interface the import reads it through: a new source (Info
Médicament) implements it without changing the import.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure

Storage of the medicine catalog in PostgreSQL: the Exposed mapping of the tables created by the Flyway migrations, and
the import that writes a source into them in one transaction. It never creates or changes the schema.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure.bdpm

Catalog source that reads the files of the BDPM: their columns, their encodings (UTF-8 or Windows-1252, depending on
the file), the formats of their values and the translation of their status labels.

# Package fr.univnantes.iut.info.mici.server.plugins

Ktor configuration and composition root: the plugins, the database connection and its migrations, the routing where
the slices are wired, and the command that imports the catalog outside the server. Nothing depends on it.

# Package fr.univnantes.iut.info.mici.server.shared.infrastructure

Technical code shared by every slice: the only way to open a database transaction.

# Package fr.univnantes.iut.info.mici.server.treatment.api

HTTP face of the demonstration slice: its routes, the JSON of its requests and responses, and the validation of the
requests.

# Package fr.univnantes.iut.info.mici.server.treatment.application

Use cases of the demonstration slice, one class per action.

# Package fr.univnantes.iut.info.mici.server.treatment.domain

Treatments of the demonstration slice, in pure Kotlin. A treatment that exists is always valid.

# Package fr.univnantes.iut.info.mici.server.treatment.infrastructure

Storage of the treatments of the demonstration slice, in memory for now.
