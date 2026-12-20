# Pipeline et releases

## Pipeline

Le pipeline GitLab (`.gitlab-ci.yml`) tourne sur chaque merge request, sur `dev` et `main` après un merge, et chaque semaine sur `dev` (pipeline planifié). Une merge request ne peut être fusionnée que si son pipeline réussit.

Les jobs `commit-lint`, `secret-detection` et `lint`, le modèle `.mici-gradle` des jobs Gradle, le modèle `.mici-mutation` du job `mutation` les modèles `.mici-docs` et `.mici-pages` des jobs `docs` et `pages`, et les jobs `dependency-lockfiles`, `dependency-scan` et `dependency-issues` viennent des composants partagés de [mici_ci](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci), inclus en version exacte dans `.gitlab-ci.yml`.

| Étape | Job | Ce qu'il vérifie |
|---|---|---|
| `check` | `commit-lint` | Le format des messages de commit (composant `commit-lint` de mici_ci) |
| `check` | `secret-detection` | Aucun secret ni fichier de clés dans les commits de la merge request (composant `secret-detection` de mici_ci) |
| `check` | `lint` | Le formatage, l'analyse statique et l'architecture du code Kotlin (ktlint, detekt, Konsist), voir [Qualité du code](code-quality.md#qualité-du-code) |
| `check` | `code-quality` | Après `lint`, même en échec : met les problèmes de ktlint et detekt dans le widget « Code Quality » de la merge request ; ne bloque jamais la merge request |
| `check` | `dependency-lockfiles` | Sur `dev`, dans le pipeline planifié et dans les merge requests qui changent un fichier de versions : écrit les versions résolues des dépendances livrées, celles du jar du serveur (`runtimeClasspath`) |
| `check` | `dependency-scan` | Après `dependency-lockfiles` : aucune faille connue dans ces versions (Trivy), voir [Failles des dépendances](#failles-des-dépendances) |
| `check` | `dependency-issues` | Dans le pipeline planifié seulement, quand `dependency-scan` échoue : ouvre ou met à jour un ticket par bibliothèque vulnérable, voir [Failles des dépendances](#failles-des-dépendances) |
| `build` | `build` | Le projet et les tests compilent |
| `build` | `docs` | La documentation HTML du code se génère sans avertissement (Dokka), voir [Documentation du code](code-quality.md#documentation-du-code) |
| `build` | `pages` | Sur `dev` seulement, après `docs` : publie sa documentation sur GitLab Pages ([version de dev](https://mici-server-e18b17.univ-nantes.io/)), sans relancer Gradle |
| `test` | `test` | Les tests JUnit passent ; mesure aussi la couverture de code (JaCoCo) |
| `test` | `integration-test` | Les tests d'intégration passent, sur un PostgreSQL démarré comme service du job |
| `test` | `mutation` | La qualité des tests, avec les tests de mutation (PIT, composant `mutation` de mici_ci) : échoue sous les seuils, voir [Tests de mutation](testing.md#tests-de-mutation) |

- `commit-lint`, `secret-detection`, `lint`, `build` et `docs` démarrent en même temps. `test`, `integration-test` et `mutation` démarrent dès que `build` a réussi, sans attendre `lint` ni `docs`, et réutilisent sa compilation grâce au cache de build Gradle (tâches `FROM-CACHE` dans le log). Si le code ne compile pas, aucun des trois ne tourne.
- Sur `main`, `publish` attend `lint`, `docs`, `test` et `integration-test` : une release ne part jamais avec un contrôle en échec.
- Les jobs Gradle, et `pages`, ne tournent pas quand une merge request ou un merge dans `dev` ne modifie que la documentation. Pour obtenir les mêmes résultats en local, voir les [commandes Gradle](../README.md#commandes-gradle).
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
- **Spécification OpenAPI** : `build/openapi/openapi.json`, dans les artefacts du job `test` (voir [Documentation de l'API](api-docs.md#documentation-de-lapi)).
- **Rapport PIT** : le lien « Rapport PIT », dans les artefacts exposés, ouvre le rapport des mutations.
- **Documentation du code** : le lien « Documentation KDoc », dans les artefacts exposés, gardé une semaine ; ouvrir `index.html`.

## Versions et releases

Les releases et les hotfix viennent du composant `release` de mici_ci : boutons `release:start` et `hotfix:start`, version, notes, tag et MR de retour sont décrits dans [son README](https://gitlab.univ-nantes.fr/but-info-etu/info3/e2627/sae5/eq1-2/mici_ci#composant-release). En local, Gradle utilise la version par défaut de `gradle.properties` (`0.0.0-SNAPSHOT`).

Le serveur y ajoute le job `publish` : une fois `lint`, `docs` et les tests passés, il publie le jar autonome dans le registre de paquets du projet, sauf s'il y est déjà, et la release affiche son lien. Si l'un d'eux échoue sur `main`, il n'y a ni jar ni release.
