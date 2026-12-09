# Module mici-server

Server of the MICI project, which gives the catalogue of medicines to the app and stores no personal data of the
patients. The code is split into vertical slices, each in four layers: api, application, domain and infrastructure, as
described in the [docs/architecture.md, section Architecture](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/blob/dev/docs/architecture.md#architecture).

# Package fr.univnantes.iut.info.mici.server

Entry point of the server: the Ktor module named in application.yaml, which opens the database and installs the plugins
and the slices.

# Package fr.univnantes.iut.info.mici.server.catalog.infrastructure

Storage of the medicine catalog in PostgreSQL: the Exposed mapping of the tables created by the Flyway migrations. It
never creates or changes the schema.

# Package fr.univnantes.iut.info.mici.server.plugins

Ktor configuration and composition root: the plugins, the database connection and its migrations, and the routing
where the slices are wired. Nothing depends on it.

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
