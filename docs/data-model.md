# Modèle de données du serveur

Ce document décrit les données que le serveur gardera : ce qui sera créé en premier et ce qui est prévu ensuite.

## Où vivent les données

Le serveur ne stocke que le catalogue public des médicaments (source initiale : BDPM), dans PostgreSQL 18. Il ne contient aucune donnée de santé et aucun compte (QO-1, décision provisoire). Le client garde, pour chaque traitement, le code CIS et le nom du médicament : le traitement reste lisible quoi qu'il arrive au catalogue.

Le serveur ne stocke aucune donnée de santé. La façon dont le client interroge le catalogue est décidée dans mici_server#29 « Define the medication catalog API » (QO-3). Si l'option (b) est retenue, le client enverra ses recherches au serveur : les routes de recherche ne devront alors pas être journalisées.

Le schéma sera créé par la migration Flyway `V001__init_catalogue.sql`, dans un prochain ticket. Les tables du catalogue seront remplies par un import depuis la source, jamais par le client. Une table de traçabilité (`catalogue_import`) donnera la date de mise à jour de la source, que l'application doit afficher.

## Diagramme

Le diagramme est simplifié : toutes les colonnes sont décrites dans le texte. Les liens en pointillés concernent des tables qui resteront vides au début, faute de source fiable pour l'instant.

```mermaid
erDiagram
    CATALOGUE_IMPORT {
        BIGSERIAL id PK
        TEXT source "ex. bdpm"
        DATE source_updated_on "date de mise a jour de la source"
        TEXT status "running, succeeded ou failed"
    }
    MEDICINAL_PRODUCT {
        BIGSERIAL id PK
        TEXT cis_code UK
        TEXT name
        TEXT authorization_status "valeur de la source"
        TEXT marketing_status "valeur de la source"
        BIGINT last_seen_import_id FK
        TIMESTAMPTZ withdrawn_at "optionnel"
    }
    PRODUCT_PRESENTATION {
        BIGSERIAL id PK
        BIGINT product_id FK
        TEXT cip13 UK
        SMALLINT reimbursement_rate_percent "optionnel"
        NUMERIC price_eur "optionnel"
        NUMERIC price_with_fees_eur "optionnel"
        TIMESTAMPTZ withdrawn_at "optionnel"
    }
    SUBSTANCE {
        BIGSERIAL id PK
        TEXT substance_code UK
        TEXT name
    }
    PRODUCT_SUBSTANCE {
        BIGSERIAL id PK
        BIGINT product_id FK
        BIGINT substance_id FK
        TEXT nature "SA ou FT"
        TEXT dosage "optionnel"
    }
    GENERIC_GROUP {
        BIGSERIAL id PK
        TEXT group_code UK
        TEXT label
    }
    GENERIC_GROUP_MEMBER {
        BIGINT group_id PK
        BIGINT product_id PK
        SMALLINT generic_type "0 a 4"
    }
    EXCIPIENT {
        BIGSERIAL id PK
        TEXT name UK "table vide"
    }
    PRODUCT_EXCIPIENT {
        BIGINT product_id PK
        BIGINT excipient_id PK
    }
    INTERACTION {
        BIGSERIAL id PK "table vide"
        BIGINT substance_a_id FK
        BIGINT substance_b_id FK "a < b"
        TEXT severity
        TEXT description
        TEXT source
    }
    AVAILABILITY {
        BIGSERIAL id PK
        TEXT cis_code "code de la source"
        TEXT cip13 "optionnel, NULL = tout le CIS"
        SMALLINT status "1 a 4"
        DATE updated_on
    }

    CATALOGUE_IMPORT ||--o{ MEDICINAL_PRODUCT : "dernier import qui l'a vu"
    CATALOGUE_IMPORT ||--o{ PRODUCT_PRESENTATION : "dernier import qui l'a vue"
    MEDICINAL_PRODUCT ||--o{ PRODUCT_PRESENTATION : "a"
    MEDICINAL_PRODUCT ||--o{ PRODUCT_SUBSTANCE : "contient"
    SUBSTANCE ||--o{ PRODUCT_SUBSTANCE : "est dans"
    GENERIC_GROUP ||--|{ GENERIC_GROUP_MEMBER : "regroupe"
    MEDICINAL_PRODUCT ||--o{ GENERIC_GROUP_MEMBER : "appartient à"
    MEDICINAL_PRODUCT ||..o{ PRODUCT_EXCIPIENT : "contient"
    EXCIPIENT ||..o{ PRODUCT_EXCIPIENT : "est dans"
    SUBSTANCE ||..o{ INTERACTION : "substance A"
    SUBSTANCE ||..o{ INTERACTION : "substance B"
```

