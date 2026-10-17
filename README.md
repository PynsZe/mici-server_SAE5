# MICI Server

Serveur du projet MICI (SAE5, Équipe 2 TD1), une application Android de suivi de traitement.

Le serveur fournit le catalogue des médicaments à l'application. Les données personnelles des patients restent sur le téléphone : le serveur n'en stocke pas.

## Prérequis

- JDK 21, avec `JAVA_HOME` qui pointe vers un JDK (les hooks Git lancent Gradle)
- Docker avec Compose v2 (commande `docker compose`, pas `docker-compose`)

## Installation

À faire une seule fois après avoir cloné le dépôt :

```bash
# Variables d'environnement (à adapter si besoin)
cp .env.example .env
```

Les hooks Git s'installent seuls au premier lancement de Gradle (voir [Qualité du code](#qualité-du-code)).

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
| `./gradlew build` | Compile le projet, lance les tests et la vérification complète du code (`kotlinLint`) |
| `./gradlew test` | Lance les tests, puis le rapport de couverture (`build/reports/jacoco/test/html/index.html`) |
| `./gradlew run` | Lance le serveur (la base doit déjà tourner) |
| `./gradlew pitest` | Tests de mutation (rapport dans `build/reports/pitest/index.html`) |
| `./gradlew buildFatJar` | Construit le jar autonome, avec toutes ses dépendances (`build/libs/mici-server-all.jar`) |

## Qualité du code

Le code Kotlin est formaté par [ktlint](https://pinterest.github.io/ktlint/) et analysé par [detekt](https://detekt.dev/). Aucun problème n'est toléré : le moindre écart bloque le commit, le push ou le pipeline.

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
| `git push` (hook `pre-push`) | Tout le code, avec `./gradlew kotlinLint`, si les commits poussés modifient du Kotlin, `.editorconfig` ou `config/` | 1 à 2 s si rien n'a changé depuis la dernière vérification, jusqu'à 12 s sinon |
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
| `./gradlew kotlinLint` | Vérification complète, identique à la CI ; rapports detekt dans `build/reports/detekt/` |

Les problèmes detekt se corrigent à la main ; chaque règle est expliquée dans la [documentation detekt](https://detekt.dev/docs/rules/).

### IntelliJ

- **Settings > Tools > Actions on Save** : cocher **Reformat code** (et **Optimize imports**). IntelliJ lit `.editorconfig` : son formatage suit les mêmes règles que ktlint.
- Plugins optionnels : **Ktlint** (erreurs ktlint affichées et corrigées pendant la saisie) et **Detekt** (problèmes detekt dans l'éditeur, avec le fichier `config/detekt/detekt.yml`). Ils embarquent leur propre version des outils : en cas de différence, `./gradlew kotlinLint` fait foi.

### Problème connu : erreur ktlint d'un fichier supprimé

Si la seule modification depuis la dernière vérification est la suppression d'un fichier qui avait des erreurs, ktlint continue de les signaler (défaut du plugin ktlint-gradle 14.2.0). Pour repartir de zéro : `./gradlew ktlintCheck --rerun-tasks`. La CI n'est pas concernée.

## Intégration continue

Le pipeline GitLab (`.gitlab-ci.yml`) tourne sur chaque merge request, ainsi que sur `dev` et `main` après un merge. Une merge request ne peut être fusionnée que si son pipeline réussit.

| Étape | Job | Ce qu'il vérifie |
|---|---|---|
| `check` | `commit-lint` | Le format des messages de commit (job partagé, défini dans `ci/commit-lint.yml` de gitlab-profile) |
| `check` | `lint` | Le formatage et l'analyse statique du code Kotlin (ktlint, detekt), voir [Qualité du code](#qualité-du-code) |
| `build` | `build` | Le projet et les tests compilent |
| `test` | `test` | Les tests JUnit passent ; mesure aussi la couverture de code (JaCoCo) |
| `test` | `mutation` | La qualité des tests, avec les tests de mutation (PIT) |

Les jobs Gradle ne tournent pas quand une merge request ne modifie que la documentation. Pour obtenir les mêmes résultats en local, voir les commandes Gradle ci-dessus.

Sur une merge request vers `main`, le job `main-source-check` vérifie le nom exact de la branche source : `release-X.Y.Z` (ex : `release-0.2.0`) ou `hotfix-<n° ticket>-<nom>` en minuscules (ex : `hotfix-25-crash-notif`). Toute autre branche est refusée avant le merge : c'est de ce nom que GitVersion tire la version publiée.

### Lire les résultats dans une merge request

- **Lint** : le log du job `lint` donne chaque problème (fichier, ligne, règle) et la commande pour corriger.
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

Les jobs de release sont définis dans `ci/release.yml`, `ci/release-start.yml` et `ci/release-bot.yml`, réutilisables par `mici_client` ; `.gitlab-ci.yml` fournit le job `publish` et les variables propres au serveur.

### Jeton release-bot

Les boutons et la MR de retour créent des branches et des merge requests : le jeton `CI_JOB_TOKEN` ne le permet pas. Ils utilisent le jeton de groupe `release-bot` (groupe `eq1-2`, rôle Developer, scope `api`), stocké dans la variable CI/CD `RELEASE_BOT_TOKEN` (masquée, protégée) du groupe `eq1-2` : tous les projets du groupe la reçoivent, et elle se renouvelle à un seul endroit. Un jeton de groupe, et non de projet, car les pipelines des MR ouvertes par le robot doivent pouvoir lire `gitlab-profile` (job `commit-lint`).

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
| [ktlint](https://pinterest.github.io/ktlint/) | Formatage du code Kotlin |
| [detekt](https://detekt.dev/) | Analyse statique du code Kotlin : bugs potentiels, complexité, style |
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