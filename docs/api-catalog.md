# API du catalogue de médicaments

Le téléphone télécharge tout le catalogue et y cherche en local (QO-3, option (a)). Le serveur ne reçoit donc jamais le nom d'un médicament.

Ce document décrit ce choix, les deux routes du serveur et la mise à jour du catalogue sur le téléphone. Les tables du serveur sont dans [data-model.md](data-model.md).

## Pourquoi le téléchargement

Le sujet de la SAE le demande :

> « En termes de RGPD, les données personnelles doivent rester sur le smartphone (pas d'envoi sur serveur), donc traitement local autant que possible. »

> « Est-ce que les données peuvent transiter sur un serveur ? Non dès lors que ce sont des données qui peuvent être identifiables. Tout doit être géré au maximum sur le smartphone avec les contraintes liées à la notion de DM. »

Une recherche envoyée au serveur part avec l'adresse IP du téléphone. Le médicament cherché peut révéler une maladie : c'est une donnée de santé (RGPD, art. 9). Promettre de ne rien journaliser n'y change rien, car le patient ne peut pas le vérifier.

Nous avons donc écarté l'option (b), une requête au serveur à chaque recherche. Avec (a), la recherche marche aussi hors ligne (CDC 1.3).

## Ce que le serveur voit

| Le serveur reçoit | Le serveur ne reçoit jamais |
|---|---|
| L'adresse IP et l'heure de chaque requête | Un texte cherché |
| La version du catalogue du téléphone (`If-None-Match`) | Un médicament du patient |
| Le nom du fichier téléchargé | Un identifiant du téléphone ou de l'installation |
| `User-Agent: MICI` | Le modèle ou la version du téléphone |

Le serveur sait donc qu'une adresse IP utilise MICI, mais pas quel médicament. L'écran « Confidentialité » (CDC 2.7) reprend ce tableau.

Le téléphone vérifie aussi sur place qu'un médicament du patient est toujours commercialisé (QO-5) : il n'envoie jamais sa liste. Les liens vers le site de l'ANSM révèlent la page consultée à l'ANSM ; l'application prévient avant de les ouvrir.

## Tailles

Tous les fichiers viennent de la [page de téléchargement de la BDPM](https://base-donnees-publique.medicaments.gouv.fr/telechargement), qui donne aussi le document décrivant le contenu de chaque fichier ([Contenu et format des fichiers téléchargeables](https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf)). Mesures du 25/11/2026.

| Source | Pour quoi faire | Lignes |
|---|---|---|
| Spécialités (`CIS_bdpm.txt`) | Nom, forme, voie, commercialisation | 15 845 |
| Présentations (`CIS_CIP_bdpm.txt`) | Boîtes, prix, remboursement | 20 895 |
| Composition (`CIS_COMPO_bdpm.txt`) | Substances, allergies (CDC 2.5) | 32 297 |
| Groupes génériques (`CIS_GENER_bdpm.txt`) | Génériques (CDC 2.5) | 10 745 |
| Médicaments d'intérêt thérapeutique majeur (`CIS_MITM.txt`) | Classe thérapeutique (code ATC) | 7 855 |
| Disponibilité ANSM (`CIS_CIP_Dispo_Spec.txt`) | Ruptures, arrêts de commercialisation | 725 |

| Fichier publié | Sur le téléphone | Téléchargé (gzip) | Mis à jour |
|---|---|---|---|
| `catalog` (BDPM, ATC, index de recherche) | 17,1 Mo | 7,2 Mo | à chaque mise à jour de la BDPM (plusieurs fois par mois) |
| `availability` (ANSM) | 0,19 Mo | 15 ko | à son propre rythme |

`CIS_MITM.txt` est la liste des médicaments d'intérêt thérapeutique majeur. Il donne leur code ATC, mais seulement pour eux : la classe thérapeutique n'est donc connue que pour 57 % des spécialités commercialisées. Les traitements courants des MICI en font partie.

La disponibilité n'est pas mise à jour au même rythme que le reste : le 25/11/2026, la page donnait les ruptures au 03/11 et les présentations au 25/11. Elle a donc son propre fichier, et le téléphone ne retélécharge pas tout le catalogue quand seule la disponibilité change.

Nous gardons les spécialités qui ne sont plus commercialisées : sans elles, l'application ne reconnaîtrait plus un médicament retiré que le patient a déjà enregistré.

Pas retenus en v1 : les conditions de prescription (surtout des réserves hospitalières), les informations importantes de l'ANSM (des liens vers son site) et le RUIM (il faut un compte pour le télécharger). L'âge minimal d'un médicament, que le sujet demande de vérifier, n'est dans aucun fichier ouvert sous une forme exploitable : il n'apparaît qu'en texte libre. La question est posée au sponsor dans #29.

## Pas de delta en v1

Le téléphone télécharge le fichier complet qui a changé, pas une différence. Un delta demanderait de calculer les différences sur le serveur et de les appliquer sur le téléphone, avec un risque de catalogue incohérent si une étape échoue. Pour 7,2 Mo à chaque mise à jour de la BDPM (plusieurs fois par mois), et 15 ko pour la disponibilité, ce n'est pas rentable. Nous y reviendrons si le fichier grossit nettement.

## Pas de limite par IP

Les routes restent sans authentification et sans limite par IP (QO-1, option (a)). Une limite par IP obligerait le serveur à garder les adresses en mémoire. Elle protégerait peu : les routes ne servent que des fichiers publics, et les fichiers ne changent jamais une fois publiés, donc ils se mettent en cache. Si un abus apparaît, nous passerons à l'option (b) et l'écran « Confidentialité » le dira.

## Routes

Aucune route ne reçoit de paramètre de requête, de cookie ou de corps.

| Route | `OperationId` | Réponses |
|---|---|---|
| `GET /catalog/v1/manifest` | `getCatalogManifest` | `200`, `304` si le téléphone est à jour, `503` si aucun fichier n'est encore généré |
| `GET /catalog/v1/files/{fileName}` | `downloadCatalogFile` | `200`, `404` si le nom n'est pas un fichier gardé |

### Manifeste

Le téléphone envoie `If-None-Match` avec l'`ETag` de sa dernière réponse, par exemple `"42-318"` (version de `catalog`, puis de `availability`). Si rien n'a changé, le serveur répond `304` sans corps. Sinon :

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

### Fichiers

Le serveur répond avec `Content-Type: application/gzip` et `Cache-Control: public, max-age=31536000, immutable`. Il garde les 3 dernières versions de chaque fichier.

Il cherche `{fileName}` dans la liste des fichiers qu'il a publiés et ne construit jamais de chemin à partir de ce paramètre. Un nom comme `../.env` reçoit donc `404` sans lecture du disque. Un test le vérifie.

## Documenter les routes

Chaque route est décrite avec `describe { }`, fourni par Ktor 3.6.0 (module `routing-openapi`, déjà dans le build). Le compilateur vérifie ce qu'on écrit, sans dépendance de plus et sans second fichier à tenir à jour.

Le premier ticket de route commence par un essai. Si `ApiDocsTest`, ktlint ou detekt refusent `describe { }`, ou s'il se mélange mal avec ce que le plugin déduit du code, nous gardons les commentaires `//` actuels (`OperationId:`, `Tag:`, `Response:`). `ApiDocsTest` fait déjà échouer le build si une route perd son résumé, son `Tag` ou son `OperationId`.

Écartés :
- le DSL d'une autre bibliothèque (ktor-openapi-tools) : une dépendance de plus, et toutes les routes à réécrire ;
- un `openapi.yaml` écrit avant le code : deux sources à garder d'accord, et un test de conformité à écrire.

## Format des fichiers

Chaque fichier est une base SQLite compressée en gzip (`.db.gz`), décompressée par `java.util.zip` sans dépendance de plus. Une table `catalog_info` donne `name`, `format`, `version`, `source_updated_on` et `generated_at`.

- `catalog` contient `medicinal_product`, `product_presentation`, `substance`, `product_substance`, `generic_group`, `generic_group_member`, `product_atc` et l'index `product_fts`.
- `availability` contient `availability`.

Les colonnes sont celles de [data-model.md](data-model.md), sans `id` technique : les codes officiels (CIS, CIP13, code de substance) servent de clés.

Versions. `format` est la version du schéma : il apparaît dans le chemin (`/catalog/v1/`), et un nouveau schéma donne `/v2/`, publié à côté de `/v1/` tant qu'une ancienne version de l'application en a besoin. `version` est la version du contenu : c'est l'identifiant de l'import (`catalog_import`) qui a produit le fichier. Un import qui ne change rien ne crée pas de version.

## Recherche sur le téléphone

L'index `product_fts` est un index FTS5 avec le tokenizer `trigram` (`remove_diacritics 1`), sur le nom de la spécialité et sur le nom de ses substances. À partir de 3 lettres, il trouve un médicament par n'importe quelle partie du nom, sans tenir compte des accents ni de la casse. Pour 1 ou 2 lettres, l'application cherche par début de nom.

Les substances sont indispensables : « adalimumab » n'apparaît dans aucun nom de spécialité, mais trouve HUMIRA par sa substance.

Le SQLite d'Android 7 (`minSdk = 24`) ne connaît pas ce tokenizer. L'application ouvre donc le catalogue avec SQLCipher, qu'elle embarque déjà (SQLite 3.54.1, avec FTS5). Le catalogue est public : il est ouvert sans clé, dans un fichier séparé de `mici.db`.

## Mise à jour sur le téléphone

Le catalogue n'est pas dans l'APK : l'application le télécharge au premier lancement. Sans réseau, elle ne bloque pas : seuls la recherche et la fiche d'un médicament affichent « Catalogue pas encore téléchargé », avec un bouton « Réessayer ».

1. Au plus une fois par 24 heures, avec du réseau, l'application demande le manifeste.
2. Elle télécharge chaque fichier dont la version est plus récente que la sienne.
3. Elle vérifie la taille et le `sha256`, décompresse dans un fichier temporaire, vérifie `PRAGMA user_version` et `PRAGMA quick_check`, puis remplace l'ancien fichier par un renommage. Au moindre échec, elle garde l'ancien catalogue.
4. Elle affiche la date de la source : « Catalogue mis à jour le 20/11/2026 ».

## Côté serveur

- Après chaque import réussi (#32), le serveur génère les fichiers SQLite depuis PostgreSQL avec `org.xerial:sqlite-jdbc`, qui contient FTS5, et calcule leur `sha256`.
- Les fichiers sont rangés dans le dossier `CATALOG_FILES_DIR`, hors de la base.
- Les deux routes sont exclues de `CallLogging`.
- Les prix de la BDPM utilisent la virgule pour les milliers et pour les décimales : `1,466,29` vaut 1 466,29 €. Seule la dernière virgule est la décimale.
