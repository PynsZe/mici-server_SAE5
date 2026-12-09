# MICI Server

Serveur du projet MICI (SAE5, Équipe 2 TD1), une application Android de suivi de traitement.

Le serveur fournit le catalogue des médicaments à l'application. Les données personnelles des patients restent sur le téléphone : le serveur n'en stocke pas.

## Prérequis

- JDK 21, avec `JAVA_HOME` qui pointe vers un JDK (les hooks Git lancent Gradle)
- Docker Desktop (ou Docker Engine) avec Compose v2, **lancé** avant toute commande `docker compose` (commande `docker compose`, pas `docker-compose`)

## Installation

À faire une seule fois après avoir cloné le dépôt, Docker étant lancé :

```bash
cp .env.example .env      # variables d'environnement (à adapter si besoin), lues par docker compose et ./gradlew run
docker compose up -d      # démarre PostgreSQL (voir Base de données)
./gradlew run             # lance le serveur ; il lit .env tout seul
```

Sans fichier `.env`, `docker compose` ne peut pas créer la base, et le serveur refuse de démarrer (`Required environment variable "HOST" not found`).

Les hooks Git s'installent seuls au premier lancement de Gradle (voir [Qualité du code](docs/code-quality.md#qualité-du-code)).

## Lancer le serveur

```bash
./scripts/runServer.sh
```

Le script démarre PostgreSQL avec Docker, attend qu'il soit prêt, puis lance le serveur. Si la base tourne déjà, `./gradlew run` suffit : il lit `.env` tout seul. Sans base joignable, le serveur refuse de démarrer (voir [Base de données](#base-de-données)).

Pour vérifier qu'il tourne :

```bash
curl http://localhost:8080/_health
```

La réponse est `OK` (200) si la base répond, sinon `Database unreachable` (503) en 2 secondes au plus.

Si tout va bien, les logs affichent :

```
[main] INFO  Application - Application started in 0.303 seconds.
[main] INFO  Application - Responding at http://0.0.0.0:8080
```

