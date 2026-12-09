# Base de données

Le serveur utilise PostgreSQL 18.6, avec Exposed en JDBC, un pool HikariCP et des migrations Flyway. La connexion et les migrations sont configurées dans `plugins/Database.kt`.

## Lancer la base et le serveur

```bash
docker compose up -d       # PostgreSQL, données conservées entre deux lancements (volume postgres-data)
docker compose ps          # STATUS : healthy
./gradlew run              # lit .env ; ou ./scripts/runServer.sh, qui lance la base et le serveur
```

- Le serveur lit `DB_URL`, `DB_USER` et `DB_PASSWORD` dans l'environnement (voir [Variables d'environnement](../README.md#variables-denvironnement)). Aucun identifiant n'est écrit dans le code.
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

## Ajouter une migration

Les migrations sont des scripts SQL dans `src/main/resources/db/migration`, appliqués au démarrage dans l'ordre de leur numéro. Il n'y en a pas encore : la première vraie table sera `V1`. Tant qu'il n'y en a aucune, Flyway affiche « No migrations found », ce qui est normal.

- Nom : `V<numéro>__<description>.sql`, avec deux tirets bas, par exemple `V1__create_drug.sql`, puis `V2__add_drug_atc_code.sql`.
- Un numéro de plus que la dernière migration de `dev`. Si deux merge requests prennent le même numéro, la seconde renumérote la sienne avant le merge.

**Règles, pour des mises à jour sans coupure :**

- **Un fichier mergé n'est jamais modifié.** Flyway garde l'empreinte de chaque migration appliquée et refuse de démarrer si un fichier a changé. Pour corriger, on ajoute une nouvelle migration.
- **On ajoute avant de supprimer.** Pendant une mise à jour, l'ancienne et la nouvelle version du serveur tournent sur la même base. Pour renommer ou supprimer une colonne : une migration ajoute la nouvelle colonne, le code utilise la nouvelle colonne, puis une migration d'une version suivante supprime l'ancienne.
- **Flyway ne peut jamais effacer la base** : `cleanDisabled(true)` dans `plugins/Database.kt`. Seuls les tests d'intégration effacent leur propre base.

## Accéder aux données

- L'interface `XxxRepository` est dans `domain`. Son implémentation Exposed (DSL : `selectAll`, `insert`...) et la table sont dans le package `infrastructure` de la tranche (voir [Ajouter une tranche](architecture.md#ajouter-une-tranche)).
- Le repository reçoit `database.exposed`, le `Database` d'Exposed, depuis `plugins/Routing.kt`. Il ne reçoit jamais `AppDatabase`, qui est dans `plugins/` (règle 16).
- Un repository ouvre ses transactions uniquement avec `database.query { ... }` (`shared/infrastructure/Transactions.kt`) : JDBC bloque son thread, et `query` l'exécute hors des threads de Ktor. Il ne faut jamais appeler `transaction { ... }` directement.
- Deux règles d'architecture le vérifient (règles 17 et 18, voir [Règles vérifiées](architecture.md#règles-vérifiées)).
