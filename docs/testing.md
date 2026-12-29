# Tests

## Lancer les tests d'intégration

Les tests d'intégration (`src/integrationTest`) tournent sur une vraie base, séparée de celle de développement : `postgres-test`, sur le port 5433, en mémoire, vidée avant chaque test. Chaque JVM de test travaille dans son propre schéma (`test_<pid>`) : les processus parallèles de PIT ne vident jamais les tables d'un autre. Ces schémas restent jusqu'à l'arrêt de `postgres-test`.

```bash
docker compose up -d postgres-test
./gradlew integrationTest
```

- Ils ne sont lancés ni par `./gradlew test` ou `build`, ni par les hooks : tout le reste fonctionne sans base, sauf `./gradlew pitest` (voir [Tests de mutation](#tests-de-mutation)). Les tests unitaires reçoivent une base injoignable (`unreachableDatabase()`), qu'ils ne contactent jamais, sauf pour vérifier le `503` de `/_health`.
- Ils vérifient que les migrations s'appliquent et se valident sur une base vide, que le serveur démarre avec sa base (`/_health` répond 200), et que `query` s'exécute hors du thread appelant. Pour le catalogue (`catalog/infrastructure`), les tables Exposed écrivent et relisent chaque table des migrations, et chaque contrainte (`CHECK`, unicité, clé étrangère, aucun `ON DELETE CASCADE`) refuse une valeur invalide ; les triggers `updated_at` et les index trigramme sont aussi vérifiés.
- Dans le pipeline, les jobs `integration-test` et `mutation` les lancent avec un PostgreSQL démarré comme service du job (job caché `.postgres-test` de `.gitlab-ci.yml`).
- `TEST_DB_URL`, `TEST_DB_USER` et `TEST_DB_PASSWORD` sont à définir seulement en CI ; en local, les valeurs par défaut visent `postgres-test`. Ne jamais les faire pointer vers la base de développement : chaque test l'effacerait.
- Si `postgres-test` est éteint, les tests échouent avec `Cannot reach the test database at ... Is postgres-test started? docker compose up -d postgres-test`. Pour l'arrêter : `docker compose --profile test down` (un simple `docker compose down` ne l'arrête pas).

## Tester une route

Les tests de route utilisent `testApplication` de Ktor. Ils installent les plugins dont les routes ont besoin (`configureSerialization`, `configureStatusPages`) et montent la tranche comme `plugins/Routing.kt`, avec un faux repository en mémoire écrit dans le test. Exemple pour la route du manifeste :

```kotlin
testApplication {
    application {
        configureSerialization()
        configureStatusPages()
        routing {
            catalogManifestRoute(getCatalogManifest = GetCatalogManifest(FakeCatalogFiles()))
        }
    }
    val response = client.get("/catalog/v1/manifest")
    assertEquals(expected = HttpStatusCode.OK, actual = response.status)
}
```

Voir aussi `src/test/kotlin/fr/univnantes/iut/info/mici/server/ServerTest.kt`, qui teste `/_health` de la même façon.

## Tests de mutation

PIT modifie le code (chaque modification est un mutant) et relance les tests unitaires et d'intégration sur chaque mutant : un mutant qu'aucun test ne fait échouer révèle un test manquant. Les classes de `plugins/` ne sont pas mutées, ni les lignes qui appellent `kotlin.ResultKt` (vérifications ajoutées par le compilateur dans les fonctions `suspend`) ou `io.ktor.openapi` (description des routes, que `ApiDocsTest` vérifie).

```bash
docker compose up -d postgres-test
./gradlew pitest
```

Le rapport est dans `build/reports/pitest/index.html`. Si `postgres-test` est éteint, la tâche échoue avant toute mutation : PIT refuse de muter quand des tests échouent déjà.

| Seuil | Valeur | Mesure en local (17/12/2026) | Mesure dans le job `mutation` (17/12/2026) |
|---|---|---|---|
| `mutationThreshold` : score de mutation, mutants tués sur tous les mutants | 85 % | 92,0 % (344 sur 374) | 87,7 % (328 sur 374) |
| `testStrengthThreshold` : force des tests, mutants tués sur les mutants exécutés par au moins un test | 85 % | 94,0 % (344 sur 366) | 89,6 % (328 sur 366) |

Les deux mesures portent sur le même code. L'écart vient des tests d'intégration : les processus de PIT tournent en parallèle sur la même base `postgres-test`, donc un test peut voir les données écrites par un autre. Un même mutant peut alors être tué dans un run et survivre dans un autre, dans les deux sens. Le seuil se règle donc sur la mesure la plus basse, celle du job `mutation`. Les seuils valent ceux de mici_client.

Sous un seuil, `./gradlew pitest` échoue (`Mutation score of <score> is below threshold of 85`), comme le job `mutation` et donc le pipeline de la merge request. Les seuils sont dans le bloc `pitest` de `build.gradle.kts`.

La plupart des mutants qui survivent viennent du code généré par Kotlin (sérialiseurs, coroutines) ou inliné par Ktor : ils ne révèlent aucun test manquant, mais ils comptent dans le score.

Pour changer un seuil :

- un seuil vaut le multiple de 5 juste en dessous de la plus basse des deux mesures ;
- il monte quand les tests progressent ;
- il ne baisse qu'avec la raison écrite dans la merge request.

PIT lance au plus 8 processus en parallèle : chacun peut ouvrir 12 connexions à `postgres-test` (pool Hikari de 10, Flyway, `/_health`), et PostgreSQL en accepte 100. Pour en lancer plus, il faut d'abord augmenter `max_connections` de PostgreSQL ou réduire le pool.
