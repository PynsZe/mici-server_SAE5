# MICI Server

Serveur du projet MICI (SAE5, Équipe 2 TD1), une application Android de suivi de traitement.

Le serveur fournit le catalogue des médicaments à l'application. Les données personnelles des patients restent sur le téléphone : le serveur n'en stocke pas.

## Prérequis

- JDK 21
- Docker avec Compose v2 (commande `docker compose`, pas `docker-compose`)

## Installation

À faire une seule fois après avoir cloné le dépôt :

```bash
# Hook qui vérifie le format des commits
git config core.hooksPath .githooks

# Variables d'environnement (à adapter si besoin)
cp .env.example .env
```

## Lancer le serveur

```bash
./scripts/runServer.sh
```

Le script charge le fichier `.env`, démarre PostgreSQL avec Docker, puis lance le serveur.

Pour vérifier qu'il tourne :

```bash
curl http://localhost:8080/_health
```

Si tout va bien, les logs affichent :

```
[main] INFO  Application - Application started in 0.303 seconds.
[main] INFO  Application - Responding at http://0.0.0.0:8080
```

Pour arrêter la base : `docker compose down`.

## Commandes Gradle

| Commande | Effet |
|---|---|
| `./gradlew build` | Compile le projet et lance les tests |
| `./gradlew test` | Lance uniquement les tests |
| `./gradlew run` | Lance le serveur (la base doit déjà tourner) |
| `./gradlew pitest` | Tests de mutation (rapport dans `build/reports/pitest/index.html`) |

## Variables d'environnement

Définies dans `.env` (modèle : `.env.example`). Le fichier `.env` n'est jamais commité.

| Variable | Rôle |
|---|---|
| `HOST` / `PORT` | Adresse et port du serveur |
| `DB_NAME` | Nom de la base PostgreSQL |
| `DB_USER` / `DB_PASSWORD` | Identifiants de la base |
| `DB_URL` | Adresse JDBC de la base |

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
| [Call Logging](https://ktor.io/docs/server-call-logging.html) | Écrit chaque requête reçue dans les logs |
| [Call ID](https://ktor.io/docs/server-call-id.html) | Donne un identifiant à chaque requête pour la retrouver dans les logs |
| [Status Pages](https://ktor.io/docs/server-status-pages.html) | Gère les erreurs (404, 500...) et les réponses associées |
| [Request Validation](https://ktor.io/docs/server-request-validation.html) | Vérifie les données reçues avant de les traiter |
| [Authentication](https://ktor.io/docs/server-auth.html) | Point d'entrée pour l'authentification |
| [Authentication OAuth](https://ktor.io/docs/server-oauth.html) | Connexion via un fournisseur externe (Google) |
| [Sessions](https://ktor.io/docs/server-sessions.html) | Garde des informations entre deux requêtes (cookie) |
| [CORS](https://ktor.io/docs/server-cors.html) | Autorise un navigateur web à appeler le serveur depuis un autre domaine |

## Organisation du code

```
src/main/kotlin/fr/univnantes/iut/info/mici/
├── plugins/          configuration de Ktor (un fichier par plugin)
├── auth/             sessions
└── catalog/          catalogue des médicaments
    ├── Drug.kt           modèle d'un médicament
    ├── CatalogRoutes.kt  routes HTTP du catalogue
    ├── persistance/      accès à la base (repository, service)
    └── ingest/           import des données publiques
```

## Contribuer

Les règles de l'équipe (tickets, branches, commits, MR) sont dans le [guide de contribution](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/gitlab-profile/-/blob/main/CONTRIBUTING.md).
