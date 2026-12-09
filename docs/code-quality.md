# Qualité du code

Le code Kotlin est formaté par [ktlint](https://pinterest.github.io/ktlint/) et analysé par [detekt](https://detekt.dev/). Son architecture est vérifiée par [Konsist](https://docs.konsist.lemonappdev.com/) (voir [Architecture](architecture.md#architecture)). Le code appelé depuis un autre fichier est documenté en KDoc (voir [Documentation du code](#documentation-du-code)). Aucun problème n'est toléré : le moindre écart bloque le commit, le push ou le pipeline.

## Règles

| Fichier | Contenu |
|---|---|
| `.editorconfig` | Règles de tous les fichiers (UTF-8, fins de ligne LF, indentation, espaces en fin de ligne, saut de ligne final) ; pour Kotlin, style `intellij_idea` de ktlint et lignes de 120 caractères au plus |
| `config/detekt/detekt.yml` | Toutes les règles detekt sont actives, sauf les exceptions listées avec leur raison |
| `.gitattributes` | Fins de ligne LF dans le dépôt, quel que soit le réglage `core.autocrlf` de chacun |
| `build.gradle.kts` | Un avertissement du compilateur Kotlin fait échouer le build |
| `config/dokka/` | Documentation HTML (Dokka) : description du module et des paquets (`Module.md`), style (`mici.css`) et listes de paquets des bibliothèques liées |

Les versions des outils sont fixées dans `gradle/libs.versions.toml`.

## Trois niveaux de contrôle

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

## Documentation du code

Toute classe ou fonction appelée depuis un autre fichier a une KDoc, qui permet de l'utiliser sans lire son code. Le code `private`, les tests et le code généré n'en ont pas. Une fonction `override` n'en a pas non plus : elle reprend celle de son interface, dans IntelliJ comme dans la documentation HTML.

| Couche | KDoc attendue |
|---|---|
| `domain`, `application` | Complète sur tout ce qui est public : un résumé, puis `@property` pour chaque `val` du constructeur, `@param` pour chaque autre paramètre, `@return` si le résultat n'est pas `Unit`, `@throws` pour chaque exception prévue |
| `api` | Sur chaque `XxxRequest` et `XxxResponse` : ce qu'elle représente, avec un `@property` par `val`. Complète sur les fonctions publiques (`toResponse`, `xxxRoutes`, `xxxValidation`). Les commentaires `//` au-dessus des routes restent : le générateur OpenAPI les lit, voir [Documenter une route](../README.md#documenter-une-route) |
| `infrastructure`, `shared` | Sur chaque classe publique : ce qu'elle implémente et ce qu'elle a de particulier. Complète sur les fonctions publiques qui ne viennent pas d'une interface |
| `plugins` | Une ou deux phrases par déclaration publique (une fonction `configureXxx`, `connectDatabase`...). Une classe dont le constructeur a des paramètres les décrit avec `@property` ou `@param` (`AppDatabase`, `DatabaseSettings`) |

Les KDoc s'écrivent en anglais, courtes : elles disent ce que la classe garantit ou ce que la fonction fait de particulier, sans répéter son nom. Dès qu'une KDoc a un `@param`, elle en a un pour chaque paramètre.

| Qui vérifie | Quoi |
|---|---|
| detekt (`UndocumentedPublicClass`, `UndocumentedPublicFunction`, `UndocumentedPublicProperty`) | Chaque classe, fonction et propriété publique de `src/main/kotlin` a une KDoc, `plugins` compris, `override` exceptées |
| detekt (`OutdatedDocumentation`) | Les `@param` et `@property` d'une KDoc correspondent aux paramètres, dès qu'elle en a un, dans tout le code |
| Konsist, règle 29 | Dans `domain` et `application`, chaque paramètre a son `@param` ou `@property`, le résultat son `@return`, et une fonction à corps expression écrit son type de retour, voir [Règles vérifiées](architecture.md#règles-vérifiées) |
| Konsist, règle 30 | Chaque paquet a sa description dans `config/dokka/Module.md` |
| La relecture | Ce que dit la KDoc : une garantie utile, pas le nom de la classe reformulé |

Une fonction à corps expression écrit son type de retour (`fun random(): TreatmentId = ...`) : Konsist ne lit pas un type inféré, et refuserait alors un `@return`.

Un exemple par couche :

```kotlin
// domain : résumé, @property, @throws
/**
 * Treatment of the demonstration slice; a valid instance always has a name.
 *
 * @property id identifies the treatment.
 * @property name name of the treatment, never blank.
 * @throws IllegalArgumentException if [name] is blank.
 */
data class Treatment(val id: TreatmentId, val name: String)

// application : @param, @return et @throws de invoke
/**
 * Creates the treatment, then saves it.
 *
 * @param name name of the treatment, not blank.
 * @return the saved treatment, with its new id.
 * @throws IllegalArgumentException if [name] is blank; nothing is saved then.
 */
operator fun invoke(name: String): Treatment

// api : un @property par val, et une fonction de conversion complète
/**
 * A treatment as the API returns it.
 *
 * @property id id of the treatment, as a UUID string.
 * @property name name of the treatment.
 */
@Serializable
data class TreatmentResponse(val id: String, val name: String)

// infrastructure : la classe seulement, ses override reprennent la KDoc de TreatmentRepository
/**
 * [TreatmentRepository] in memory, safe to share between threads, which keeps the treatments in the order they were
 * saved and replaces the one with the same id. Temporary: replaced by an Exposed implementation once the database is
 * set up.
 */
class InMemoryTreatmentRepository : TreatmentRepository

// shared : KDoc complète d'une fonction qui ne vient pas d'une interface
/**
 * Runs [block] in a transaction of this database, outside the threads of Ktor since JDBC blocks. ...
 *
 * @param T result of the block.
 * @param dispatcher threads that run the transaction, Dispatchers.IO by default.
 * @param block queries of the transaction, committed when it returns and rolled back when it throws.
 * @return the result of [block].
 */
suspend fun <T> Database.query(dispatcher: CoroutineDispatcher = Dispatchers.IO, block: JdbcTransaction.() -> T): T

// plugins : une phrase
/** Installs the validation of the request bodies; each slice adds its own rules here. */
fun Application.configureRequestValidation()
```

**Documentation HTML.** `./gradlew dokkaGenerate` la produit avec [Dokka](https://kotlinlang.org/docs/dokka-introduction.html) dans `build/dokka/html/` : ouvrir `build/dokka/html/index.html` dans un navigateur. Dans une merge request : « Voir les artefacts exposés » > **Documentation KDoc**, produite par le job `docs` et gardée une semaine.

- En CI, l'en-tête affiche la branche et le commit de la documentation (variable `DOCS_VERSION`, posée par le job `docs`) ; en local, la version de Gradle, `0.0.0-SNAPSHOT`.
- La dernière documentation de `dev` se télécharge en archive : [documentation de dev](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_server/-/jobs/artifacts/dev/download?job=docs). Dézipper, puis ouvrir `build/dokka/html/index.html`. GitLab garde les artefacts du dernier pipeline réussi, même après une semaine.
- Le job `pages` publie aussi la documentation de `dev` sur GitLab Pages, réservée aux membres du projet. Pour l'instant, le site ne s'ouvre pas : la connexion échoue (« The redirect URI included is not valid »), à cause d'un réglage de l'instance GitLab de l'université, que le projet ne peut pas corriger. En attendant, utiliser l'archive ci-dessus.
- Un avertissement Dokka (type introuvable, lien `[Xxx]` cassé) fait échouer la tâche, et donc le job `docs`.
- `config/dokka/Module.md` décrit le module et chaque paquet en une ou deux phrases, sans lister les classes : Dokka le fait. Un nouveau paquet y ajoute son titre `# Package <nom>` (règle 30).
- `config/dokka/mici.css` applique les couleurs de MICI, garde un contraste d'au moins 4,5:1 dans les thèmes clair et sombre, et affiche une seule fois les descriptions de `Module.md`. C'est le même fichier que celui de mici_client : un changement se fait dans les deux dépôts. Ses règles visent des classes internes de Dokka 2.3.0 : à revérifier, en clair et en sombre, à chaque mise à jour de Dokka. Celles qui masquent les onglets de plateformes n'ont pas d'effet ici, le serveur n'ayant qu'une plateforme.
- Les types de la bibliothèque standard, du JDK 21, de Ktor, de kotlinx.coroutines, de kotlinx.serialization et d'Exposed renvoient vers leur documentation en ligne. Les listes de paquets de ces documentations sont gardées dans `config/dokka/package-lists/` : la génération ne télécharge rien, car un téléchargement raté retirerait les liens sans erreur. Après une montée de version majeure de Ktor, d'Exposed ou de kotlinx, on retélécharge la liste (par exemple `curl -sL https://api.ktor.io/package-list -o config/dokka/package-lists/ktor`) ; pour lier une nouvelle bibliothèque, on ajoute sa liste et une ligne à `dokkaDocumentationLinks` dans `build.gradle.kts`.

## Lire et corriger une erreur

Chaque problème est affiché avec le fichier, la ligne, la colonne, le message et la règle : entre parenthèses pour ktlint, entre crochets pour detekt.

| Commande | Effet |
|---|---|
| `./gradlew ktlintFormat` | Corrige le formatage (ce que ktlint ne sait pas corriger reste affiché) |
| `./gradlew ktlintCheck` | Vérifie le formatage sans rien modifier |
| `./gradlew detekt` | Analyse rapide, sans résolution de types (celle du pre-commit) |
| `./gradlew konsistTest` | Règles d'architecture seules (le message d'échec donne la règle, les fichiers et la correction) |
| `./gradlew kotlinLint` | Vérification complète, identique à la CI ; rapports detekt dans `build/reports/detekt/` |

Les problèmes detekt se corrigent à la main ; chaque règle est expliquée dans la [documentation detekt](https://detekt.dev/docs/rules/).

## IntelliJ

- **Settings > Tools > Actions on Save** : cocher **Reformat code** (et **Optimize imports**). IntelliJ lit `.editorconfig` : son formatage suit les mêmes règles que ktlint.
- Plugins optionnels : **Ktlint** (erreurs ktlint affichées et corrigées pendant la saisie) et **Detekt** (problèmes detekt dans l'éditeur, avec le fichier `config/detekt/detekt.yml`). Ils embarquent leur propre version des outils : en cas de différence, `./gradlew kotlinLint` fait foi.

## Problème connu : erreur ktlint d'un fichier supprimé

Si la seule modification depuis la dernière vérification est la suppression d'un fichier qui avait des erreurs, ktlint continue de les signaler (défaut du plugin ktlint-gradle 14.2.0). Pour repartir de zéro : `./gradlew ktlintCheck --rerun-tasks`. La CI n'est pas concernée.
