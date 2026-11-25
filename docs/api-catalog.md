# API du catalogue de médicaments

Ce document décrit comment l'application obtient le catalogue de médicaments : la décision QO-3, les tailles mesurées, les routes du serveur, le format des fichiers et la mise à jour. Le modèle des tables du serveur est dans [data-model.md](data-model.md).

## Décision QO-3 : le catalogue est téléchargé sur le téléphone

Le sujet de la SAE tranche :

> « En termes de RGPD, les données personnelles doivent rester sur le smartphone (pas d'envoi sur serveur), donc traitement local autant que possible. »

Et dans la FAQ du sujet :

> « Est-ce que les données peuvent transiter sur un serveur ? Non dès lors que ce sont des données qui peuvent être identifiables. Tout doit être géré au maximum sur le smartphone avec les contraintes liées à la notion de DM. »

Un nom de médicament cherché, envoyé avec l'adresse IP du téléphone, est identifiable : l'adresse IP est une donnée personnelle (RGPD, considérant 30 ; CJUE, *Breyer*, C-582/14, 2016), et un médicament cherché peut révéler une maladie, donc une donnée de santé (RGPD art. 9 ; CJUE, *Lindenapotheke*, C-21/23, 2024). Ne pas conserver la requête n'y change rien : la recevoir est déjà un traitement (RGPD art. 4(2)).

| Option | Décision |
|---|---|
| (a) Le téléphone télécharge le catalogue et cherche en local | **Retenue** : aucune recherche ne quitte le téléphone, et la recherche marche hors ligne (CDC 1.3) |
| (b) Une requête au serveur par recherche | Écartée : le terme cherché transite avec l'adresse IP |
| (c) Une requête au serveur par recherche, sans compte, sans jeton et sans log | Écartée : l'adresse IP transite quand même avec le terme ; l'absence de log n'est pas vérifiable par le patient, et les journaux du proxy et de l'hébergeur ne dépendent pas de l'équipe |

Conséquences :

- Le serveur n'a pas de route de recherche. La recherche, l'autocomplétion, les prix, les génériques et l'alerte « médicament retiré » (QO-5) se font sur le téléphone.
- Ce que le serveur voit : l'adresse IP et l'heure d'une vérification de mise à jour ou d'un téléchargement, et le numéro de version du catalogue du téléphone. Il voit donc qu'une adresse IP utilise l'application MICI, mais jamais quel médicament. L'écran « Confidentialité » (CDC 2.7) le dit tel quel.
- L'application n'envoie jamais la liste des médicaments du patient, même pour vérifier qu'ils sont toujours commercialisés : cette comparaison se fait sur le téléphone.
- Les liens vers le site de l'ANSM (ruptures, informations de sécurité) envoient à l'ANSM l'adresse IP et la page du médicament. L'application prévient avant d'ouvrir un de ces liens.

## Sources retenues et tailles mesurées

Mesures du 25/11/2026, sur les fichiers de la BDPM publiés entre le 03/11 et le 25/11/2026. Taille SQLite après `VACUUM`, avec seulement les colonnes de [data-model.md](data-model.md).

| Source | Ce qu'elle apporte | Lignes | Brut | SQLite gardé |
|---|---|---|---|---|
| BDPM : spécialités (`CIS_bdpm.txt`) | Recherche par nom, forme, voie, statut de commercialisation | 15 845 | 3,17 Mo | |
| BDPM : présentations (`CIS_CIP_bdpm.txt`) | Boîtes, prix, taux de remboursement | 20 895 | 4,15 Mo | |
| BDPM : composition (`CIS_COMPO_bdpm.txt`) | Substances (allergies, CDC 2.5), dosages | 32 297 | 2,72 Mo | |
| BDPM : groupes génériques (`CIS_GENER_bdpm.txt`) | Redirection vers les génériques (CDC 2.5) | 10 745 | 1,22 Mo | |
| *Ces 4 fichiers* | | | *11,26 Mo* | |
| Codes ATC (`CIS_MITM.txt`) | Classe thérapeutique, pour 57 % des spécialités commercialisées, dont les traitements courants des MICI | 7 855 | 1,62 Mo | 0,14 Mo |
| ANSM : disponibilité (`CIS_CIP_Dispo_Spec.txt`) | Rupture, tension d'approvisionnement, arrêt de commercialisation, remise à disposition | 725 | 0,16 Mo | 0,19 Mo |

| Fichier publié | Sur le téléphone | Téléchargé (gzip) |
|---|---|---|
| `catalog` (BDPM + ATC + index de recherche) | 17,1 Mo | 7,2 Mo |
| `availability` (ANSM) | 0,19 Mo | 15 ko |

Les spécialités non commercialisées sont gardées : sans elles, l'alerte « médicament retiré » (QO-5) ne pourrait pas reconnaître un médicament déjà enregistré par le patient.

Non retenues en v1 :

- Conditions de prescription (`CIS_CPD_bdpm.txt`, 1,8 Mo en SQLite) : surtout des réserves hospitalières, peu utiles au patient.
- Informations importantes de l'ANSM (`CIS_InfoImportantes.txt`, 3,5 Mo en SQLite) : des liens HTML vers le site de l'ANSM.
- Référentiel unique d'interopérabilité du médicament (RUIM) : non mesuré, son téléchargement demande un compte (voir [Questions ouvertes](#questions-ouvertes)).

### Recherche sur le téléphone

La recherche utilise un index FTS5 avec le tokenizer `trigram` (`remove_diacritics 1`), sur le nom de la spécialité **et** le nom de ses substances. Elle trouve un médicament à partir de n'importe quelle suite d'au moins 3 lettres, sans tenir compte des accents ni de la casse. Pour 1 ou 2 lettres, l'application cherche par début de nom (`LIKE` sur le nom normalisé).

Les substances sont indispensables : aucun nom de spécialité ne contient « mésalazine », « adalimumab » ou « védolizumab ». Avec les substances, ces recherches trouvent 19, 46 et 3 spécialités (PENTASA, HUMIRA, ENTYVIO…). Elles ajoutent 2,4 Mo à l'index (6,4 Mo au lieu de 4,0 Mo).

Le SQLite d'Android 7 (`minSdk = 24`) ne connaît pas ce tokenizer (il demande SQLite 3.34, et `remove_diacritics` 3.45). Le catalogue est donc ouvert avec la bibliothèque SQLCipher déjà embarquée par l'application : sqlcipher-android 4.20.0 contient SQLite 3.54.1, compilé avec `ENABLE_FTS5` (vérifié le 25/11/2026 dans `libsqlcipher.so` pour arm64-v8a, armeabi-v7a et x86_64). Le catalogue est une donnée publique : il n'est pas chiffré, et il est ouvert sans clé, dans un fichier séparé de `mici.db`.

Un index FTS4 par mot serait plus petit, mais il ne trouve un mot qu'à partir de son début : « limumab » ne trouverait pas « adalimumab ».

## Format des fichiers

Chaque fichier est une base SQLite compressée en gzip (`.db.gz`). gzip est décompressé par `java.util.zip` sans nouvelle dépendance ; zstd ferait gagner environ 20 % mais demanderait une bibliothèque native de plus.

Chaque fichier contient une table `catalog_info` :

| Clé | Exemple | Rôle |
|---|---|---|
| `name` | `catalog` | Nom du fichier |
| `format` | `1` | Version du schéma du fichier, aussi dans `PRAGMA user_version` |
| `version` | `42` | Version du contenu |
| `source_updated_on` | `2026-11-20` | Date de mise à jour de la source, affichée dans l'application (licence de réutilisation, QO-5) |
| `generated_at` | `2026-11-21T03:00:00Z` | Date de création du fichier |

Le fichier `catalog` contient `medicinal_product`, `product_presentation`, `substance`, `product_substance`, `generic_group`, `generic_group_member`, `product_atc` et l'index `product_fts`. Le fichier `availability` contient `availability`. Les colonnes reprennent celles de [data-model.md](data-model.md), sans `id` technique : les codes officiels (CIS, CIP13, code de substance) sont les clés.

## Versions

- **Format** (`format`) : le schéma du fichier. Il est dans le chemin des routes (`/catalog/v1/...`). Un changement de schéma crée `v2` ; le serveur publie `v1` et `v2` en même temps, tant qu'une version de l'application qui ne lit que `v1` est encore supportée.
- **Version du contenu** (`version`) : un entier qui augmente à chaque nouveau fichier. C'est l'identifiant de la ligne `catalogue_import` qui l'a produit. Un import qui ne change pas le contenu ne crée pas de nouvelle version.
- Les deux fichiers ont chacun leur version : la disponibilité change presque chaque jour, le reste de la BDPM quelques fois par mois. Le téléphone ne retélécharge que le fichier qui a changé.

## Routes

Les deux routes sont publiques, sans authentification (QO-1, option (a)). Elles ne reçoivent aucun paramètre de requête, aucun cookie et aucun corps.

### `GET /catalog/v1/manifest`

```
// Gives the current version of each catalog file
// OperationId: getCatalogManifest
// Tag: catalog
// Response: 304 Not Modified when If-None-Match matches the current versions
```

Requête : seul en-tête propre à l'application, `If-None-Match`, avec l'`ETag` de la dernière réponse reçue (par exemple `"42-318"`, la version de `catalog` et celle de `availability`). C'est le seul renseignement que le téléphone envoie.

Réponses :

- `304 Not Modified`, sans corps : le téléphone est à jour.
- `200 OK`, avec l'en-tête `ETag: "42-318"` :

```json
{
  "format": 1,
  "files": [
    {
      "name": "catalog",
      "version": 42,
      "sourceUpdatedOn": "2026-11-20",
      "path": "/catalog/v1/files/catalog-42.db.gz",
      "sizeBytes": 7180000,
      "sha256": "…"
    },
    {
      "name": "availability",
      "version": 318,
      "sourceUpdatedOn": "2026-11-03",
      "path": "/catalog/v1/files/availability-318.db.gz",
      "sizeBytes": 15000,
      "sha256": "…"
    }
  ]
}
```

- `503 Service Unavailable` : aucun fichier n'a encore été généré (premier import pas terminé).

### `GET /catalog/v1/files/{fileName}`

```
// Downloads one catalog file
// OperationId: downloadCatalogFile
// Tag: catalog
// Response: 404 Not Found when the version is no longer kept
```

- `200 OK` : le fichier, `Content-Type: application/gzip`, avec `Cache-Control: public, max-age=31536000, immutable` (un nom de fichier ne change jamais de contenu).
- `404 Not Found` : tout nom qui n'est pas dans le manifeste actuel ou dans les versions encore gardées. Le serveur garde les 3 dernières versions de chaque fichier ; le téléphone relit alors le manifeste.

Le serveur n'accepte que les noms de fichiers qu'il a lui-même publiés : il cherche `{fileName}` dans la liste des fichiers gardés et répond `404` pour tout autre nom. Il ne construit jamais un chemin à partir du paramètre : un nom comme `../.env` ou `catalog-42.db.gz/..` reçoit `404`, sans aucun accès au disque. Un test vérifie ces cas.

## Mise à jour depuis l'application

Le catalogue n'est pas livré dans l'APK. Au premier lancement, l'application le télécharge avec un écran « Téléchargement du catalogue… », par les mêmes routes et les mêmes vérifications que les mises à jour ci-dessous.

Au premier lancement sans réseau, ou si le téléchargement échoue, l'application ne bloque pas. Les rappels et le suivi des prises marchent sans catalogue. Seuls les écrans qui en ont besoin (recherche, fiche d'un médicament) affichent « Catalogue pas encore téléchargé » avec un bouton « Réessayer », et l'application retente d'elle-même quand le réseau revient.

