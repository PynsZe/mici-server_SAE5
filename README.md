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
docker compose up -d      # démarre PostgreSQL (voir docs/database.md)
./gradlew run             # lance le serveur ; il lit .env tout seul
```

Sans fichier `.env`, `docker compose` ne peut pas créer la base, et le serveur refuse de démarrer (`Required environment variable "HOST" not found`).

Les hooks Git s'installent seuls au premier lancement de Gradle (voir [Qualité du code](docs/code-quality.md#qualité-du-code)).

## Lancer le serveur

```bash
./scripts/runServer.sh
```

Le script démarre PostgreSQL avec Docker, attend qu'il soit prêt, puis lance le serveur. Si la base tourne déjà, `./gradlew run` suffit : il lit `.env` tout seul. Sans base joignable, le serveur refuse de démarrer (voir [Base de données](docs/database.md#base-de-données)).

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
| `./gradlew integrationTest` | Tests d'intégration, sur la base `postgres-test` (voir [Lancer les tests d'intégration](docs/testing.md#lancer-les-tests-dintégration)) |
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