La documentation de l'API est alors sur `http://localhost:8080/swagger` (voir [Documentation de l'API](#documentation-de-lapi)).

Pour arrêter la base : `docker compose down`.

## Commandes Gradle

| Commande | Effet |
|---|---|
| `./gradlew build` | Compile le projet, lance les tests et la vérification complète du code (`kotlinLint`) |
| `./gradlew test` | Lance les tests, puis le rapport de couverture (`build/reports/jacoco/test/html/index.html`) |
| `./gradlew run` | Lance le serveur avec les variables de `.env` (la base doit déjà tourner) ; documentation de l'API sur `http://localhost:8080/swagger` |
| `./gradlew integrationTest` | Tests d'intégration, sur la base `postgres-test` (voir [Base de données](#base-de-données)) |
| `./gradlew konsistTest` | Vérifie les règles d'architecture (voir [Architecture](docs/architecture.md#architecture)) |
| `./gradlew dokkaGenerate` | Génère la documentation HTML du code, dans `build/dokka/html/index.html` (voir [Documentation du code](docs/code-quality.md#documentation-du-code)) |
| `./gradlew pitest` | Tests de mutation, avec les tests unitaires et d'intégration : demande la base `postgres-test` (voir [Tests de mutation](docs/testing.md#tests-de-mutation)) ; rapport dans `build/reports/pitest/index.html` |
| `./gradlew buildFatJar` | Construit le jar autonome, avec toutes ses dépendances (`build/libs/mici-server-all.jar`) |

## Variables d'environnement

Définies dans `.env` (modèle : `.env.example`). Le fichier `.env` n'est jamais commité.

| Variable | Rôle |
|---|---|
| `HOST` / `PORT` | Adresse et port du serveur |
| `DB_NAME` | Nom de la base PostgreSQL |
| `DB_USER` / `DB_PASSWORD` | Identifiants de la base |
| `DB_URL` | Adresse JDBC de la base |
| `TEST_DB_URL` / `TEST_DB_USER` / `TEST_DB_PASSWORD` | Base des tests d'intégration : à définir seulement en CI ; en local, les valeurs par défaut visent `postgres-test` |
| `API_DOCS_ENABLED` | `false` désactive la page Swagger et la spécification OpenAPI (activées par défaut) |

## Stack technique

### Base

| Outil | Rôle |
|---|---|
| [Kotlin](https://kotlinlang.org/) (JDK 21) | Langage du projet |
| [Gradle](https://gradle.org/) | Compilation, tests et gestion des dépendances |
| [Ktor](https://ktor.io/docs/home.html) | Framework web : reçoit les requêtes HTTP et renvoie du JSON |
| Netty | Moteur HTTP utilisé par Ktor |
| [Logback](https://logback.qos.ch/) | Affichage des logs |

### Base de données

| Outil | Rôle |
|---|---|
| [PostgreSQL](https://www.postgresql.org/) | Base de données |
| [Exposed](https://www.jetbrains.com/exposed/) | Écrire les requêtes SQL en Kotlin |
| [HikariCP](https://github.com/brettwooldridge/HikariCP) | Pool de connexions : garde des connexions ouvertes pour ne pas en recréer à chaque requête |
| [Flyway](https://documentation.red-gate.com/flyway) | Migrations : versionne la structure de la base avec des scripts SQL appliqués automatiquement |
| Docker Compose | Lance PostgreSQL en local avec la même configuration pour tout le monde |

### Plugins Ktor

| Plugin | Rôle |
|---|---|
| [kotlinx.serialization](https://ktor.io/docs/server-serialization.html) | Convertit les objets Kotlin en JSON et inversement |
| [Content Negotiation](https://ktor.io/docs/server-serialization.html) | Choisit automatiquement le format de réponse (JSON) selon la requête |
| [Resources](https://ktor.io/docs/server-resources.html) | Routes typées, vérifiées à la compilation |
| [Call ID](https://ktor.io/docs/server-call-id.html) | Donne un identifiant à chaque requête pour la retrouver dans les logs : l'en-tête `X-Request-Id` du client, sinon un UUID, renvoyé dans l'en-tête de la réponse |
| [Status Pages](https://ktor.io/docs/server-status-pages.html) | Gère les erreurs : 400 avec les raisons d'une requête refusée, 400 sans détail pour une requête mal formée (JSON invalide, paramètre du mauvais type) ; pour toute autre erreur, 500 avec seulement l'identifiant de la requête, l'exception allant dans les logs |
| [Request Validation](https://ktor.io/docs/server-request-validation.html) | Vérifie les données reçues avant de les traiter |
| [OpenAPI](https://ktor.io/docs/openapi-spec-generation.html) | Génère la spécification OpenAPI à partir des routes, à la compilation |
| [Swagger UI](https://ktor.io/docs/server-swagger-ui.html) | Sert la page de documentation de l'API et la spécification |

### Qualité

| Outil | Rôle |
|---|---|
| [JUnit 5](https://junit.org/junit5/) | Tests unitaires |
| [JaCoCo](https://www.jacoco.org/jacoco/) | Couverture de code : indique quelles lignes sont exécutées par les tests |
| [PIT](https://pitest.org/) | Tests de mutation : vérifie que les tests détectent vraiment les erreurs |
| [ktlint](https://pinterest.github.io/ktlint/) | Formatage du code Kotlin |
| [detekt](https://detekt.dev/) | Analyse statique du code Kotlin : bugs potentiels, complexité, style |
| [Konsist](https://docs.konsist.lemonappdev.com/) | Règles d'architecture : tranches, couches, conventions de nommage (voir [Architecture](docs/architecture.md#architecture)) |
| [Dokka](https://kotlinlang.org/docs/dokka-introduction.html) | Documentation HTML générée à partir des KDoc (voir [Documentation du code](docs/code-quality.md#documentation-du-code)) |
| GitLab CI | Lance toutes ces vérifications sur chaque merge request |

## Base de données

Le serveur utilise PostgreSQL 18.6, avec Exposed en JDBC, un pool HikariCP et des migrations Flyway. La connexion et les migrations sont configurées dans `plugins/Database.kt`.

### Lancer la base et le serveur

```bash
docker compose up -d       # PostgreSQL, données conservées entre deux lancements (volume postgres-data)
docker compose ps          # STATUS : healthy
./gradlew run              # lit .env ; ou ./scripts/runServer.sh, qui lance la base et le serveur
```

- Le serveur lit `DB_URL`, `DB_USER` et `DB_PASSWORD` dans l'environnement (voir [Variables d'environnement](#variables-denvironnement)). Aucun identifiant n'est écrit dans le code.
- Au démarrage, il ouvre le pool de connexions et applique les migrations. Si la base est injoignable, il s'arrête avec un message clair : `Cannot reach PostgreSQL at <url> (...). Is it started? docker compose up -d`.
- Pendant le fonctionnement, `/_health` répond `200 OK` si la base répond, et `503` sinon (base éteinte ou figée), en 2 secondes au plus : il ouvre sa propre connexion courte, sans passer par le pool.

**Passage à PostgreSQL 18** : si vous aviez déjà lancé la base en version 16, ses données sont incompatibles. À faire une seule fois, ce qui supprime les données locales :

```bash
docker compose down -v
docker compose up -d
```

**Port 5432 déjà pris** : si PostgreSQL est aussi installé directement sur le PC, il occupe le port 5432. `docker compose up -d` échoue alors (`port is already allocated`), ou le serveur se connecte au mauvais PostgreSQL (`password authentication failed for user "user"`). Pour voir qui tient le port :

```bash
netstat -ano | findstr :5432          # Windows : la dernière colonne est le PID, puis tasklist /FI "PID eq <PID>"
lsof -i :5432                         # Linux, macOS
```

Arrêter ce PostgreSQL local, puis relancer `docker compose up -d` :

```bash
# Windows, PowerShell administrateur (nom du service : Get-Service *postgres*)
Stop-Service postgresql-x64-18
Set-Service postgresql-x64-18 -StartupType Manual    # ne redémarre plus avec Windows
# Linux
sudo systemctl stop postgresql && sudo systemctl disable postgresql
# macOS (Homebrew)
brew services stop postgresql
```

### Ajouter une migration

Les migrations sont des scripts SQL dans `src/main/resources/db/migration`, appliqués au démarrage dans l'ordre de leur numéro. Il n'y en a pas encore : la première vraie table sera `V1`. Tant qu'il n'y en a aucune, Flyway affiche « No migrations found », ce qui est normal.

- Nom : `V<numéro>__<description>.sql`, avec deux tirets bas, par exemple `V1__create_drug.sql`, puis `V2__add_drug_atc_code.sql`.
- Un numéro de plus que la dernière migration de `dev`. Si deux merge requests prennent le même numéro, la seconde renumérote la sienne avant le merge.

**Règles, pour des mises à jour sans coupure :**

- **Un fichier mergé n'est jamais modifié.** Flyway garde l'empreinte de chaque migration appliquée et refuse de démarrer si un fichier a changé. Pour corriger, on ajoute une nouvelle migration.
- **On ajoute avant de supprimer.** Pendant une mise à jour, l'ancienne et la nouvelle version du serveur tournent sur la même base. Pour renommer ou supprimer une colonne : une migration ajoute la nouvelle colonne, le code utilise la nouvelle colonne, puis une migration d'une version suivante supprime l'ancienne.
- **Flyway ne peut jamais effacer la base** : `cleanDisabled(true)` dans `plugins/Database.kt`. Seuls les tests d'intégration effacent leur propre base.

### Accéder aux données

- L'interface `XxxRepository` est dans `domain`. Son implémentation Exposed (DSL : `selectAll`, `insert`...) et la table sont dans le package `infrastructure` de la tranche (voir [Ajouter une tranche](docs/architecture.md#ajouter-une-tranche)).
- Le repository reçoit `database.exposed`, le `Database` d'Exposed, depuis `plugins/Routing.kt`. Il ne reçoit jamais `AppDatabase`, qui est dans `plugins/` (règle 16).
- Un repository ouvre ses transactions uniquement avec `database.query { ... }` (`shared/infrastructure/Transactions.kt`) : JDBC bloque son thread, et `query` l'exécute hors des threads de Ktor. Il ne faut jamais appeler `transaction { ... }` directement.
- Deux règles d'architecture le vérifient (règles 17 et 18, voir [Règles vérifiées](docs/architecture.md#règles-vérifiées)).

## Documentation de l'API

La spécification OpenAPI est **générée à partir du code** par le plugin de compilation de Ktor : aucun fichier OpenAPI n'est écrit à la main.

| Adresse (serveur local) | Contenu |
|---|---|
| `http://localhost:8080/swagger` | Page Swagger UI : la liste des routes, leurs formats, et un bouton pour les essayer |
| `http://localhost:8080/swagger/openapi.json` | Spécification OpenAPI 3.1, en JSON |

- La page charge Swagger UI depuis `unpkg.com` : le navigateur qui l'ouvre doit avoir accès à Internet. Le fichier `openapi.json` n'en a pas besoin.
- Le titre de la spécification est le nom du projet (`mici-server`). Sa version est celle de Gradle : `0.0.0-SNAPSHOT` en local et dans les merge requests ; dans le jar publié par une release, la version de cette release.
- La page et le fichier sont activés par défaut. `API_DOCS_ENABLED=false` les désactive : les deux adresses répondent alors 404.
- Les routes techniques (`/_health` et les adresses de la documentation elle-même) n'apparaissent pas dans la spécification. Elles sont listées dans `plugins/ApiDocs.kt` (`TECHNICAL_PATHS`).

### Télécharger la spécification depuis le pipeline

Le job `test` publie `build/openapi/openapi.json` dans ses artefacts, conservés une semaine : sur la page du job, **Browse** puis `build/openapi/openapi.json`, ou **Download** pour l'archive complète.

La dernière spécification de `dev` est toujours à la même adresse:

```
https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/jobs/artifacts/dev/raw/build/openapi/openapi.json?job=test
```

Ce lien suit le dernier pipeline réussi de `dev`. GitLab garde les artefacts de ce pipeline au-delà de la semaine. Si ce pipeline n'a pas lancé le job `test` (merge qui ne modifie que la documentation), le lien répond 404 jusqu'au prochain pipeline de `dev` qui le lance.

### Documenter une route

Le plugin déduit seul du code : la méthode, le chemin, les paramètres de chemin, le corps de la requête (`call.receive<TreatmentRequest>()`), la réponse nominale et son corps (`call.respond(HttpStatusCode.Created, ...)`), et les schémas JSON des classes `@Serializable` `XxxRequest` et `XxxResponse`.

Le reste s'écrit en commentaires `//`, juste au-dessus de la route, dans le package `api` de la tranche. Exemple de `treatment/api/TreatmentRoutes.kt` :

```kotlin
route("/treatments") {
    // Lists the treatments.
    // OperationId: listTreatments
    // Tag: treatments
    get {
        call.respond(listTreatments().map { it.toResponse() })
    }

    // Creates a treatment.
    // OperationId: createTreatment
    // Tag: treatments
    // Response: 400 text/plain The name is blank.
    post {
        val request = call.receive<TreatmentRequest>()
        call.respond(HttpStatusCode.Created, createTreatment(request.name).toResponse())
    }
}
```

| Ligne | Rôle |
|---|---|
| Première ligne | Résumé de la route, une phrase en anglais |
| `OperationId:` | Nom unique de l'opération, celui du cas d'usage (`listTreatments`, `createTreatment`) : c'est le nom de la fonction que générera le code d'appel de mici_client |
| `Tag:` | Nom de la tranche : regroupe ses routes dans la page Swagger |
| `Response:` | Une ligne par code d'erreur : `Response: <code> <type de contenu> <raison>` |

- **Exception à la règle des commentaires** : ces commentaires font plusieurs lignes et décrivent ce que fait la route. C'est permis uniquement pour eux, dans `api/`, car le plugin les lit pour produire la spécification.
- Utiliser `//` : ktlint refuse un commentaire `/** */` à l'intérieur d'une fonction.
- Écrire une ligne `Response:` par code. La forme en liste (`Responses:` puis `- 400 ...`) n'est pas reconnue par le plugin.

Pour vérifier : `./gradlew run`, puis ouvrir `http://localhost:8080/swagger`. Ou lancer `./gradlew test`.

### Ce que vérifient les tests

`ApiDocsTest` vérifie la spécification de toute l'application, sans citer de tranche : une nouvelle tranche est couverte sans test à écrire.

- **Complétude** : il parcourt l'arbre de routage de l'application complète. Chaque route (méthode et chemin), sauf les routes techniques listées dans le test, doit être dans la spécification avec un résumé, un `Tag:` et un `OperationId:`. Sinon, le test échoue et liste les routes à documenter :

  ```
  Routes not documented in the OpenAPI specification:
    DELETE /treatments/{id}: missing summary, Tag, OperationId
    GET /treatments/count: missing Tag, OperationId
  ```

- **Contenu** : chaque opération annonce au moins une réponse de succès (2xx) ; chaque corps JSON, de requête ou de réponse, a un schéma non vide (un objet avec ses propriétés, une liste de tels objets, ou un type simple) ; chaque erreur 4xx documentée a une description. Sinon, le test liste les opérations fautives :

  ```
  Incomplete operations in the OpenAPI specification:
    POST /treatments: response 400: no description
    GET /treatments: response 200: empty JSON schema
  ```

- Il vérifie aussi que les routes techniques sont absentes de la spécification, que `API_DOCS_ENABLED=false` donne 404, et il écrit `build/openapi/openapi.json` pour la CI.

## Contribuer

Les règles de l'équipe (tickets, branches, commits, MR) sont dans le [guide de contribution](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/gitlab-profile/-/blob/main/CONTRIBUTING.md).