## Tables à créer

Le schéma complet sera écrit dans la migration `V001__init_catalogue.sql`, qui deviendra la source de vérité. Ci-dessous, ce que chaque table représentera et les choix qui ne se liront pas dans le SQL.

**`catalogue_import`** : une ligne par import du catalogue.

- `source` : nom de la source (`bdpm`). `source_updated_on` : date de mise à jour publiée par la source. C'est la « date de dernière mise à jour du catalogue » à afficher (licence de réutilisation, QO-5).
- `status` : `running`, `succeeded` ou `failed`. Seuls les imports réussis comptent pour la date affichée.

**`medicinal_product`** : une spécialité, identifiée par son code CIS.

- `cis_code` : identifiant officiel, unique, de 8 chiffres. `id` reste un `BIGSERIAL` technique.
- `authorization_status` et `marketing_status` : valeurs stockées telles que publiées par la source, sans normalisation.
- `last_seen_import_id` et `withdrawn_at` : l'import ne supprime jamais de ligne. Un médicament que la source ne publie plus est marqué avec `withdrawn_at`. L'alerte « médicament retiré » (CDC 2.5) pourra donc s'appuyer dessus sans migration.
- Un index trigramme sur le nom (sans accent ni casse) sert la recherche et l'autocomplétion.

**`product_presentation`** : une boîte vendue, identifiée par son code CIP13.

- `price_eur`, `price_with_fees_eur`, `dispensing_fee_eur` : `NULL` si la source n'en donne pas (dispensation hospitalière). L'application l'indique clairement (CDC 2.5).
- `reimbursement_rate_percent` : de 0 à 100. `NULL` veut dire qu'aucun taux n'est publié.
- `withdrawn_at` et `last_seen_import_id` : même logique que pour la spécialité.

**`substance`** : une substance, avec son code officiel et son nom. Elle sert aux allergies (CDC 2.5) et aux interactions. Même index trigramme sur le nom.

**`product_substance`** : la composition d'une spécialité.

- `nature` : `SA` (substance active) ou `FT` (fraction thérapeutique).
- `pharmaceutical_element`, `dosage`, `dosage_reference` : texte de la source. `link_number` garde le lien SA/FT de la source.
- Unicité sur (spécialité, élément pharmaceutique, substance, `link_number`), avec `link_number` obligatoire : il n'est jamais vide dans la source. (spécialité, substance, élément pharmaceutique, nature) n'est pas unique : 17 clés en double dans le fichier du 27/11/2026. 16 sont des substances à deux dosages dans le même élément, chacun avec son numéro de liaison (scopolamine en dispositif transdermique, bétaméthasone injectable, homéopathies). La dernière est une substance publiée sous deux noms.

**`availability`** : les ruptures, tensions et arrêts de commercialisation publiés par l'ANSM (`CIS_CIP_Dispo_Spec.txt`).

