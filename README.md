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

La documentation de l'API est alors sur `http://localhost:8080/swagger` (voir [Documentation de l'API](docs/api-docs.md#documentation-de-lapi)).

Pour arrêter la base : `docker compose down`.

## Importer le catalogue

Le catalogue des médicaments vient de la BDPM. **Le serveur l'importe tout seul** : au démarrage, puis toutes les 24 heures (`CATALOG_REFRESH_INTERVAL`, au moins 1 heure).

1. Il lit sur [la page de téléchargement de la BDPM](https://base-donnees-publique.medicaments.gouv.fr/telechargement) la date de mise à jour du bandeau (« Dernière mise à jour le … »), que la licence impose d'afficher dans l'application.
2. Il télécharge `CIS_bdpm.txt`, `CIS_CIP_bdpm.txt`, `CIS_COMPO_bdpm.txt`, `CIS_GENER_bdpm.txt`, `CIS_MITM.txt` et `CIS_CPD_bdpm.txt` dans un dossier temporaire, supprimé ensuite dans tous les cas.
3. Il calcule l'empreinte SHA-256 des six fichiers. Si elle est celle du dernier import réussi, il n'importe rien, mais reporte sur cet import la date du bandeau si elle a changé. Sinon, il importe les fichiers en une seule transaction.
4. Il génère le fichier `catalog` que le téléphone télécharge dans `CATALOG_FILES_DIR`, même si rien n'a été importé : une génération qui avait échoué est refaite, et un contenu identique ne crée pas de version (voir [Génération sur le serveur](docs/api-catalog.md#génération-sur-le-serveur)).

Les logs disent ce qui s'est passé :

```
[main] INFO  CatalogRefresh - Catalog refresh every 1d
[DefaultDispatcher-worker-3] INFO  CatalogRefresh - Catalog imported from the BDPM: ImportSummary(importedProductCount=15884, importedPresentationCount=20943, newlyWithdrawnCount=0)
[DefaultDispatcher-worker-3] INFO  CatalogRefresh - Published catalog-12.db.gz: … bytes, sha256 …
[DefaultDispatcher-worker-8] INFO  CatalogRefresh - BDPM unchanged since the last import: nothing imported
[DefaultDispatcher-worker-8] INFO  CatalogRefresh - Catalog files unchanged: no new version
```

- On compare le contenu des fichiers plutôt que les dates, parce que les dates ne suffisent pas : le bandeau peut rester au 30/11 alors que les prix ont changé le 17/12 (voir [Modèle de données](docs/data-model.md)).
- Rien n'est jamais supprimé : ce que la BDPM ne publie plus est marqué `withdrawn_at`.
- Les lignes qui citent une spécialité absente de `CIS_bdpm.txt` sont ignorées et signalées par un `WARN` (5 présentations et 2 501 membres de groupes génériques sur la BDPM du 27/11/2026).
- Un import qui échoue ne change rien au catalogue, et il est noté `failed` dans `catalog_import` avec sa raison. Il échoue aussi si un autre import est en cours, ou si la source a perdu plus de 10 % des spécialités actives (fichier probablement tronqué). Une page sans date lisible ou un téléchargement en erreur arrêtent la mise à jour avant l'import. Si la génération des fichiers échoue, l'import reste réussi. Dans tous ces cas, les fichiers déjà publiés ne changent pas, le log `Catalog refresh failed` donne la raison, et la mise à jour suivante a lieu comme prévu.
- En dev, laisser `CATALOG_REFRESH_ENABLED=false` (valeur de `.env.example`), pour ne pas retélécharger la BDPM à chaque `./gradlew run`, et importer à la main (voir plus bas). Mettre `true` sur le serveur déployé, ou pour tester l'import automatique.
### Importer à la main

Pour importer des fichiers déjà téléchargés, par exemple une ancienne version de la BDPM, mettre les six fichiers listés plus haut dans un même dossier. La base doit tourner (`docker compose up -d`), puis :

```bash
./gradlew importCatalog --args="chemin/du/dossier 2026-11-27"
```

La commande applique les migrations, importe les fichiers en une seule transaction (environ 5 secondes), puis génère le fichier `catalog` que le téléphone télécharge dans `CATALOG_FILES_DIR` (voir [Fichiers publiés](docs/api-catalog.md#fichiers-publiés)). Elle affiche le bilan :
La date est celle du bandeau de la page de téléchargement. La commande applique les migrations, importe les fichiers en une seule transaction (environ 5 secondes), puis affiche le bilan :

```
[main] INFO  CatalogImport - Catalog imported from …, BDPM of 2026-11-27: ImportSummary(importedProductCount=15884, importedPresentationCount=20945, newlyWithdrawnCount=0)
[main] INFO  CatalogImport - Published catalog-1.db.gz: … bytes, sha256 …
```

- Si le contenu du fichier n'a pas changé depuis la dernière version, aucune version n'est créée (`Catalog files unchanged: no new version`). Seules les 3 dernières versions sont gardées.
- Si la génération échoue, l'import reste réussi et la commande se termine en erreur : le téléphone garde la version précédente.

Cet import enregistre aussi l'empreinte des fichiers : l'import automatique suivant ne réimporte pas les mêmes fichiers.

Avec le jar autonome : `java -cp mici-server-all.jar fr.univnantes.iut.info.mici.server.plugins.CatalogImportCommandKt <dossier> <date>`, avec les mêmes variables d'environnement que le serveur (celles de `.env`).

## Commandes Gradle

| Commande | Effet |
|---|---|
| `./gradlew build` | Compile le projet, lance les tests et la vérification complète du code (`kotlinLint`) |
| `./gradlew test` | Lance les tests, puis le rapport de couverture (`build/reports/jacoco/test/html/index.html`) |
| `./gradlew run` | Lance le serveur avec les variables de `.env` (la base doit déjà tourner) ; documentation de l'API sur `http://localhost:8080/swagger` |
| `./gradlew importCatalog --args="<dossier> <date>"` | Importe à la main des fichiers de la BDPM dans la base de `.env` ; le serveur, lui, les importe tout seul (voir [Importer le catalogue](#importer-le-catalogue)) |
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
| `RATE_LIMIT_REQUESTS` / `RATE_LIMIT_REQUESTS_WINDOW_SECONDS` | Requêtes légères (manifeste) permises par adresse IP et durée de la fenêtre en secondes : 60 par 60 s par défaut (voir [Routes](docs/api-catalog.md#routes)) |
| `RATE_LIMIT_DOWNLOADS` / `RATE_LIMIT_DOWNLOADS_WINDOW_SECONDS` | Téléchargements de fichiers du catalogue permis par adresse IP et durée de la fenêtre : 10 par 60 s par défaut |
| `CATALOG_FILES_DIR` | Dossier des fichiers du catalogue téléchargés par le téléphone, créé s'il manque : `./catalog-files` par défaut (ignoré par Git) |
| `TRUSTED_PROXY` | `true` seulement derrière le reverse proxy : l'adresse IP est alors lue dans `X-Forwarded-For` (`false` par défaut) |
| `CATALOG_REFRESH_ENABLED` | **Obligatoire**, sans valeur par défaut : `true` pour que le serveur importe la BDPM tout seul (serveur déployé), `false` en dev, pour ne pas la retélécharger à chaque démarrage (voir [Importer le catalogue](#importer-le-catalogue)) |
| `CATALOG_REFRESH_INTERVAL` | Temps entre deux mises à jour du catalogue, écrit comme `24h` ou `1d` : au moins 1 heure, 24 heures par défaut |

## Documentation

[Documentation du code (version de dev)](https://mici-server-e18b17.univ-nantes.io/) : la KDoc publiée sur GitLab Pages à chaque fusion dans `dev` qui touche le code.

| Fichier | Contenu |
|---|---|
| [docs/code-quality.md](docs/code-quality.md) | ktlint, detekt, Konsist, KDoc et Dokka, les trois niveaux de contrôle, lire et corriger une erreur |
| [docs/testing.md](docs/testing.md) | Tests d'intégration sur `postgres-test`, tester une route, tests de mutation |
| [docs/ci.md](docs/ci.md) | Jobs du pipeline, failles des dépendances, résultats dans une merge request, versions et releases |
| [docs/architecture.md](docs/architecture.md) | Tranches et couches, règles d'architecture, ajouter une règle, une tranche ou un cas d'usage |
| [docs/database.md](docs/database.md) | Lancer la base, ajouter une migration, accéder aux données |
| [docs/api-docs.md](docs/api-docs.md) | Swagger et spécification OpenAPI, documenter une route, ce que vérifient les tests |
| [docs/stack.md](docs/stack.md) | Outils et bibliothèques du serveur |
| [docs/data-model.md](docs/data-model.md) | Modèle des données gardées par le serveur |
| [docs/api-catalog.md](docs/api-catalog.md) | API du catalogue de médicaments : fichiers publiés, routes, recherche sur le téléphone |

## Contribuer

Les règles de l'équipe (tickets, branches, commits, MR) sont dans le [guide de contribution](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/gitlab-profile/-/blob/main/CONTRIBUTING.md).
