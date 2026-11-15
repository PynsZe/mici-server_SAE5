# Modèle de données du serveur

Ce document décrit les données que le serveur garde : ce qui existe et ce qui est prévu.

## Où vivent les données

Le serveur ne stocke que le catalogue public des médicaments (source initiale : BDPM), dans PostgreSQL 16. Il ne contient aucune donnée de santé et aucun compte (QO-1, décision provisoire). Le client ne garde qu'un code CIS par traitement.

Le serveur ne reçoit jamais de donnée de santé. Il reçoit en revanche les termes de recherche et les codes CIS que le client lui demande : le catalogue n'est pas téléchargé en local (QO-3, option b). C'est pourquoi les routes de recherche ne sont pas journalisées.

Le schéma appartient à Flyway (`V001__init_catalogue.sql`). Les tables du catalogue sont remplies par un import depuis la source, jamais par le client. Une table de traçabilité (`catalogue_import`) donne la date de mise à jour de la source, que l'application doit afficher.

## Diagramme

Les liens en pointillés concernent des tables créées mais laissées vides, faute de source fiable pour l'instant.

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

## Tables actuelles

Le schéma complet est dans la migration `V001__init_catalogue.sql`, qui reste la source de vérité. Ci-dessous, ce que chaque table représente et les choix qui ne se lisent pas dans le SQL.

**`catalogue_import`** : une ligne par import du catalogue.

- `source` : nom de la source (`bdpm`). `source_updated_on` : date de mise à jour publiée par la source. C'est la « date de dernière mise à jour du catalogue » à afficher (licence de réutilisation, QO-5).
- `status` : `running`, `succeeded` ou `failed`. Seuls les imports réussis comptent pour la date affichée.

**`medicinal_product`** : une spécialité, identifiée par son code CIS.

- `cis_code` : identifiant officiel, unique, uniquement des chiffres. `id` reste un `BIGSERIAL` technique.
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
- Unicité sur (spécialité, substance, élément pharmaceutique, nature).

**`generic_group`** et **`generic_group_member`** : les groupes génériques, pour la redirection vers les génériques (CDC 2.5).

- `generic_type` : de 0 à 4 (0 = princeps, 1 = générique, les autres valeurs sont à confirmer avec les fichiers réels).

**`excipient`** et **`product_excipient`** : vides. Elles existent pour gérer les intolérances aux excipients (CDC 2.5). La composition de la source ne les liste probablement pas : à vérifier.

**`interaction`** : vide, tant qu'aucune source fiable n'est identifiée (QO-2).

- Une paire de substances est stockée dans un ordre fixe (`substance_a_id < substance_b_id`) : l'import doit ordonner les identifiants, ce qui évite les doublons (a, b) et (b, a).
- `severity` : `contraindicated`, `not_recommended`, `precaution` ou `consider`. Ces niveaux reprennent ceux du thésaurus de l'ANSM et seront revus selon la source retenue.
- `source` et `source_ref` : d'où vient l'information. Elle n'est jamais présentée sans source.

## Conventions de stockage

| Donnée | Type SQL | Format |
|---|---|---|
| Identifiant | `BIGSERIAL` | clé technique, interne au serveur |
| Code officiel | `TEXT` + `UNIQUE` | `cis_code`, `cip13`, `substance_code`, `group_code` |
| Date | `DATE` | `AAAA-MM-JJ` |
| Instant | `TIMESTAMPTZ` | UTC |
| Prix | `NUMERIC(10, 2)` | euros |
| Liste fermée | `TEXT` + `CHECK` | statut d'import, nature, sévérité, type de générique |
| Statut de la source | `TEXT` | valeur brute de la source, sans `CHECK` |
| Recherche | index GIN `pg_trgm` | sur `immutable_unaccent(lower(name))` |

Toutes les tables ont `created_at`, et celles qui peuvent changer ont `updated_at`, mis à jour par un trigger (`set_updated_at()`, défini une seule fois dans V001). Les noms de tables et de colonnes sont en anglais, en snake_case. Une clé étrangère n'a jamais `ON DELETE CASCADE` : l'import ne supprime rien.

## Évolutions prévues

| Entité | Champs | Pourquoi |
|---|---|---|
| Interaction | remplir la table, avec une source fiable | QO-2 : décision provisoire (a) en v1, la table est prête pour la suite |
| Excipient | remplir les deux tables | selon le spike : la source les fournit-elle ? |
| Spécialité | informations importantes, disponibilité et ruptures | QO-5 : distinguer retrait définitif et rupture temporaire |
| Source du catalogue | importer depuis Info Médicament (data.gouv) à la place de la BDPM | la BDPM devient Info Médicament en janvier 2027 |

Chaque ajout passera par une migration Flyway (`V002__xxx.sql`, etc.). Une migration appliquée n'est jamais modifiée. L'import est isolé derrière une interface (`CatalogueSource`) : changer de source ne devrait pas changer le schéma, tant que les codes CIS et CIP restent les mêmes.

## Questions ouvertes

Prioritaires :

1. Quel prix afficher comme « prix public » : `price_eur` ou `price_with_fees_eur` ? Le CDC ne le précise pas. À trancher avec les fichiers réels.
2. Les excipients sont-ils disponibles, dans la BDPM ou dans les nouveaux fichiers ? Sinon, comment gérer les intolérances aux excipients (CDC 2.5) ?
3. Quelle source fiable pour les interactions (QO-2) ? Le thésaurus de l'ANSM n'est plus mis à jour depuis septembre 2023 et disparaît en juin 2027. Les RCP et notices structurés d'Info Médicament sont à évaluer.

Autres :

4. Format du code CIS à confirmer avec mici_server#23 : la contrainte actuelle accepte tout code uniquement numérique.
5. Valeurs réelles de `authorization_status` et `marketing_status` : à lister au spike pour décider d'un `CHECK` ou d'une normalisation.
6. Valeurs de `generic_type` : 0 à 4 sont à confirmer.
7. Format des nouveaux fichiers d'Info Médicament : l'import actuel en dépend.

Décidé : les colonnes de la source que l'application n'utilise pas aujourd'hui (`cip7`, `link_number`, `dispensing_fee_eur`, `sort_order`, etc.) sont conservées dans V001, leur impact est faible. L'import ne supprime jamais de ligne.
