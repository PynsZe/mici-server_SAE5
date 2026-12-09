# Architecture du serveur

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
   - la migration qui crée la table, `src/main/resources/db/migration/V<n>__create_drug.sql` (voir [Ajouter une migration](../README.md#ajouter-une-migration)) ;
   - la table Exposed, `object DrugTable : Table("drug")`, dans `catalog/infrastructure` ;
   - `ExposedDrugRepository(database: Database) : DrugRepository`, dans le même package : il reçoit le `Database` d'Exposed et écrit ses requêtes avec le DSL d'Exposed dans `database.query { ... }` ;
   - ses tests dans `src/integrationTest`, sur le même package.
4. **application** : une classe par action (`ListDrugs`, `FindDrug`), qui reçoit le repository dans son constructeur et expose une seule fonction publique, `operator fun invoke(...)`.
5. **api** :
   - `DrugResponse` (`@Serializable`), et la conversion `fun Drug.toResponse()` ;
   - si une route reçoit un corps : `XxxRequest` (`@Serializable`) et `fun RequestValidationConfig.catalogValidation()`, qui refuse les requêtes invalides (réponse 400) ;
   - `fun Route.catalogRoutes(listDrugs: ListDrugs, findDrug: FindDrug)`.
6. **Documenter les routes** : au-dessus de chaque route, un résumé, `OperationId:` (le nom du cas d'usage), `Tag: catalog` et une ligne `Response:` par code d'erreur (voir [Documenter une route](../README.md#documenter-une-route)).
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

Dans `application/` de la tranche, créer une classe nommée par l'action (`DeleteTreatment`). Elle reçoit le repository dans son constructeur et n'a qu'une fonction publique, `operator fun invoke(...)` ; les autres fonctions sont privées. Si le cas d'usage a besoin d'une nouvelle opération de stockage, l'ajouter à l'interface `XxxRepository` du domaine, puis à son implémentation. Le créer dans le bloc de la tranche dans `plugins/Routing.kt`, le passer à la fonction de routes, puis l'appeler depuis la route : `deleteTreatment(id)`. Si le cas d'usage a sa propre route, la documenter (voir [Documenter une route](../README.md#documenter-une-route)).
