# Stack technique

## Base

| Outil | Rôle |
|---|---|
| [Kotlin](https://kotlinlang.org/) (JDK 21) | Langage du projet |
| [Gradle](https://gradle.org/) | Compilation, tests et gestion des dépendances |
| [Ktor](https://ktor.io/docs/home.html) | Framework web : reçoit les requêtes HTTP et renvoie du JSON |
| Netty | Moteur HTTP utilisé par Ktor |
| [Logback](https://logback.qos.ch/) | Affichage des logs |

## Base de données

| Outil | Rôle |
|---|---|
| [PostgreSQL](https://www.postgresql.org/) | Base de données |
| [Exposed](https://www.jetbrains.com/exposed/) | Écrire les requêtes SQL en Kotlin |
| [HikariCP](https://github.com/brettwooldridge/HikariCP) | Pool de connexions : garde des connexions ouvertes pour ne pas en recréer à chaque requête |
| [Flyway](https://documentation.red-gate.com/flyway) | Migrations : versionne la structure de la base avec des scripts SQL appliqués automatiquement |
| Docker Compose | Lance PostgreSQL en local avec la même configuration pour tout le monde |

## Plugins Ktor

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

## Qualité

| Outil | Rôle |
|---|---|
| [JUnit 5](https://junit.org/junit5/) | Tests unitaires |
| [JaCoCo](https://www.jacoco.org/jacoco/) | Couverture de code : indique quelles lignes sont exécutées par les tests |
| [PIT](https://pitest.org/) | Tests de mutation : vérifie que les tests détectent vraiment les erreurs |
| [ktlint](https://pinterest.github.io/ktlint/) | Formatage du code Kotlin |
| [detekt](https://detekt.dev/) | Analyse statique du code Kotlin : bugs potentiels, complexité, style |
| [Konsist](https://docs.konsist.lemonappdev.com/) | Règles d'architecture : tranches, couches, conventions de nommage (voir [Architecture](architecture.md#architecture)) |
| [Dokka](https://kotlinlang.org/docs/dokka-introduction.html) | Documentation HTML générée à partir des KDoc (voir [Documentation du code](code-quality.md#documentation-du-code)) |
| GitLab CI | Lance toutes ces vérifications sur chaque merge request |
