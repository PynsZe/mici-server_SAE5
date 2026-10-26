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

Les hooks Git s'installent seuls au premier lancement de Gradle (voir [Qualité du code](#qualité-du-code)).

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
| `./gradlew pitest` | Tests de mutation (rapport dans `build/reports/pitest/index.html`) |
| `./gradlew buildFatJar` | Construit le jar autonome, avec toutes ses dépendances (`build/libs/mici-server-all.jar`) |

## Qualité du code

Le code Kotlin est formaté par [ktlint](https://pinterest.github.io/ktlint/) et analysé par [detekt](https://detekt.dev/). Son architecture est vérifiée par [Konsist](https://docs.konsist.lemonappdev.com/) (voir [Architecture](#architecture)). Aucun problème n'est toléré : le moindre écart bloque le commit, le push ou le pipeline.

### Règles

| Fichier | Contenu |
|---|---|
| `.editorconfig` | Règles de tous les fichiers (UTF-8, fins de ligne LF, indentation, espaces en fin de ligne, saut de ligne final) ; pour Kotlin, style `intellij_idea` de ktlint et lignes de 120 caractères au plus |
| `config/detekt/detekt.yml` | Toutes les règles detekt sont actives, sauf les exceptions listées avec leur raison |
| `.gitattributes` | Fins de ligne LF dans le dépôt, quel que soit le réglage `core.autocrlf` de chacun |
| `build.gradle.kts` | Un avertissement du compilateur Kotlin fait échouer le build |

Les versions des outils sont fixées dans `gradle/libs.versions.toml`.

### Trois niveaux de contrôle

| Quand | Ce qui est vérifié | Durée |
|---|---|---|
| `git commit` (hook `pre-commit`) | Les fichiers Kotlin du commit : ktlint les reformate et les réindexe, puis detekt les analyse sans résolution de types | 2 à 3 s, 8 à 12 s si Gradle n'a pas encore tourné |
| `git push` (hook `pre-push`) | Tout le code, avec `./gradlew kotlinLint` (ktlint, detekt et règles d'architecture), si les commits poussés modifient du Kotlin, `.editorconfig` ou `config/` | 1 à 2 s si rien n'a changé depuis la dernière vérification, jusqu'à 12 s sinon |
| Pipeline (job `lint`) | Tout le code, avec `./gradlew kotlinLint` | Quelques minutes, selon la charge du runner |

- Le commit n'est bloqué que par ce qui ne se corrige pas automatiquement. Les fichiers reformatés sont listés.
- Un fichier indexé en partie (`git add -p`) n'est jamais reformaté : le hook le signale et donne la commande à lancer.
- Le pre-push lance detekt avec résolution de types, qui trouve des problèmes que le pre-commit ne voit pas (par exemple un `println`).
- En dernier recours : `git commit --no-verify` ou `git push --no-verify`. Le pipeline refait la vérification.

Les hooks (`pre-commit`, `pre-push`, et `commit-msg` pour le format des messages) sont dans `.githooks/`. Ils s'installent seuls au premier lancement de Gradle, y compris à l'import du projet dans IntelliJ : `settings.gradle.kts` règle `core.hooksPath`. Jamais en CI.

### Lire et corriger une erreur

Chaque problème est affiché avec le fichier, la ligne, la colonne, le message et la règle : entre parenthèses pour ktlint, entre crochets pour detekt.

| Commande | Effet |
|---|---|
| `./gradlew ktlintFormat` | Corrige le formatage (ce que ktlint ne sait pas corriger reste affiché) |
| `./gradlew ktlintCheck` | Vérifie le formatage sans rien modifier |
| `./gradlew detekt` | Analyse rapide, sans résolution de types (celle du pre-commit) |
| `./gradlew konsistTest` | Règles d'architecture seules (le message d'échec donne la règle, les fichiers et la correction) |
| `./gradlew kotlinLint` | Vérification complète, identique à la CI ; rapports detekt dans `build/reports/detekt/` |

Les problèmes detekt se corrigent à la main ; chaque règle est expliquée dans la [documentation detekt](https://detekt.dev/docs/rules/).

### IntelliJ

- **Settings > Tools > Actions on Save** : cocher **Reformat code** (et **Optimize imports**). IntelliJ lit `.editorconfig` : son formatage suit les mêmes règles que ktlint.
- Plugins optionnels : **Ktlint** (erreurs ktlint affichées et corrigées pendant la saisie) et **Detekt** (problèmes detekt dans l'éditeur, avec le fichier `config/detekt/detekt.yml`). Ils embarquent leur propre version des outils : en cas de différence, `./gradlew kotlinLint` fait foi.

### Problème connu : erreur ktlint d'un fichier supprimé

Si la seule modification depuis la dernière vérification est la suppression d'un fichier qui avait des erreurs, ktlint continue de les signaler (défaut du plugin ktlint-gradle 14.2.0). Pour repartir de zéro : `./gradlew ktlintCheck --rerun-tasks`. La CI n'est pas concernée.

## Intégration continue

Le pipeline GitLab (`.gitlab-ci.yml`) tourne sur chaque merge request, ainsi que sur `dev` et `main` après un merge. Une merge request ne peut être fusionnée que si son pipeline réussit.

Les jobs `commit-lint` et `lint`, et le modèle `.mici-gradle` des jobs Gradle, viennent des composants partagés de [mici_ci](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci), inclus en version `1.0.0` dans `.gitlab-ci.yml`.

| Étape | Job | Ce qu'il vérifie |
|---|---|---|
| `check` | `commit-lint` | Le format des messages de commit (composant `commit-lint` de mici_ci) |
| `check` | `lint` | Le formatage, l'analyse statique et l'architecture du code Kotlin (ktlint, detekt, Konsist), voir [Qualité du code](#qualité-du-code) |
| `build` | `build` | Le projet et les tests compilent |
| `test` | `test` | Les tests JUnit passent ; mesure aussi la couverture de code (JaCoCo) |
| `test` | `integration-test` | Les tests d'intégration passent, sur un PostgreSQL démarré comme service du job |
| `test` | `mutation` | La qualité des tests, avec les tests de mutation (PIT) |

Les jobs Gradle ne tournent pas quand une merge request ne modifie que la documentation. Pour obtenir les mêmes résultats en local, voir les commandes Gradle ci-dessus.

Sur une merge request vers `main`, le job `main-source-check` vérifie le nom exact de la branche source : `release-X.Y.Z` (ex : `release-0.2.0`) ou `hotfix-<n° ticket>-<nom>` en minuscules (ex : `hotfix-25-crash-notif`). Toute autre branche est refusée avant le merge : c'est de ce nom que GitVersion tire la version publiée.

### Lire les résultats dans une merge request

- **Lint** : le log du job `lint` donne chaque problème (fichier, ligne, règle) et la commande pour corriger.
- **Tests** : la synthèse indique les tests en échec, et ceux dont le résultat a changé par rapport à `dev`.
- **Couverture** : le pourcentage de lignes couvertes par les tests est affiché sous le pipeline.
- **Spécification OpenAPI** : `build/openapi/openapi.json`, dans les artefacts du job `test` (voir [Documentation de l'API](#documentation-de-lapi)).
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

Le numéro du sprint est le chiffre du milieu de la version : la version `0.2.0` est livrée au sprint 2.

### Démarrer une release

Une seule release par sprint, à la Sprint Review, et entre deux releases uniquement des hotfix. Le numéro du sprint est déduit de la version : après la `0.2.0` livrée au Sprint 2, une deuxième release prendrait la version `0.3.0` et serait annoncée comme celle du Sprint 3.

En fin de sprint, sur le dernier pipeline de `dev` (Developers et Maintainers) : bouton `release:start`, puis confirmer. Le pipeline enfant `release:pipeline` (défini dans `ci/release-start.yml`) :

1. calcule la version de la release avec GitVersion (ex : `0.2.0`) ;
2. écrit le `CHANGELOG.md` complet avec [git-cliff](https://git-cliff.org/) (`cliff.toml`) : un titre par version, puis une ligne par merge request ;
3. crée la branche `release-0.2.0` avec ce `CHANGELOG.md`, et ouvre la MR « Release v0.2.0 » vers `main` avec le modèle `Release`.

La MR est assignée à la personne qui a cliqué, rattachée au jalon de groupe `Sprint 2` (s'il n'existe pas, elle est ouverte sans jalon, avec un avertissement dans le log du job) et porte le label `Triage skip` : le robot de suivi ne la relance pas.

| Dans la MR de release | Qui |
|---|---|
| Version et sprint | Rempli automatiquement |
| Merge requests livrées (la même liste que les notes de version) | Rempli automatiquement |
| Tickets du jalon `Sprint 2` encore ouverts, dans ce projet | Rempli automatiquement |
| Fermer ou reporter ces tickets, relire la MR en Sprint Review, puis la merger | L'équipe |

Le pipeline enfant refuse de démarrer, avec un message qui dit quoi faire, si le pipeline n'est pas sur le dernier commit de `dev`, si une branche `release-*` ou `hotfix-*` existe déjà, si la MR de retour de `main` vers `dev` n'est pas encore mergée, ou si aucune merge request n'a été mergée dans `dev` depuis la dernière release.

### Démarrer un hotfix

Pour corriger un bug en production, sur le dernier pipeline de `main` (réservé aux Maintainers) : ouvrir le job `hotfix:start`, renseigner les variables `HOTFIX_ISSUE` (numéro du ticket Bug, ex : `25`) et `HOTFIX_NAME` (nom court en minuscules, ex : `crash-notif`), puis lancer le job et confirmer. Il crée la branche `hotfix-25-crash-notif` depuis `main`, ouvre la MR vers `main` en brouillon, avec le modèle `Hotfix` et `Closes #25`, assignée à la personne qui a cliqué, et passe le ticket en `In progress` en le lui assignant. Il ne committe rien : la correction se fait ensuite sur cette branche, puis la MR est passée en « prête » (Marquer comme prête). Le brouillon empêche de merger par erreur une version sans correction.

| Dans la MR de hotfix | Qui |
|---|---|
| `Closes #25` et la description du ticket (étapes pour reproduire), repliée en dessous | Rempli automatiquement |
| Cause et correction, étapes de vérification en plus de celles du ticket | La personne qui corrige |
| Passer la MR en « prête », la relire, puis la merger | L'équipe |

Il refuse de démarrer si le nom de branche est invalide, si le ticket n'existe pas, est fermé ou n'a pas le label `Bug`, si le pipeline n'est pas sur le dernier commit de `main`, si ce commit n'est pas encore publié (tag absent) ou si une branche `hotfix-*` existe déjà. Un hotfix peut démarrer pendant une release en cours.

GitLab ne ferme pas le ticket au merge, car la MR vise `main` et non la branche par défaut `dev`. Une fois la version publiée, le job `hotfix:close-issue` du pipeline de `main` le ferme, retire `In progress` et indique la version du correctif en commentaire. Il lit le numéro du ticket dans le nom de la branche, ne fait rien si le ticket est déjà fermé, et ne dépend pas de la MR de retour.

### Publication et retour

Chaque merge d'une release ou d'un hotfix dans `main` publie une release, sans rien faire à la main :

| Étape | Job | Ce qu'il fait |
|---|---|---|
| `check` | `version` | Calcule la version avec GitVersion. Échoue si elle est déjà publiée (tag existant) |
| `build` | `release-notes` | Écrit les notes de version avec git-cliff : une ligne par merge request depuis la release précédente |
| `release` | `publish` | Publie le jar autonome dans le registre de paquets du projet, une fois les tests passés |
| `release` | `release` | Crée le tag `vX.Y.Z` et la release « MICI Server X.Y.Z (Sprint Y) », avec les notes, le lien vers le jalon et le lien vers le jar |
| `release` | `back-merge` | Ouvre la MR de retour depuis `main` et active son merge automatique |
| `release` | `hotfix:close-issue` | Après un hotfix uniquement : ferme son ticket, avec la version du correctif en commentaire |

La MR de retour amène le commit tagué de `main` dans la branche `release-*` en cours après un hotfix, et dans `dev` sinon. Elle est obligatoire : sans elle, GitVersion ne voit pas le dernier tag depuis `dev` et peut recalculer une version déjà publiée. Elle porte le label `Triage skip` et se merge seule dès que son pipeline réussit. En cas de conflit, le job `back-merge` échoue en donnant le lien de la MR. Ne pas régler le conflit dans GitLab, qui committerait sur `main` : créer depuis la cible (`dev` ou `release-*`) une branche `back-merge-vX.Y.Z`, y lancer `git merge origin/main`, résoudre le conflit, committer et pousser, puis ouvrir une MR de cette branche vers la cible, la merger et fermer la MR automatique devenue inutile. Ne pas relancer ensuite le job `back-merge` : il ne trouverait plus de MR ouverte et en créerait une nouvelle, vide.

Si le job `back-merge` échoue pour une autre raison, la MR de retour reste bloquée, car elle attend le pipeline de `main` dont ce job fait partie : corriger la cause, puis relancer le job `back-merge` de ce pipeline, qui réutilise la MR déjà ouverte.

Le `CHANGELOG.md` n'est écrit qu'au démarrage d'une release. Un hotfix apparaît tout de suite dans les notes de sa release GitLab, et dans le `CHANGELOG.md` à la release suivante.

Si un job de release échoue, relancer ce job (bouton « Réessayer ») : ceux qui ont réussi ne sont pas refaits. Relancer tout le pipeline sur un commit déjà publié fait échouer le job `version`, sans rien publier une seconde fois.

Les jobs de release sont définis dans `ci/release.yml`, `ci/release-start.yml` et `ci/release-bot.yml`, qui deviendront un composant de mici_ci avec les releases du client ; `.gitlab-ci.yml` fournit le job `publish` et les variables propres au serveur.

### Jeton release-bot

Les boutons et la MR de retour créent des branches et des merge requests : le jeton `CI_JOB_TOKEN` ne le permet pas. Ils utilisent le jeton de groupe `release-bot` (groupe `eq1-2`, rôle Developer, scope `api`), stocké dans la variable CI/CD `RELEASE_BOT_TOKEN` (masquée, protégée) du groupe `eq1-2` : tous les projets du groupe la reçoivent, et elle se renouvelle à un seul endroit. Un jeton de groupe, et non de projet, car les pipelines des MR ouvertes par le robot doivent pouvoir lire les composants CI de `mici_ci`.

Le robot a le rôle Developer : la branche protégée `dev` doit autoriser « Développeurs et chargés de maintenance » à fusionner (Paramètres > Dépôt > Branches protégées), sinon le job `back-merge` échoue avec `401 Unauthorized` en activant le merge automatique.

Le jeton expire le 14/10/2027. Avant cette date, il faut en créer un nouveau avec les mêmes réglages et mettre à jour la variable :

1. Groupe `eq1-2` > Paramètres > Jetons d'accès > Ajouter un nouveau jeton : nom `release-bot`, rôle Developer, scope `api`, date d'expiration.
2. Copier le jeton affiché (il n'est montré qu'une fois).
3. Groupe `eq1-2` > Paramètres > CI/CD > Variables : modifier `RELEASE_BOT_TOKEN` avec le nouveau jeton (visibilité « Masquée et cachée », option « Protéger la variable » cochée, « Développer la référence de variable » décochée).
4. Révoquer l'ancien jeton dans Groupe `eq1-2` > Paramètres > Jetons d'accès.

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
| [Call Logging](https://ktor.io/docs/server-call-logging.html) | Écrit chaque requête reçue dans les logs |
| [Call ID](https://ktor.io/docs/server-call-id.html) | Donne un identifiant à chaque requête pour la retrouver dans les logs |
| [Status Pages](https://ktor.io/docs/server-status-pages.html) | Gère les erreurs (404, 500...) et les réponses associées |
| [Request Validation](https://ktor.io/docs/server-request-validation.html) | Vérifie les données reçues avant de les traiter |
| [Authentication](https://ktor.io/docs/server-auth.html) | Point d'entrée pour l'authentification |
| [Authentication OAuth](https://ktor.io/docs/server-oauth.html) | Connexion via un fournisseur externe (Google) |
| [Sessions](https://ktor.io/docs/server-sessions.html) | Garde des informations entre deux requêtes (cookie) |
| [CORS](https://ktor.io/docs/server-cors.html) | Autorise un navigateur web à appeler le serveur depuis un autre domaine |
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

Les tests d'intégration (`src/integrationTest`) tournent sur une vraie base, séparée de celle de développement : `postgres-test`, sur le port 5433, en mémoire, vidée avant chaque test.

```bash
docker compose up -d postgres-test
./gradlew integrationTest
```

- Ils ne sont lancés ni par `./gradlew test` ou `build`, ni par les hooks : tout le reste fonctionne sans base. Les tests unitaires reçoivent une base injoignable (`unreachableDatabase()`), qu'ils ne contactent jamais, sauf pour vérifier le `503` de `/_health`.
- Ils vérifient que les migrations s'appliquent et se valident sur une base vide, que le serveur démarre avec sa base (`/_health` répond 200), et que `query` s'exécute hors du thread appelant.
- Dans le pipeline, le job `integration-test` les lance avec un PostgreSQL démarré comme service du job.
- `TEST_DB_URL`, `TEST_DB_USER` et `TEST_DB_PASSWORD` sont à définir seulement en CI ; en local, les valeurs par défaut visent `postgres-test`. Ne jamais les faire pointer vers la base de développement : chaque test l'effacerait.
- Si `postgres-test` est éteint, les tests échouent avec `Cannot reach the test database at ... Is postgres-test started? docker compose up -d postgres-test`. Pour l'arrêter : `docker compose --profile test down` (un simple `docker compose down` ne l'arrête pas).

## Documentation de l'API

La spécification OpenAPI est **générée à partir du code** par le plugin de compilation de Ktor : aucun fichier OpenAPI n'est écrit à la main.

| Adresse (serveur local) | Contenu |
|---|---|
| `http://localhost:8080/swagger` | Page Swagger UI : la liste des routes, leurs formats, et un bouton pour les essayer |
| `http://localhost:8080/swagger/openapi.json` | Spécification OpenAPI 3.1, en JSON |

- La page charge Swagger UI depuis `unpkg.com` : le navigateur qui l'ouvre doit avoir accès à Internet. Le fichier `openapi.json` n'en a pas besoin.
- Le titre de la spécification est le nom du projet (`mici-server`). Sa version est celle de Gradle : `0.0.0-SNAPSHOT` en local et dans les merge requests ; dans le jar publié par une release, la version calculée par GitVersion.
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

Le code est découpé en **tranches verticales** : une tranche par fonctionnalité métier, qui contient tout ce dont la fonctionnalité a besoin, de la route HTTP au stockage. Dans chaque tranche, le code est rangé en quatre couches, selon les principes du DDD (Domain-Driven Design). La tranche `treatment` sert de modèle.

```
src/main/kotlin/fr/univnantes/iut/info/mici/
├── Application.kt                 point d'entrée : module de application.yaml, ouvre la base puis configure le serveur
├── plugins/                       configuration Ktor et racine de composition
│   ├── Routing.kt                     crée repositories et cas d'usage, monte les routes des tranches
│   ├── RequestValidation.kt           branche la validation des requêtes de chaque tranche
│   ├── Server.kt                      liste des plugins et des tranches, partagée par la production et les tests
│   ├── Database.kt                    AppDatabase : pool de connexions, migrations Flyway, vérification de /_health
│   └── Http.kt, Security.kt, StatusPages.kt, MySession.kt...
├── shared/                        code commun à plusieurs tranches, dans les mêmes couches
│   └── infrastructure/Transactions.kt  database.query { }, seul point d'ouverture des transactions
└── treatment/                     une tranche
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

**Le dossier `plugins/`** contient les réglages de Ktor : CORS, sessions, sérialisation JSON, gestion des erreurs, routage. Ce code ne correspond à aucune fonctionnalité métier, donc il n'a pas sa place dans une tranche : c'est pourquoi les règles des tranches et des couches ne s'appliquent pas à lui. C'est aussi lui qui assemble l'application : `plugins/Routing.kt` crée, pour chaque tranche, son repository et ses cas d'usage, puis branche ses routes. Ajouter une tranche, c'est donc écrire la tranche, puis ajouter son bloc de quelques lignes dans `Routing.kt` (voir [Ajouter une tranche](#ajouter-une-tranche)). Dans l'autre sens, aucune tranche n'importe `plugins/` (règle 16).

Le repository de `treatment` est en mémoire, de façon **temporaire** : les données sont perdues à chaque redémarrage. Il sera remplacé par une implémentation Exposed quand la base sera branchée (ticket séparé). Seul `InMemoryTreatmentRepository` changera : le domaine, les cas d'usage et l'api resteront tels quels.

### Règles vérifiées

Les règles sont des tests [Konsist](https://docs.konsist.lemonappdev.com/), dans `src/konsistTest/` :

```bash
./gradlew konsistTest
```

Elles tournent aussi dans `./gradlew kotlinLint`, donc au `git push` (hook `pre-push`) et dans le job `lint` du pipeline. Chaque échec donne le numéro de la règle, les fichiers ou déclarations en cause, la correction et un lien vers cette section.

Les numéros sont communs avec [mici_client](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_client/-/blob/dev/README.md#architecture) : une même règle porte le même numéro et le même message, seuls les noms de couches et de bibliothèques changent.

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

### Exceptions

Les exceptions sont toutes dans `src/konsistTest/kotlin/fr/univnantes/iut/info/mici/architecture/Allowlist.kt`, chacune avec sa raison :

- `Application.kt` et le package `plugins` sont hors tranches (règle 1) ;
- `plugins` déclare le plugin de routage et la route `/_health` (règle 13) ;
- `plugins.MySession`, classe de session du plugin Sessions, est `@Serializable` hors `api` (règle 14) ;
- `plugins` ouvre le pool de connexions et applique les migrations (règle 17).

Pour ajouter une exception : ajouter l'élément dans la liste de la règle concernée, avec un commentaire d'une ligne qui donne la raison, et le justifier dans la merge request. Avant cela, vérifier qu'aucune réorganisation du code ne suffit.

### Ajouter une règle

Les règles sont dans `src/konsistTest/kotlin/fr/univnantes/iut/info/mici/architecture/`, un fichier par famille :

| Fichier | Famille |
|---|---|
| `SliceRulesTest.kt` | Règles entre tranches |
| `LayerRulesTest.kt` | Règles entre couches |
| `DomainRulesTest.kt` | Règles du domaine |
| `ConventionRulesTest.kt` | Conventions de nommage et de placement |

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
                   number = "29",
                   rule = "a class of $APPLICATION is not named XxxService",
                   fix = "name the use case after its action, for example CreateTreatment",
               ),
           ) { it.name.endsWith("Service") }
   }
   ```

3. Utiliser les constantes (`ROOT_PACKAGE`, `API`, `DOMAIN`...) plutôt que des noms écrits en dur. Interdire une bibliothèque de plus dans le `domain`, c'est une ligne dans `DOMAIN_FORBIDDEN_LIBRARIES`.
4. Prendre le numéro libre suivant, 29 ou plus : les numéros 20 à 28 sont pris par mici_client. Si la règle vaut aussi pour mici_client, lui donner le même numéro des deux côtés.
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
   - dans `plugins/Routing.kt`, ajouter un bloc sur le modèle de celui de `treatment`. `configureRouting(database)` reçoit un `AppDatabase`, le repository seulement `database.exposed` :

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

Les tests de route utilisent `testApplication` de Ktor. Ils installent les plugins dont les routes ont besoin (`configureSerialization`, `configureStatusPages`, `configureRequestValidation`), montent la tranche comme `plugins/Routing.kt`, et créent un client JSON :

```kotlin
testApplication {
    application {
        configureSerialization()
        configureStatusPages()
        configureRequestValidation()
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

Voir `src/test/kotlin/fr/univnantes/iut/info/mici/treatment/api/TreatmentRoutesTest.kt`.

## Contribuer

Les règles de l'équipe (tickets, branches, commits, MR) sont dans le [guide de contribution](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/gitlab-profile/-/blob/main/CONTRIBUTING.md).
