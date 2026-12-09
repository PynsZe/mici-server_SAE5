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
| `./gradlew konsistTest` | Vérifie les règles d'architecture (voir [Architecture](#architecture)) |
| `./gradlew dokkaGenerate` | Génère la documentation HTML du code, dans `build/dokka/html/index.html` (voir [Documentation du code](docs/code-quality.md#documentation-du-code)) |
| `./gradlew pitest` | Tests de mutation, avec les tests unitaires et d'intégration : demande la base `postgres-test` (voir [Tests de mutation](#tests-de-mutation)) ; rapport dans `build/reports/pitest/index.html` |
| `./gradlew buildFatJar` | Construit le jar autonome, avec toutes ses dépendances (`build/libs/mici-server-all.jar`) |

## Pipeline

Le pipeline GitLab (`.gitlab-ci.yml`) tourne sur chaque merge request, sur `dev` et `main` après un merge, et chaque semaine sur `dev` (pipeline planifié). Une merge request ne peut être fusionnée que si son pipeline réussit.

Les jobs `commit-lint`, `secret-detection` et `lint`, le modèle `.mici-gradle` des jobs Gradle, le modèle `.mici-mutation` du job `mutation` les modèles `.mici-docs` et `.mici-pages` des jobs `docs` et `pages`, et les jobs `dependency-lockfiles`, `dependency-scan` et `dependency-issues` viennent des composants partagés de [mici_ci](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci), inclus en version exacte dans `.gitlab-ci.yml`.

| Étape | Job | Ce qu'il vérifie |
|---|---|---|
| `check` | `commit-lint` | Le format des messages de commit (composant `commit-lint` de mici_ci) |
| `check` | `secret-detection` | Aucun secret ni fichier de clés dans les commits de la merge request (composant `secret-detection` de mici_ci) |
| `check` | `lint` | Le formatage, l'analyse statique et l'architecture du code Kotlin (ktlint, detekt, Konsist), voir [Qualité du code](docs/code-quality.md#qualité-du-code) |
| `check` | `code-quality` | Après `lint`, même en échec : met les problèmes de ktlint et detekt dans le widget « Code Quality » de la merge request ; ne bloque jamais la merge request |
| `check` | `dependency-lockfiles` | Sur `dev`, dans le pipeline planifié et dans les merge requests qui changent un fichier de versions : écrit les versions résolues des dépendances livrées, celles du jar du serveur (`runtimeClasspath`) |
| `check` | `dependency-scan` | Après `dependency-lockfiles` : aucune faille connue dans ces versions (Trivy), voir [Failles des dépendances](#failles-des-dépendances) |
| `check` | `dependency-issues` | Dans le pipeline planifié seulement, quand `dependency-scan` échoue : ouvre ou met à jour un ticket par bibliothèque vulnérable, voir [Failles des dépendances](#failles-des-dépendances) |
| `build` | `build` | Le projet et les tests compilent |
| `build` | `docs` | La documentation HTML du code se génère sans avertissement (Dokka), voir [Documentation du code](docs/code-quality.md#documentation-du-code) |
| `build` | `pages` | Sur `dev` seulement, après `docs` : publie sa documentation sur GitLab Pages, sans relancer Gradle |
| `test` | `test` | Les tests JUnit passent ; mesure aussi la couverture de code (JaCoCo) |
| `test` | `integration-test` | Les tests d'intégration passent, sur un PostgreSQL démarré comme service du job |
| `test` | `mutation` | La qualité des tests, avec les tests de mutation (PIT, composant `mutation` de mici_ci) : échoue sous les seuils, voir [Tests de mutation](#tests-de-mutation) |

- `commit-lint`, `secret-detection`, `lint`, `build` et `docs` démarrent en même temps. `test`, `integration-test` et `mutation` démarrent dès que `build` a réussi, sans attendre `lint` ni `docs`, et réutilisent sa compilation grâce au cache de build Gradle (tâches `FROM-CACHE` dans le log). Si le code ne compile pas, aucun des trois ne tourne.
- Sur `main`, `publish` attend `lint`, `docs`, `test` et `integration-test` : une release ne part jamais avec un contrôle en échec.
- Les jobs Gradle, et `pages`, ne tournent pas quand une merge request ou un merge dans `dev` ne modifie que la documentation. Pour obtenir les mêmes résultats en local, voir les commandes Gradle ci-dessus.
- Dans le pipeline planifié de la semaine, seuls `dependency-lockfiles` et `dependency-scan` tournent, puis `dependency-issues` si le scan échoue.
- Les jobs tournent sur les deux runners du groupe, mathis-server et mathis-loq, sans proxy. Leur cache est local, sans serveur de cache partagé : un cache n'est retrouvé que si le job tombe sur le même runner.
- Sur une merge request vers `main`, le job `main-source-check` vérifie le nom exact de la branche source : `release-X.Y.Z` (ex : `release-0.2.0`) ou `hotfix-<n° ticket>-<nom>` en minuscules (ex : `hotfix-25-crash-notif`). Toute autre branche est refusée avant le merge.

### Failles des dépendances

`dependency-scan` cherche les failles connues des dépendances livrées : celles du jar du serveur (`runtimeClasspath`), publié par `publish`. Les outils de build (ktlint, detekt, Dokka, PIT…) ne sont pas analysés : ils ne sont pas dans le jar.

- **Quand** : à chaque merge dans `dev`, et dans chaque merge request qui change un fichier de versions (`gradle/libs.versions.toml` ou un `*.gradle.kts`), où le job passe en orange s'il trouve une faille de gravité HIGH ou CRITICAL, sans bloquer ni envoyer de courriel ; et chaque semaine dans le pipeline planifié, où il échoue et GitLab envoie un courriel au propriétaire de la planification.
- **Ticket ouvert** : quand le scan planifié échoue, `dependency-issues` ouvre un ticket par bibliothèque vulnérable, « Upgrade <groupe:artefact> to <version corrigée> », avec le tableau de ses failles et le lien du job, le label `dependency-scan`, assigné au propriétaire de la planification. Si le ticket de la même bibliothèque est encore ouvert, il est mis à jour au lieu d'en ouvrir un autre. Il n'est jamais fermé automatiquement : la MR de la montée le ferme avec `Closes #n°`. Le job utilise le jeton de groupe `dependency-bot` (voir [le README de mici_ci](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci#composant-dependency-scan)).
- **Où lire le rapport** : dans le log du job, un résumé, puis chaque faille avec le paquet, la gravité, la version installée et la version corrigée ; le même rapport est dans les artefacts `dependency-scan.txt` et `dependency-scan.json`, gardés 4 semaines.
- **Quoi faire** : monter la dépendance à la version corrigée, dans `gradle/libs.versions.toml`, ou dans `settings.gradle.kts` pour les bibliothèques Ktor (catalogue `ktorLibs`), ou par une contrainte pour une dépendance transitive ; ou écrire dans un ticket pourquoi on la garde. Une bibliothèque commune avec mici_client (Ktor par exemple) monte dans les deux dépôts.
- **Ce qu'il ne voit pas** : Gradle lui-même, qui se vérifie à la main.
- **Gradle lui-même** : pour être prévenu de ses failles, s'abonner aux avis de sécurité de [gradle/gradle](https://github.com/gradle/gradle/security/advisories) sur GitHub (Watch > Custom > Security alerts). Quand un avis touche la version du wrapper (`gradle/wrapper/gradle-wrapper.properties`), on monte le wrapper : `./gradlew wrapper --gradle-version <version> --gradle-distribution-sha256-sum <empreinte>`, lancé deux fois, avec l'empreinte de la [page des empreintes de gradle.org](https://gradle.org/release-checksums/).

La planification se crée une fois, par un Maintainer : CI/CD > Planifications > Nouvelle planification, branche cible `dev`, par exemple `0 7 * * 1` (le lundi à 7 h). Le détail du composant est dans [le README de mici_ci](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci#composant-dependency-scan).

### Lire les résultats dans une merge request

- **Lint** : le widget « Code Quality » liste chaque problème de ktlint et detekt, par exemple « detekt MagicNumber: … », avec le fichier et la ligne ; le log du job `lint` donne en plus la commande pour corriger. En CI, le build écrit pour ce widget les rapports SARIF de ktlint et detekt (`build.gradle.kts`).
- **Tests** : la synthèse indique les tests en échec, et ceux dont le résultat a changé par rapport à `dev`, y compris les règles d'architecture (Konsist, suite `lint`).
- **Couverture** : le pourcentage de lignes couvertes par les tests est affiché sous le pipeline.
- **Spécification OpenAPI** : `build/openapi/openapi.json`, dans les artefacts du job `test` (voir [Documentation de l'API](#documentation-de-lapi)).
- **Rapport PIT** : le lien « Rapport PIT », dans les artefacts exposés, ouvre le rapport des mutations.
- **Documentation du code** : le lien « Documentation KDoc », dans les artefacts exposés, gardé une semaine ; ouvrir `index.html`.

### Tests de mutation

PIT modifie le code (chaque modification est un mutant) et relance les tests unitaires et d'intégration sur chaque mutant : un mutant qu'aucun test ne fait échouer révèle un test manquant. Les classes de `plugins/` ne sont pas mutées.

```bash
docker compose up -d postgres-test
./gradlew pitest
```

Le rapport est dans `build/reports/pitest/index.html`. Si `postgres-test` est éteint, la tâche échoue avant toute mutation : PIT refuse de muter quand des tests échouent déjà.

| Seuil | Valeur | Mesure de départ (09/11/2026, `dev`) |
|---|---|---|
| `mutationThreshold` : score de mutation, mutants tués sur tous les mutants | 60 % | 62,3 % (48 sur 77) |
| `testStrengthThreshold` : force des tests, mutants tués sur les mutants exécutés par au moins un test | 70 % | 75,0 % (48 sur 64) |

Sous un seuil, `./gradlew pitest` échoue (`Mutation score of <score> is below threshold of 60`), comme le job `mutation` et donc le pipeline de la merge request. Les seuils sont dans le bloc `pitest` de `build.gradle.kts`.

La plupart des mutants qui survivent viennent du code généré par Kotlin (sérialiseurs, coroutines) ou inliné par Ktor : ils ne révèlent aucun test manquant, mais ils comptent dans le score.

Pour changer un seuil :

- un seuil vaut le multiple de 5 juste en dessous de la valeur mesurée par `./gradlew pitest` ;
- il monte quand les tests progressent ;
- il ne baisse qu'avec la raison écrite dans la merge request ;
- quand la tranche `catalog` remplacera `treatment` (mici_server#29), refaire la mesure et régler les deux seuils sur les nouvelles valeurs : aujourd'hui, presque tous les mutants viennent de `treatment`.

PIT lance au plus 8 processus en parallèle : chacun peut ouvrir 12 connexions à `postgres-test` (pool Hikari de 10, Flyway, `/_health`), et PostgreSQL en accepte 100. Pour en lancer plus, il faut d'abord augmenter `max_connections` de PostgreSQL ou réduire le pool.

## Versions et releases

Les releases et les hotfix viennent du composant `release` de mici_ci : boutons `release:start` et `hotfix:start`, version, notes, tag et MR de retour sont décrits dans [son README](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci#composant-release). En local, Gradle utilise la version par défaut de `gradle.properties` (`0.0.0-SNAPSHOT`).

Le serveur y ajoute le job `publish` : une fois `lint`, `docs` et les tests passés, il publie le jar autonome dans le registre de paquets du projet, sauf s'il y est déjà, et la release affiche son lien. Si l'un d'eux échoue sur `main`, il n'y a ni jar ni release.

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
| [Konsist](https://docs.konsist.lemonappdev.com/) | Règles d'architecture : tranches, couches, conventions de nommage (voir [Architecture](#architecture)) |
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

- L'interface `XxxRepository` est dans `domain`. Son implémentation Exposed (DSL : `selectAll`, `insert`...) et la table sont dans le package `infrastructure` de la tranche (voir [Ajouter une tranche](#ajouter-une-tranche)).
- Le repository reçoit `database.exposed`, le `Database` d'Exposed, depuis `plugins/Routing.kt`. Il ne reçoit jamais `AppDatabase`, qui est dans `plugins/` (règle 16).
- Un repository ouvre ses transactions uniquement avec `database.query { ... }` (`shared/infrastructure/Transactions.kt`) : JDBC bloque son thread, et `query` l'exécute hors des threads de Ktor. Il ne faut jamais appeler `transaction { ... }` directement.
- Deux règles d'architecture le vérifient (règles 17 et 18, voir [Règles vérifiées](#règles-vérifiées)).

### Lancer les tests d'intégration

Les tests d'intégration (`src/integrationTest`) tournent sur une vraie base, séparée de celle de développement : `postgres-test`, sur le port 5433, en mémoire, vidée avant chaque test. Chaque JVM de test travaille dans son propre schéma (`test_<pid>`) : les processus parallèles de PIT ne vident jamais les tables d'un autre. Ces schémas restent jusqu'à l'arrêt de `postgres-test`.

```bash
docker compose up -d postgres-test
./gradlew integrationTest
```

- Ils ne sont lancés ni par `./gradlew test` ou `build`, ni par les hooks : tout le reste fonctionne sans base, sauf `./gradlew pitest` (voir [Tests de mutation](#tests-de-mutation)). Les tests unitaires reçoivent une base injoignable (`unreachableDatabase()`), qu'ils ne contactent jamais, sauf pour vérifier le `503` de `/_health`.
- Ils vérifient que les migrations s'appliquent et se valident sur une base vide, que le serveur démarre avec sa base (`/_health` répond 200), et que `query` s'exécute hors du thread appelant. Pour le catalogue (`catalog/infrastructure`), les tables Exposed écrivent et relisent chaque table de V001, et chaque contrainte (`CHECK`, unicité, clé étrangère, aucun `ON DELETE CASCADE`) refuse une valeur invalide ; les triggers `updated_at` et les index trigramme sont aussi vérifiés.
- Dans le pipeline, les jobs `integration-test` et `mutation` les lancent avec un PostgreSQL démarré comme service du job (job caché `.postgres-test` de `.gitlab-ci.yml`).
- `TEST_DB_URL`, `TEST_DB_USER` et `TEST_DB_PASSWORD` sont à définir seulement en CI ; en local, les valeurs par défaut visent `postgres-test`. Ne jamais les faire pointer vers la base de développement : chaque test l'effacerait.
- Si `postgres-test` est éteint, les tests échouent avec `Cannot reach the test database at ... Is postgres-test started? docker compose up -d postgres-test`. Pour l'arrêter : `docker compose --profile test down` (un simple `docker compose down` ne l'arrête pas).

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

## Architecture

Le code est découpé en **tranches verticales** : une tranche par fonctionnalité métier, qui contient tout ce dont la fonctionnalité a besoin, de la route HTTP au stockage. Dans chaque tranche, le code est rangé en quatre couches, selon les principes du DDD (Domain-Driven Design). La tranche `treatment` sert de modèle : c'est une démonstration, qui n'est pas branchée (voir plus bas).

```
src/main/kotlin/fr/univnantes/iut/info/mici/server/
├── Application.kt                 point d'entrée : module de application.yaml, ouvre la base puis configure le serveur
├── plugins/                       configuration Ktor et racine de composition
│   ├── Routing.kt                     crée repositories et cas d'usage, monte les routes des tranches
│   ├── RequestValidation.kt           branche la validation des requêtes de chaque tranche
│   ├── Server.kt                      liste des plugins et des tranches, partagée par la production et les tests
│   ├── Database.kt                    AppDatabase : pool de connexions, migrations Flyway, vérification de /_health
│   └── ApiDocs.kt, Serialization.kt, StatusPages.kt...
├── shared/                        code commun à plusieurs tranches, dans les mêmes couches
│   └── infrastructure/Transactions.kt  database.query { }, seul point d'ouverture des transactions
└── treatment/                     une tranche de démonstration, non branchée
    ├── api/                           TreatmentRoutes.kt, TreatmentRequest.kt, TreatmentResponse.kt, TreatmentValidation.kt
    ├── application/                   CreateTreatment.kt, ListTreatments.kt
    ├── domain/                        Treatment.kt, TreatmentId.kt, TreatmentRepository.kt
    └── infrastructure/                InMemoryTreatmentRepository.kt
```

Sens des dépendances, à l'intérieur d'une tranche comme entre tranches :

```
api ──> application ──> domain <── infrastructure
```

`plugins/` dépend de toutes les tranches, et rien ne dépend de lui.

### Rôle des couches

| Couche | Contenu | Dépend de |
|---|---|---|
| `api` | Routes Ktor (`Route.xxxRoutes(...)`), classes `@Serializable` `XxxRequest` et `XxxResponse`, conversion vers et depuis le domaine, validation des requêtes | `application`, `domain` |
| `application` | Cas d'usage : une classe par action, nommée par l'action (`CreateTreatment`), avec une seule fonction publique `operator fun invoke` | `domain` |
| `domain` | Entités, objets valeur, identifiants en `value class`, interfaces `XxxRepository`, en Kotlin pur (ni Ktor, ni Exposed, ni sérialisation) | rien |
| `infrastructure` | Implémentations des `XxxRepository` (base de données, services externes) | `domain` |

Hors tranches, il n'y a que le point d'entrée (`Application.kt`) et le dossier `plugins/`.

**Le dossier `plugins/`** contient les réglages de Ktor : sérialisation JSON, gestion des erreurs, validation des requêtes, documentation de l'API, routage. Ce code ne correspond à aucune fonctionnalité métier, donc il n'a pas sa place dans une tranche : c'est pourquoi les règles des tranches et des couches ne s'appliquent pas à lui. C'est aussi lui qui assemble l'application : `plugins/Routing.kt` crée, pour chaque tranche, son repository et ses cas d'usage, puis branche ses routes. Ajouter une tranche, c'est donc écrire la tranche, puis ajouter son bloc de quelques lignes dans `Routing.kt` (voir [Ajouter une tranche](#ajouter-une-tranche)). Dans l'autre sens, aucune tranche n'importe `plugins/` (règle 16).

**La tranche `treatment` est une démonstration de l'architecture.** `plugins/Routing.kt` et `plugins/RequestValidation.kt` ne la branchent pas : `/treatments` répond 404 et le serveur ne garde aucun traitement. Seuls ses tests la montent. Elle ne doit jamais être branchée, ni sur le routage ni sur la base : le serveur ne reçoit aucune donnée de santé (CDC, « Objectifs exclus »). Elle sera remplacée par la tranche `catalog` dans le premier ticket de code du catalogue (voir mici_server#29).

### Règles vérifiées

Les règles sont des tests [Konsist](https://docs.konsist.lemonappdev.com/), dans `src/konsistTest/` :

```bash
./gradlew konsistTest
```

Elles tournent aussi dans `./gradlew kotlinLint`, donc au `git push` (hook `pre-push`) et dans le job `lint` du pipeline. Chaque échec donne le numéro de la règle, les fichiers ou déclarations en cause, la correction et un lien vers cette section.

Les numéros sont communs avec [mici_client](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_client/-/blob/dev/docs/architecture.md#architecture) : une même règle porte le même numéro et le même message, seuls les noms de couches et de bibliothèques changent.

| # | Règle | Client | Serveur |
|---|---|---|---|
| 1 | Tout fichier est dans une couche d'une tranche ou du code commun | `feature.<tranche>.<couche>` ou `core.<couche>`, hors points d'entrée et `core.di` | `<tranche>.<couche>` ou `shared.<couche>`, hors `Application.kt` et `plugins` |
| 2 | Une tranche n'importe d'une autre tranche que son `domain` | identique | identique |
| 3 | Le code commun n'importe aucune tranche | `core` | `shared` |
| 4 | La présentation ne dépend que d'`application` et de `domain` | `ui` | `api` |
| 5 | `application` ne dépend que de `domain`, sans framework | ni `io.ktor`, ni `app.cash.sqldelight`, ni `androidx`, ni `org.jetbrains.compose` | ni `io.ktor`, ni `org.jetbrains.exposed` |
| 6 | `infrastructure` ne dépend que de `domain` | identique | identique |
| 7 | `domain` est en Kotlin pur | ni `io.ktor`, `app.cash.sqldelight`, `kotlinx.serialization`, `android`, `androidx`, `org.jetbrains.compose`, `org.koin` | ni `io.ktor`, `org.jetbrains.exposed`, `kotlinx.serialization` |
| 8 | Les propriétés du `domain` sont des `val` | identique | identique |
| 9 | Aucune propriété du `domain` n'a un type modifiable | identique | identique |
| 10 | Les `XxxId` sont des `value class`, aucun identifiant du `domain` n'est de type brut | identique | identique |
| 11 | Interface `XxxRepository` dans `domain`, implémentation dans `infrastructure` | identique | identique |
| 12 | Chaque classe du `domain` a une classe `XxxTest` dans le même package | dans `commonTest` | dans `src/test` |
| 13 | Le framework de présentation reste dans sa couche | Compose seulement dans `ui`, hors points d'entrée | `io.ktor.server.routing` seulement dans `api` et `plugins` |
| 14 | Une classe `@Serializable` est un `XxxRequest` ou un `XxxResponse` | dans `infrastructure` | dans `api` |
| 15 | Un cas d'usage a une seule fonction publique, `operator fun invoke` | identique | identique |
| 16 | Rien n'importe la racine de composition | `core.di` | `plugins` |
| 17 | Seule l'infrastructure importe la bibliothèque de base de données | `app.cash.sqldelight` | `org.jetbrains.exposed`, et `plugins` |
| 18 | Les transactions ne s'ouvrent que dans `Transactions.kt` | réservée, propre au serveur | vérifiée |
| 19 | La présentation n'utilise aucun `XxxRepository` | `ui` | `api` |
| 20 | Le code de `androidMain` et `jvmMain` est dans `infrastructure` ou `core` | vérifiée | réservée, propre au client |
| 21 | Les déclarations `expect` et `actual` sont dans `infrastructure` ou `core` | vérifiée | réservée, propre au client |
| 22 à 28 | Conventions d'écran | prévues (mici_client#8) | réservées, propres au client |
| 29 | Dans `domain` et `application`, une déclaration publique (hors `override`) a un `@param` ou `@property` par paramètre et un `@return` si elle ne renvoie pas `Unit` ; une fonction à corps expression écrit son type de retour | identique | identique |
| 30 | Chaque paquet du code de production a son titre `# Package <nom>` dans le `Module.md` de Dokka | `shared/Module.md` | `config/dokka/Module.md` |
| 31 | Le code de production n'utilise ni `java.util.Random` ni `kotlin.random.Random`, qui sont prévisibles : `java.security.SecureRandom` à la place | identique | identique |
| 32 | Le code de production n'appelle jamais `exec` d'Exposed, qui exécute une chaîne SQL : le DSL passe les valeurs en paramètres | réservée, propre au serveur | vérifiée |

### Exceptions

Les exceptions sont toutes dans `src/konsistTest/kotlin/fr/univnantes/iut/info/mici/server/architecture/Allowlist.kt`, chacune avec sa raison :

- `Application.kt` et le package `plugins` sont hors tranches (règle 1) ;
- `plugins` déclare le plugin de routage et la route `/_health` (règle 13) ;
- `plugins` ouvre le pool de connexions et applique les migrations (règle 17).

Pour ajouter une exception : ajouter l'élément dans la liste de la règle concernée, avec un commentaire d'une ligne qui donne la raison, et le justifier dans la merge request. Avant cela, vérifier qu'aucune réorganisation du code ne suffit.

### Ajouter une règle

Les règles sont dans `src/konsistTest/kotlin/fr/univnantes/iut/info/mici/server/architecture/`, un fichier par famille :

| Fichier | Famille |
|---|---|
| `SliceRulesTest.kt` | Règles entre tranches |
| `LayerRulesTest.kt` | Règles entre couches |
| `DomainRulesTest.kt` | Règles du domaine |
| `ConventionRulesTest.kt` | Conventions de nommage et de placement |
| `SecurityRulesTest.kt` | Règles de sécurité du code |

`Architecture.kt` contient le vocabulaire commun : `ROOT_PACKAGE`, les noms des couches, les bibliothèques interdites, `layerOf`, `sliceOf`, `productionScope` (le code de `src/main`) et `ruleMessage`. `Allowlist.kt` contient les exceptions.

1. Ajouter un test dans le fichier de la famille concernée. Son nom, entre backticks, énonce la règle.
2. L'écrire en trois temps : prendre des éléments de `productionScope` (`files`, `classes()`, `properties()`...), filtrer ceux qui sont concernés, puis vérifier avec `assertTrue` ou `assertFalse`. Toujours passer un `additionalMessage` construit avec `ruleMessage(number = ..., rule = ..., fix = ...)` :

   ```kotlin
   @Test
   fun `use cases are not named Service`() {
       productionScope.classes(includeNested = false, includeLocal = false)
           .filter { it.layer == APPLICATION }
           .assertFalse(
               additionalMessage = ruleMessage(
                   number = "33",
                   rule = "a class of $APPLICATION is not named XxxService",
                   fix = "name the use case after its action, for example CreateTreatment",
               ),
           ) { it.name.endsWith("Service") }
   }
   ```

3. Utiliser les constantes (`ROOT_PACKAGE`, `API`, `DOMAIN`...) plutôt que des noms écrits en dur. Interdire une bibliothèque de plus dans le `domain`, c'est une ligne dans `DOMAIN_FORBIDDEN_LIBRARIES`.
4. Prendre le numéro libre suivant, 33 ou plus : les numéros 20 à 28 sont pris par mici_client, 29 et 30 par les règles de documentation, et 31 et 32 par les règles de sécurité. Si la règle vaut aussi pour mici_client, lui donner le même numéro des deux côtés.
5. Vérifier que la règle détecte bien une violation : créer un fichier fautif temporaire dans `src/main`, lancer `./gradlew konsistTest`, constater l'échec et son message, puis supprimer le fichier.
6. Ajouter la règle au tableau [Règles vérifiées](#règles-vérifiées), et à celui de mici_client si elle est commune, puis lancer `./gradlew kotlinLint`.

### Ajouter une tranche

Exemple pour une tranche `catalog` (le référentiel des médicaments), sur le modèle de `treatment`. Le serveur ne stocke aucune donnée patient : une tranche serveur ne porte que des données publiques.

1. Créer les packages `catalog/api`, `catalog/application`, `catalog/domain` et `catalog/infrastructure`, ainsi que les mêmes packages dans `src/test/kotlin`.
2. **domain** : l'entité (`Drug`, en `data class` avec des `val`), son identifiant (`@JvmInline value class DrugId(val value: String)`, le code CIS de la BDPM) et l'interface `DrugRepository`, avec des fonctions `suspend` (l'implémentation passe par `database.query`). Les invariants sont vérifiés dans le bloc `init` de l'entité (`require(...)`).
3. **infrastructure** :
   - la migration qui crée la table, `src/main/resources/db/migration/V<n>__create_drug.sql` (voir [Ajouter une migration](#ajouter-une-migration)) ;
   - la table Exposed, `object DrugTable : Table("drug")`, dans `catalog/infrastructure` ;
   - `ExposedDrugRepository(database: Database) : DrugRepository`, dans le même package : il reçoit le `Database` d'Exposed et écrit ses requêtes avec le DSL d'Exposed dans `database.query { ... }` ;
   - ses tests dans `src/integrationTest`, sur le même package.
4. **application** : une classe par action (`ListDrugs`, `FindDrug`), qui reçoit le repository dans son constructeur et expose une seule fonction publique, `operator fun invoke(...)`.
5. **api** :
   - `DrugResponse` (`@Serializable`), et la conversion `fun Drug.toResponse()` ;
   - si une route reçoit un corps : `XxxRequest` (`@Serializable`) et `fun RequestValidationConfig.catalogValidation()`, qui refuse les requêtes invalides (réponse 400) ;
   - `fun Route.catalogRoutes(listDrugs: ListDrugs, findDrug: FindDrug)`.
6. **Documenter les routes** : au-dessus de chaque route, un résumé, `OperationId:` (le nom du cas d'usage), `Tag: catalog` et une ligne `Response:` par code d'erreur (voir [Documenter une route](#documenter-une-route)).
7. **Branchement** :
   - si la tranche valide des requêtes, dans `plugins/RequestValidation.kt`, appeler `catalogValidation()` ;
   - dans `plugins/Routing.kt`, après la route `/_health`, ajouter le bloc de la tranche. `configureRouting(database)` reçoit un `AppDatabase`, le repository seulement `database.exposed` :

     ```kotlin
     val drugRepository = ExposedDrugRepository(database.exposed)
     catalogRoutes(
         listDrugs = ListDrugs(drugRepository),
         findDrug = FindDrug(drugRepository),
     )
     ```

8. **Tests** :
   - une classe `XxxTest` par classe du domaine (règle 12), sans Ktor ;
   - un test par cas d'usage, sans Ktor ni base, avec un faux repository en mémoire écrit dans le test ;
   - un test du repository dans `src/integrationTest`, sur la base `postgres-test` ;
   - un test des routes, sur le modèle de `TreatmentRoutesTest`.

   La documentation des routes est vérifiée par `ApiDocsTest`, sans test à ajouter.
9. Lancer `./gradlew kotlinLint test`, puis `./gradlew integrationTest` avec `docker compose up -d postgres-test`.

### Ajouter un cas d'usage

Dans `application/` de la tranche, créer une classe nommée par l'action (`DeleteTreatment`). Elle reçoit le repository dans son constructeur et n'a qu'une fonction publique, `operator fun invoke(...)` ; les autres fonctions sont privées. Si le cas d'usage a besoin d'une nouvelle opération de stockage, l'ajouter à l'interface `XxxRepository` du domaine, puis à son implémentation. Le créer dans le bloc de la tranche dans `plugins/Routing.kt`, le passer à la fonction de routes, puis l'appeler depuis la route : `deleteTreatment(id)`. Si le cas d'usage a sa propre route, la documenter (voir [Documenter une route](#documenter-une-route)).

### Tester une route

Les tests de route utilisent `testApplication` de Ktor. Ils installent les plugins dont les routes ont besoin (`configureSerialization`, `configureStatusPages`, `configureRequestValidation`), montent la tranche comme `plugins/Routing.kt`, et créent un client JSON. `treatment` n'étant pas branchée, `configureRequestValidation` ne la valide pas : son test installe lui-même sa validation.

```kotlin
testApplication {
    application {
        configureSerialization()
        configureStatusPages()
        install(RequestValidation) { treatmentValidation() }
        routing {
            val repository = InMemoryTreatmentRepository()
            treatmentRoutes(
                createTreatment = CreateTreatment(repository),
                listTreatments = ListTreatments(repository),
            )
        }
    }
    createClient { install(ContentNegotiation) { json() } }.use { client ->
        val response = client.post("/treatments") {
            contentType(ContentType.Application.Json)
            setBody(TreatmentRequest(name = "Pentasa"))
        }
        assertEquals(expected = HttpStatusCode.Created, actual = response.status)
    }
}
```

Voir `src/test/kotlin/fr/univnantes/iut/info/mici/server/treatment/api/TreatmentRoutesTest.kt`.

## Contribuer

Les règles de l'équipe (tickets, branches, commits, MR) sont dans le [guide de contribution](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/gitlab-profile/-/blob/main/CONTRIBUTING.md).