1. Au plus une fois par 24 heures, en arrière-plan et seulement avec du réseau, l'application appelle `GET /catalog/v1/manifest` avec `If-None-Match`.
2. Sur `304`, rien à faire. Sur `200`, pour chaque fichier dont la version est plus récente que la sienne, elle télécharge `path`.
3. Elle vérifie la taille et le `sha256`, décompresse dans un fichier temporaire, vérifie `PRAGMA user_version` et `PRAGMA quick_check`, puis remplace l'ancien fichier par un renommage. En cas d'échec à n'importe quelle étape, elle garde l'ancien catalogue et réessaie au prochain passage.
4. L'écran du catalogue affiche `source_updated_on` (« Catalogue mis à jour le 20/11/2026 »).

Ce que la requête ne contient jamais : ni identifiant du téléphone ou de l'installation, ni `X-Request-Id` (le serveur en crée un), ni modèle ou version précise du téléphone dans le `User-Agent` (fixé à `MICI`), ni aucun médicament du patient.

## Côté serveur

- Après chaque import réussi (« Import the BDPM catalog », #32), le serveur génère les fichiers SQLite à partir de PostgreSQL avec le pilote JDBC de SQLite (`org.xerial:sqlite-jdbc`, qui contient FTS5), puis calcule leur `sha256`.
- Les fichiers sont rangés dans le dossier donné par la variable d'environnement `CATALOG_FILES_DIR`, en dehors de la base.
- Aucune des deux routes n'est journalisée avec `CallLogging` ; de toute façon, elles ne reçoivent que des numéros de version.
- Les prix de la BDPM utilisent la virgule à la fois pour les milliers et pour les décimales : `1,466,29` vaut 1 466,29 € (507 présentations le 25/11/2026). Seule la dernière virgule est la décimale.
- L'index trigramme `pg_trgm` de V001 ne sert plus à l'application ; il est gardé pour les recherches de l'équipe dans la base.

## Questions ouvertes

1. **Pour le sponsor : accès au RUIM.** Le référentiel unique d'interopérabilité du médicament (ANS) est téléchargeable en CSV sur le SMT, mais seulement avec un compte affilié au NRC SNOMED CT français. Le sponsor peut-il nous donner un accès ou un fichier ? Sa licence permet-elle de redistribuer une partie de ses données dans l'application ?
2. **Pour le sponsor : source de l'âge minimal d'un médicament.** Aucun fichier ouvert de la BDPM ne donne l'âge minimal sous une forme exploitable : il n'apparaît que dans du texte libre (conditions de prescription, avis de la HAS, RCP section 4.2). Quelle source le sponsor attend-il : le RUIM, les RCP, une autre base ?
3. À vérifier sur appareil (Android 7 et 17) : l'ouverture d'un fichier non chiffré par SQLCipher sans clé, et une requête `MATCH` sur l'index trigramme. Aucun SDK Android n'était disponible pour le vérifier lors de la rédaction.
4. La BDPM devient Info Médicament en janvier 2027 : le format des fichiers publiés par le serveur ne change pas, seul l'import (#32) change.
