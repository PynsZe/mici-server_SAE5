# Documentation de l'API

La spécification OpenAPI est **générée à partir du code** par le plugin de compilation de Ktor : aucun fichier OpenAPI n'est écrit à la main.

| Adresse (serveur local) | Contenu |
|---|---|
| `http://localhost:8080/swagger` | Page Swagger UI : la liste des routes, leurs formats, et un bouton pour les essayer |
| `http://localhost:8080/swagger/openapi.json` | Spécification OpenAPI 3.1, en JSON |

- La page charge Swagger UI depuis `unpkg.com` : le navigateur qui l'ouvre doit avoir accès à Internet. Le fichier `openapi.json` n'en a pas besoin.
- Le titre de la spécification est le nom du projet (`mici-server`). Sa version est celle de Gradle : `0.0.0-SNAPSHOT` en local et dans les merge requests ; dans le jar publié par une release, la version de cette release.
- La page et le fichier sont activés par défaut. `API_DOCS_ENABLED=false` les désactive : les deux adresses répondent alors 404.
- Les routes techniques (`/_health` et les adresses de la documentation elle-même) n'apparaissent pas dans la spécification. Elles sont listées dans `plugins/ApiDocs.kt` (`TECHNICAL_PATHS`).

## Télécharger la spécification depuis le pipeline

Le job `test` publie `build/openapi/openapi.json` dans ses artefacts, conservés une semaine : sur la page du job, **Browse** puis `build/openapi/openapi.json`, ou **Download** pour l'archive complète.

La dernière spécification de `dev` est toujours à la même adresse:

```
https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/jobs/artifacts/dev/raw/build/openapi/openapi.json?job=test
```

Ce lien suit le dernier pipeline réussi de `dev`. GitLab garde les artefacts de ce pipeline au-delà de la semaine. Si ce pipeline n'a pas lancé le job `test` (merge qui ne modifie que la documentation), le lien répond 404 jusqu'au prochain pipeline de `dev` qui le lance.

## Documenter une route

Le plugin déduit seul du code : la méthode, le chemin, les paramètres de chemin, le corps de la requête (`call.receive<XxxRequest>()`), la réponse nominale et son corps (`call.respond(...)`), et les schémas JSON des classes `@Serializable` `XxxRequest` et `XxxResponse`.

Le reste s'écrit en commentaires `//`, juste au-dessus de la route, dans le package `api` de la tranche. Exemple pour les routes du catalogue décrites dans [api-catalog.md](api-catalog.md#routes) :

```kotlin
route("/catalog/v1") {
    // Lists the published catalog files, with their version.
    // OperationId: getCatalogManifest
    // Tag: catalog
    // Response: 503 text/plain No catalog file is generated yet.
    get("/manifest") {
        call.respond(getCatalogManifest().toResponse())
    }

    // Downloads one published catalog file.
    // OperationId: downloadCatalogFile
    // Tag: catalog
    // Response: 404 text/plain The name is not a published file.
    get("/files/{fileName}") {
        call.respondFile(downloadCatalogFile(call.parameters.getOrFail("fileName")))
    }
}
```

| Ligne | Rôle |
|---|---|
| Première ligne | Résumé de la route, une phrase en anglais |
| `OperationId:` | Nom unique de l'opération, celui du cas d'usage (`getCatalogManifest`, `downloadCatalogFile`) : c'est le nom de la fonction que générera le code d'appel de mici_client |
| `Tag:` | Nom de la tranche : regroupe ses routes dans la page Swagger |
| `Response:` | Une ligne par code d'erreur : `Response: <code> <type de contenu> <raison>` |

- **Exception à la règle des commentaires** : ces commentaires font plusieurs lignes et décrivent ce que fait la route. C'est permis uniquement pour eux, dans `api/`, car le plugin les lit pour produire la spécification.
- Utiliser `//` : ktlint refuse un commentaire `/** */` à l'intérieur d'une fonction.
- Écrire une ligne `Response:` par code. La forme en liste (`Responses:` puis `- 400 ...`) n'est pas reconnue par le plugin.

Pour vérifier : `./gradlew run`, puis ouvrir `http://localhost:8080/swagger`. Ou lancer `./gradlew test`.

## Ce que vérifient les tests

`ApiDocsTest` vérifie la spécification de toute l'application, sans citer de tranche : une nouvelle tranche est couverte sans test à écrire.

- **Complétude** : il parcourt l'arbre de routage de l'application complète. Chaque route (méthode et chemin), sauf les routes techniques listées dans le test, doit être dans la spécification avec un résumé, un `Tag:` et un `OperationId:`. Sinon, le test échoue et liste les routes à documenter :

  ```
  Routes not documented in the OpenAPI specification:
    GET /catalog/v1/manifest: missing summary, Tag, OperationId
    GET /catalog/v1/files/{fileName}: missing Tag, OperationId
  ```

- **Contenu** : chaque opération annonce au moins une réponse de succès (2xx) ; chaque corps JSON, de requête ou de réponse, a un schéma non vide (un objet avec ses propriétés, une liste de tels objets, ou un type simple) ; chaque erreur 4xx documentée a une description. Sinon, le test liste les opérations fautives :

  ```
  Incomplete operations in the OpenAPI specification:
    GET /catalog/v1/files/{fileName}: response 404: no description
    GET /catalog/v1/manifest: response 200: empty JSON schema
  ```

- Il vérifie aussi que les routes techniques sont absentes de la spécification, que `API_DOCS_ENABLED=false` donne 404, et il écrit `build/openapi/openapi.json` pour la CI.