- Clé : `cip13` quand la source en donne un, sinon `cis_code` (`UNIQUE (cip13)` et `UNIQUE (cis_code) WHERE cip13 IS NULL`). Un `cip13` `NULL` veut dire que le statut vaut pour toutes les présentations du CIS : 687 lignes sur 725 le 27/11/2026.
- `cis_code` et `cip13` sont les codes de la source, sans clé étrangère : 26 CIS et 1 CIP13 de ce fichier n'existent pas dans `CIS_bdpm.txt` et `CIS_CIP_bdpm.txt`.
- `status` : code de la source, de 1 à 4 (1 rupture de stock, 2 tension d'approvisionnement, 3 arrêt de commercialisation, 4 remise à disposition).
- `started_on`, `updated_on` : dates de début et de mise à jour. `available_again_on` : date de remise à disposition, `NULL` si la source n'en donne pas. `ansm_url` : la page de l'ANSM.
- La source répète certaines clés sur deux lignes : l'import garde celle dont `updated_on` est la plus récente.
- `last_seen_import_id` : même logique que pour la spécialité.

**`generic_group`** et **`generic_group_member`** : les groupes génériques, pour la redirection vers les génériques (CDC 2.5).

- `generic_type` : de 0 à 4 (0 = princeps, 1 = générique, les autres valeurs sont à confirmer avec les fichiers réels).

**`excipient`** et **`product_excipient`** : vides au début. Elles serviront à gérer les intolérances aux excipients (CDC 2.5). La composition de la source ne les liste probablement pas : à vérifier.

**`interaction`** : restera vide tant qu'aucune source fiable n'est identifiée (QO-2).

- Une paire de substances est stockée dans un ordre fixe (`substance_a_id < substance_b_id`) : l'import doit ordonner les identifiants, ce qui évite les doublons (a, b) et (b, a).
- `severity` : `contraindicated`, `not_recommended`, `precaution` ou `consider`. Ces niveaux reprennent ceux du thésaurus de l'ANSM et seront revus selon la source retenue.
- `source` et `source_ref` : d'où vient l'information. Elle n'est jamais présentée sans source.

## Conventions de stockage

| Donnée | Type SQL | Format |
|---|---|---|
| Identifiant | `BIGSERIAL` | clé technique, interne au serveur |
| Code officiel | `TEXT` + `UNIQUE` | `cis_code`, `cip13`, `substance_code`, `group_code` |
| Code CIS | `TEXT` + `CHECK (cis_code ~ '^[0-9]{8}$')` | 8 chiffres |
| Code CIP13 | `TEXT` + `CHECK (cip13 ~ '^[0-9]{13}$')` | 13 chiffres |
| Date | `DATE` | `AAAA-MM-JJ` |
| Instant | `TIMESTAMPTZ` | UTC |
| Prix | `NUMERIC(10, 2)` | euros |
| Liste fermée | `TEXT` + `CHECK` | statut d'import, nature, sévérité, type de générique |
| Statut de la source | `TEXT` | valeur brute de la source, sans `CHECK` |
| Recherche | index GIN `pg_trgm` | sur `immutable_unaccent(lower(name))` |

Toutes les tables auront `created_at`, et celles qui peuvent changer auront `updated_at`, mis à jour par un trigger (`set_updated_at()`, défini une seule fois dans V001). Les noms de tables et de colonnes sont en anglais, en snake_case. Une clé étrangère n'a jamais `ON DELETE CASCADE` : l'import ne supprime rien.

## Évolutions prévues

| Entité | Champs | Pourquoi |
|---|---|---|
| Interaction | remplir la table, avec une source fiable | QO-2 : décision provisoire (a) en v1, la table sera prête pour la suite |
| Excipient | remplir les deux tables | selon le spike : la source les fournit-elle ? |
| Spécialité | informations importantes | QO-5 : distinguer retrait définitif et rupture temporaire |
| Source du catalogue | importer depuis Info Médicament (data.gouv) à la place de la BDPM | la BDPM devient Info Médicament en janvier 2027 |

Chaque ajout passera par une migration Flyway (`V002__xxx.sql`, etc.). Une migration appliquée n'est jamais modifiée. L'import sera isolé derrière une interface (`CatalogueSource`) : changer de source ne devrait pas changer le schéma, tant que les codes CIS et CIP restent les mêmes.

## Questions ouvertes

Prioritaires :

1. Quel prix afficher comme « prix public » : `price_eur` ou `price_with_fees_eur` ? Le CDC ne le précise pas. À trancher avec les fichiers réels.
2. Les excipients sont-ils disponibles, dans la BDPM ou dans les nouveaux fichiers ? Sinon, comment gérer les intolérances aux excipients (CDC 2.5) ?
3. Quelle source fiable pour les interactions (QO-2) ? Le thésaurus de l'ANSM n'est plus mis à jour depuis septembre 2023 et disparaît en juin 2027. Les RCP et notices structurés d'Info Médicament sont à évaluer.

Autres :

4. Valeurs réelles de `authorization_status` et `marketing_status` : à lister au spike pour décider d'un `CHECK` ou d'une normalisation.
5. Valeurs de `generic_type` : 0 à 4 sont à confirmer.
6. Format des nouveaux fichiers d'Info Médicament : l'import en dépendra.
7. Sources à ajouter pour ces deux dates : la BDPM devient Info Médicament en janvier 2027, et le thésaurus de l'ANSM disparaît en juin 2027.

Décidé : les colonnes de la source que l'application n'utilise pas aujourd'hui (`cip7`, `link_number`, `dispensing_fee_eur`, `sort_order`, etc.) seront conservées dans V001, leur impact est faible. L'import ne supprime jamais de ligne.
