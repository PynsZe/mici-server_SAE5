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
| `./gradlew test` | Lance les tests, puis le rapport de couverture (`build/reports/jacoco/test/html/index.html`) |
| `./gradlew run` | Lance le serveur (la base doit déjà tourner) |
| `./gradlew pitest` | Tests de mutation (rapport dans `build/reports/pitest/index.html`) |
| `./gradlew buildFatJar` | Construit le jar autonome, avec toutes ses dépendances (`build/libs/mici-server-all.jar`) |

## Intégration continue

Le pipeline GitLab (`.gitlab-ci.yml`) tourne sur chaque merge request, ainsi que sur `dev` et `main` après un merge. Une merge request ne peut être fusionnée que si son pipeline réussit.

| Étape | Job | Ce qu'il vérifie |
|---|---|---|
| `check` | `commit-lint` | Le format des messages de commit (job partagé, défini dans `ci/commit-lint.yml` de gitlab-profile) |
| `build` | `build` | Le projet et les tests compilent |
| `test` | `test` | Les tests JUnit passent ; mesure aussi la couverture de code (JaCoCo) |
| `test` | `mutation` | La qualité des tests, avec les tests de mutation (PIT) |

Les jobs Gradle ne tournent pas quand une merge request ne modifie que la documentation. Pour obtenir les mêmes résultats en local, voir les commandes Gradle ci-dessus.

Sur une merge request vers `main`, le job `main-source-check` vérifie le nom exact de la branche source : `release-X.Y.Z` (ex : `release-0.2.0`) ou `hotfix-<n° ticket>-<nom>` en minuscules (ex : `hotfix-25-crash-notif`). Toute autre branche est refusée avant le merge : c'est de ce nom que GitVersion tire la version publiée.

### Lire les résultats dans une merge request

- **Tests** : la synthèse indique les tests en échec, et ceux dont le résultat a changé par rapport à `dev`.
- **Couverture** : le pourcentage de lignes couvertes par les tests est affiché sous le pipeline.
- **Rapport PIT** : le lien « Rapport PIT », dans les artefacts exposés, ouvre le rapport des mutations.

## Versions et releases

La version n'est pas écrite dans le code : [GitVersion](https://gitversion.net/) la calcule à partir des branches et des tags (configuration : `GitVersion.yml`). En local, Gradle utilise la version par défaut de `gradle.properties` (`0.0.0-SNAPSHOT`).

| Branche | Version calculée (exemple) |
|---|---|
| `dev` | `0.2.0-alpha.3` |
| `feature-12-drugs` | `0.2.0-12-drugs.1` |
| `release-0.2.0` | `0.2.0-beta.1` |
| `hotfix-25-crash-notif` | `0.1.1-beta.1` |
| `main` après le merge d'une release ou d'un hotfix | `0.2.0` |

Chaque merge dans `main` publie une release, sans rien faire à la main :

| Étape | Job | Ce qu'il fait |
|---|---|---|
| `check` | `version` | Calcule la version avec GitVersion. Échoue si elle est déjà publiée (tag existant) |
| `build` | `release-notes` | Écrit les notes de version avec [git-cliff](https://git-cliff.org/) (`cliff.toml`) : une ligne par merge request depuis la release précédente |
| `release` | `publish` | Publie le jar autonome dans le registre de paquets du projet, une fois les tests passés |
| `release` | `release` | Crée le tag `vX.Y.Z` et la release « MICI Server X.Y.Z (Sprint Y) », avec les notes, le lien vers le jalon et le lien vers le jar |

Le numéro du sprint est le chiffre du milieu de la version : la version `0.2.0` est livrée au sprint 2.

Les jobs de release sont définis dans `ci/release.yml`, réutilisable par `mici_client` ; `.gitlab-ci.yml` fournit le job `publish` et les variables propres au serveur.

Si un job de release échoue, relancer ce job (bouton « Réessayer ») : ceux qui ont réussi ne sont pas refaits. Relancer tout le pipeline sur un commit déjà publié fait échouer le job `version`, sans rien publier une seconde fois.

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

### Qualité

| Outil | Rôle |
|---|---|
| [JUnit 5](https://junit.org/junit5/) | Tests unitaires |
| [JaCoCo](https://www.jacoco.org/jacoco/) | Couverture de code : indique quelles lignes sont exécutées par les tests |
| [PIT](https://pitest.org/) | Tests de mutation : vérifie que les tests détectent vraiment les erreurs |
| GitLab CI | Lance toutes ces vérifications sur chaque merge request |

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