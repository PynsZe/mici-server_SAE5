# Modèle de données du serveur

Ce document décrit les données que le serveur garde : ce qui existe déjà et ce qui est prévu ensuite.

## Où vivent les données

Le serveur ne stocke que le catalogue public des médicaments (source initiale : BDPM), dans PostgreSQL 18. Il ne contient aucune donnée de santé et aucun compte (QO-1, décision provisoire). Le client garde, pour chaque traitement, le code CIS et le nom du médicament : le traitement reste lisible quoi qu'il arrive au catalogue.

Le serveur ne stocke aucune donnée de santé. QO-3 est décidée dans mici_server#29 : le téléphone télécharge le catalogue complet et fait toutes les recherches en local. Le serveur n'a pas de route de recherche (voir [api-catalog.md](api-catalog.md)).

Le schéma est créé par les migrations Flyway `V001__init_catalog.sql`, `V002__add_product_atc.sql`, `V003__add_atc_class.sql`, `V004__add_dispensing_condition.sql`, `V005__add_product_dispensing.sql`, `V006__add_catalog_file.sql` et `V007__add_catalog_import_fingerprint.sql`. Les tables du catalogue sont remplies par un import depuis la source, jamais par le client, sauf `atc_class`, tenue par l'équipe dans les migrations. Une table de traçabilité (`catalog_import`) donne la date de mise à jour de la source, que l'application doit afficher. `catalog_file` liste les fichiers publiés pour le téléphone.

## Diagramme

Le diagramme est simplifié : toutes les colonnes sont décrites dans le texte. Les liens en pointillés concernent des tables qui resteront vides au début, faute de source fiable pour l'instant.

```mermaid
erDiagram
    CATALOG_IMPORT {
        BIGSERIAL id PK
        TEXT source "ex. bdpm"
        DATE source_updated_on "date de mise a jour de la source"
        TEXT status "running, succeeded ou failed"
        TEXT source_fingerprint "SHA-256 des fichiers, optionnel"
    }
    CATALOG_FILE {
        TEXT name PK "catalog"
        BIGINT version PK,FK "import qui a produit le fichier"
        BIGINT size_bytes
        TEXT sha256
        TEXT content_fingerprint
    }
    MEDICINAL_PRODUCT {
        BIGSERIAL id PK
        TEXT cis_code UK
        TEXT name
        TEXT authorization_status "code normalise"
        TEXT marketing_status "code normalise"
        BIGINT last_seen_import_id FK
        TIMESTAMPTZ withdrawn_at "optionnel"
    }
    PRODUCT_PRESENTATION {
        BIGSERIAL id PK
        BIGINT product_id FK
        TEXT cip13 UK
        TEXT marketing_status "code normalise"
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
    PRODUCT_ATC {
        BIGINT product_id PK
        TEXT atc_code "ex. L04AB04"
    }
    ATC_CLASS {
        TEXT atc_prefix PK "ex. L04AB"
        TEXT label "ex. Anti-TNF alpha"
        BOOLEAN is_biotherapy
    }
    DISPENSING_CONDITION {
        BIGINT product_id PK
        TEXT label PK "ex. liste I"
    }
    PRODUCT_DISPENSING {
        BIGINT product_id PK
        BOOLEAN hospital_only
        BOOLEAN prescription_only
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

    CATALOG_IMPORT ||--o{ MEDICINAL_PRODUCT : "dernier import qui l'a vu"
    CATALOG_IMPORT ||--o{ PRODUCT_PRESENTATION : "dernier import qui l'a vue"
    CATALOG_IMPORT ||--o{ CATALOG_FILE : "a produit"
    MEDICINAL_PRODUCT ||--o{ PRODUCT_PRESENTATION : "a"
    MEDICINAL_PRODUCT ||--o{ PRODUCT_SUBSTANCE : "contient"
    SUBSTANCE ||--o{ PRODUCT_SUBSTANCE : "est dans"
    GENERIC_GROUP ||--|{ GENERIC_GROUP_MEMBER : "regroupe"
    MEDICINAL_PRODUCT ||--o{ GENERIC_GROUP_MEMBER : "appartient à"
    MEDICINAL_PRODUCT ||--o| PRODUCT_ATC : "a"
    PRODUCT_ATC }o--o| ATC_CLASS : "plus long préfixe du code"
    MEDICINAL_PRODUCT ||--o{ DISPENSING_CONDITION : "a"
    MEDICINAL_PRODUCT ||--o| PRODUCT_DISPENSING : "a"
    MEDICINAL_PRODUCT ||..o{ PRODUCT_EXCIPIENT : "contient"
    EXCIPIENT ||..o{ PRODUCT_EXCIPIENT : "est dans"
    SUBSTANCE ||..o{ INTERACTION : "substance A"
    SUBSTANCE ||..o{ INTERACTION : "substance B"
```

## Tables actuelles

Le schéma complet est écrit dans les migrations de `src/main/resources/db/migration`, qui sont la source de vérité. Ci-dessous, ce que chaque table représente et les choix qui ne se lisent pas dans le SQL.

**`catalog_import`** : une ligne par import du catalogue.

- `source` : nom de la source (`bdpm`). `source_updated_on` : date de mise à jour publiée par la source. C'est la « date de dernière mise à jour du catalogue » à afficher (licence de réutilisation, QO-5). Si l'import automatique trouve les mêmes fichiers avec une nouvelle date, il la reporte sur le dernier import réussi, sans en créer un nouveau.
- Les fichiers de la BDPM ne contiennent pas cette date : elle est donnée en paramètre de l'import (#32). Une source qui la publie, comme Info Médicament, pourra la lire elle-même, sans changer l'import.
- `status` : `running`, `succeeded` ou `failed`. Seuls les imports réussis comptent pour la date affichée.
- `source_fingerprint` (migration `V007`) : empreinte SHA-256 des fichiers de la source, en hexadécimal minuscule. L'import automatique (#59) télécharge les fichiers, calcule leur empreinte et ne lance l'import que si elle diffère de celle du dernier import réussi. Ainsi, une source inchangée ne crée ni import ni nouvelle version des fichiers du téléphone. On compare le contenu plutôt que les dates, parce que les dates ne suffisent pas : le 17/12/2026, le bandeau de la BDPM indiquait le 30/11 alors que `CIS_CIP_bdpm.txt` (les prix) datait du 17/12, et les réponses de téléchargement n'ont ni `Last-Modified` ni `ETag`. La colonne vaut `NULL` pour les imports antérieurs à `V007`.

**`catalog_file`** : une ligne par version publiée d'un fichier que le téléphone télécharge (voir [Fichiers publiés](api-catalog.md#fichiers-publiés)). Le fichier lui-même est dans le dossier `CATALOG_FILES_DIR`, sous le nom `<name>-<version>-<sha256>.db.gz` (les 8 premiers caractères du `sha256`), jamais dans la base.

- Clé : (`name`, `version`). `version` est l'import qui a produit le fichier.
- `size_bytes` et `sha256` : ceux du fichier compressé, que le téléphone vérifie après le téléchargement.
- `content_fingerprint` : SHA-256 des lignes du fichier, sans `generated_at`. Si un import donne la même empreinte que la dernière version, aucune version n'est créée.
- `source_updated_on` : date de la source, que la licence oblige à afficher. Si seule cette date change, elle est mise à jour sur la dernière version (`updated_at` et son trigger), sans nouveau fichier : elle peut alors être plus récente que celle de `catalog_info` dans le fichier.
- Seules les 3 dernières versions de chaque fichier sont gardées : les plus anciennes sont supprimées, avec leur fichier. C'est la seule table, avec celles remplacées à chaque import, dont des lignes sont supprimées.

**`medicinal_product`** : une spécialité, identifiée par son code CIS.

- `cis_code` : identifiant officiel, unique, de 8 chiffres. `id` reste un `BIGSERIAL` technique.
- `authorization_status` et `marketing_status` : codes normalisés en anglais, limités par un `CHECK`. L'import traduit les libellés de la source (voir « Correspondance des statuts BDPM ») et rejette toute valeur inconnue, plutôt que de stocker un libellé brut.
- `last_seen_import_id` et `withdrawn_at` : l'import ne supprime jamais de ligne. Un médicament que la source ne publie plus est marqué avec `withdrawn_at`. L'alerte « médicament retiré » (CDC 2.5) peut donc s'appuyer dessus sans migration.
- `withdrawn_at` ne doit pas être confondu avec `authorization_status = 'withdrawn'` : voir « `withdrawn` et `withdrawn_at` » ci-dessous.
- La recherche par nom se fait sur le téléphone, dans le fichier `catalog` (QO-3). V001 crée encore un index trigramme sur le nom de `medicinal_product` et de `substance` : il ne sert plus et sera retiré par une prochaine migration.

**`product_presentation`** : une boîte vendue, identifiée par son code CIP13.

- `marketing_status` : code normalisé (`declared`, `discontinued`, `suspended`, `resumed`), traduit à l'import comme pour la spécialité.
- `price_eur`, `price_with_fees_eur`, `dispensing_fee_eur` : `NULL` si la source n'en donne pas (dispensation hospitalière). L'application l'indique clairement (CDC 2.5).
- `reimbursement_rate_percent` : de 0 à 100. `NULL` veut dire qu'aucun taux n'est publié.
- `withdrawn_at` et `last_seen_import_id` : même logique que pour la spécialité.

**`substance`** : une substance, avec son code officiel et son nom. Elle sert aux allergies (CDC 2.5) et aux interactions.

**`product_substance`** : la composition d'une spécialité.

- `nature` : `SA` (substance active) ou `FT` (fraction thérapeutique).
- `pharmaceutical_element`, `dosage`, `dosage_reference` : texte de la source. `link_number` garde le lien SA/FT de la source.
- Unicité sur (spécialité, élément pharmaceutique, substance, `link_number`), avec `link_number` obligatoire : il n'est jamais vide dans la source. (spécialité, substance, élément pharmaceutique, nature) n'est pas unique : 17 clés en double dans le fichier du 27/11/2026. 16 sont des substances à deux dosages dans le même élément, chacun avec son numéro de liaison (scopolamine en dispositif transdermique, bétaméthasone injectable, homéopathies). La dernière est une substance publiée sous deux noms.
- Exception à « l'import ne supprime rien » : la composition d'une spécialité présente dans l'import est supprimée puis réinsérée (#32). Sinon, une substance retirée par la source resterait liée à la spécialité et donnerait de fausses alertes d'allergie. Rien ne référence cette table, et la spécialité elle-même n'est jamais supprimée.

**`availability`** : les ruptures, tensions et arrêts de commercialisation publiés par l'ANSM (`CIS_CIP_Dispo_Spec.txt`). Pas encore créée : elle viendra dans une prochaine migration (voir « Évolutions prévues »).

- Clé : `cip13` quand la source en donne un, sinon `cis_code` (`UNIQUE (cip13)` et `UNIQUE (cis_code) WHERE cip13 IS NULL`). Un `cip13` `NULL` veut dire que le statut vaut pour toutes les présentations du CIS : 687 lignes sur 725 le 27/11/2026.
- `cis_code` et `cip13` sont les codes de la source, sans clé étrangère : 26 CIS et 1 CIP13 de ce fichier n'existent pas dans `CIS_bdpm.txt` et `CIS_CIP_bdpm.txt`.
- `status` : code de la source, de 1 à 4 (1 rupture de stock, 2 tension d'approvisionnement, 3 arrêt de commercialisation, 4 remise à disposition).
- `started_on`, `updated_on` : dates de début et de mise à jour. `available_again_on` : date de remise à disposition, `NULL` si la source n'en donne pas. `ansm_url` : la page de l'ANSM.
- La source répète certaines clés sur deux lignes : l'import garde celle dont `updated_on` est la plus récente.
- `last_seen_import_id` : même logique que pour la spécialité.

**`generic_group`** et **`generic_group_member`** : les groupes génériques, pour la redirection vers les génériques (CDC 2.5).

- `generic_type` : de 0 à 4 (0 = princeps, 1 = générique). Le 15/12/2026, les fichiers contiennent 0, 1, 2 et 4, jamais 3.
- Comme pour la composition, les appartenances des spécialités présentes dans l'import sont supprimées puis réinsérées (#32) ; le groupe lui-même n'est jamais supprimé. Une spécialité retirée garde ses groupes : on peut encore proposer ses génériques (QO-5).

**`product_atc`** : le code ATC d'une spécialité, lu dans `CIS_MITM.txt` (#50).

- Seuls les médicaments d'intérêt thérapeutique majeur en ont un : environ 57 % des spécialités commercialisées. Une spécialité sans code n'a ni classe ni étiquette « Biothérapie ».
- `atc_code` : code de niveau 5 (`L04AB04`) ou de niveau 4 (`A02AH`), dont la forme est vérifiée par un `CHECK`. Une spécialité a au plus un code.
- Comme pour la composition, le code des spécialités présentes dans l'import est supprimé puis réinséré : une spécialité que la source ne classe plus perd son code. Une spécialité retirée garde le sien.

**`atc_class`** : les classes thérapeutiques utiles à MICI, avec leur libellé en français (#50). La BDPM ne donne pas de libellé pour les codes ATC : l'équipe les tient, et `V003` les écrit.

- Une spécialité prend la classe dont `atc_prefix` est le plus long début de son code ATC : `L04AG05` (védolizumab) donne « Anti-intégrine », `L04AG08` (ocrélizumab) « Anticorps monoclonal ». Sans code, ou sans préfixe qui convient, elle n'a ni classe ni étiquette.
- `is_biotherapy` donne l'étiquette « Biothérapie » : anti-TNF (`L04AB`), anti-interleukines (`L04AC`) et anticorps monoclonaux (`L04AG`), soit 108 spécialités de `CIS_MITM.txt`, dont 107 commercialisées. Les inhibiteurs de JAK (`L04AF`) sont des petites molécules de synthèse : pas d'étiquette.
- Les libellés sont ceux de l'équipe, validés par le PO. Les préfixes ont été vérifiés sur l'[index ATC de l'OMS](https://atcddd.fhi.no/atc_ddd_index/) les 17 et 18/12/2026 (index mis à jour le 20/01/2026). Seuls les codes viennent de l'OMS : ses libellés, sous licence, ne sont pas repris.

| Classe | Préfixes ATC | Biothérapie |
|---|---|---|
| Aminosalicylé | `A07EC` | |
| Corticoïde à action intestinale | `A07EA` | |
| Corticoïde | `H02AB` | |
| Immunosuppresseur (thiopurine) | `L04AX01`, `L01BB02` | |
| Immunosuppresseur (méthotrexate) | `L04AX03` | |
| Immunosuppresseur (anticalcineurine) | `L04AD` | |
| Anti-TNF alpha | `L04AB` | oui |
| Anti-interleukine | `L04AC` | oui |
| Anticorps monoclonal | `L04AG` | oui |
| Anti-intégrine | `L04AG03`, `L04AG05` | oui |
| Inhibiteur de JAK | `L04AF` | |
| Modulateur des récepteurs S1P | `L04AE` | |
| Antalgique | `N02A`, `N02B` | |
| Antidiarrhéique | `A07DA` | |
| Fer | `B03A` | |
| Antispasmodique | `A03A`, `A03BB` | |

Préfixes laissés de côté exprès :

- `L01BA01` : le méthotrexate de chimiothérapie. L'afficher comme traitement des MICI serait trompeur.
- Le reste de `A03` : `A03F` (propulsifs, comme le métoclopramide) et `A03BA` (atropine) ne sont pas des antispasmodiques pour les MICI. Seul `A03BB` (butylbromure de scopolamine) est gardé.
- `N02C` : les antimigraineux ne sont pas des antalgiques.
- Les antibiotiques : pas de classe.

Une classe ne se change que par une nouvelle migration : une migration appliquée n'est jamais modifiée.

**À vérifier chaque année, en janvier** : les changements de l'index ATC de l'OMS (codes ajoutés, déplacés ou supprimés). Si un préfixe de ce tableau change, ou si un nouveau traitement des MICI arrive sous un autre préfixe, une migration met `atc_class` à jour.

**`dispensing_condition`** : les conditions de prescription et de délivrance d'une spécialité, lues dans `CIS_CPD_bdpm.txt` telles que la source les écrit, une ligne par condition (#51).

- Une spécialité en a plusieurs (« liste I » et « prescription réservée aux spécialistes… ») ou aucune.
- `label` n'est jamais vide (`CHECK`). La source répète parfois une ligne : elle n'est gardée qu'une fois.
- Comme pour la composition, les conditions des spécialités présentes dans l'import sont supprimées puis réinsérées. Une spécialité retirée garde les siennes.

**`product_dispensing`** : ce que la fiche affiche dans la rubrique « Délivrance », calculé à l'import depuis `dispensing_condition` (#51). Le téléphone reçoit ces deux valeurs, jamais les conditions brutes.

| Valeur | Vraie si une condition de la spécialité est |
|---|---|
| `prescription_only` : « Sur ordonnance » | `liste I`, `liste II`, `stupéfiants`, ou commence par `prescription ` ou `médicament soumis à prescription médicale` |
| `hospital_only` : « Hôpital » | `réservé à l'usage HOSPITALIER` ou `délivrance réservée aux pharmacies à usage intérieur` |

- On n'affiche que ce que la source dit (décision du PO du 18/12/2026). Une spécialité sans condition n'a pas de ligne : la fiche n'affiche rien, jamais « Sans ordonnance ». « Pharmacie » n'est jamais déduit.
- Remplacée à chaque import avec `dispensing_condition`. Une spécialité retirée garde la sienne.
- La règle compare des textes exacts : si la source change une majuscule, une spécialité perd « Hôpital » sans erreur. L'import journalise donc en `WARN` chaque condition qu'il ne connaît pas, c'est-à-dire ni dans la règle (`Dispensing`), ni parmi les 67 textes connus sans effet (`src/main/resources/catalog/dispensing-conditions-without-effect.txt`). À chaque `WARN`, ranger le texte dans l'un ou l'autre, la règle avec l'accord du PO.

Sur les fichiers du 18/12/2026 :

| Délivrance affichée | Toutes les spécialités (15 884) | Commercialisées (13 631) |
|---|---|---|
| « Sur ordonnance » seulement | 11 727 | 9 975 |
| « Hôpital » et « Sur ordonnance » | 861 | 731 |
| « Hôpital » seulement | 6 | 5 |
| Rien : conditions sans effet (iodure de potassium, usage professionnel ophtalmique) | 4 | 3 |
| Rien : absente de `CIS_CPD_bdpm.txt` | 3 286 | 2 917 |

**`excipient`** et **`product_excipient`** : vides au début. Elles servent à gérer les intolérances aux excipients (CDC 2.5). La composition de la source ne les liste probablement pas : à vérifier.

**`interaction`** : reste vide tant qu'aucune source fiable n'est identifiée (QO-2).

- Une paire de substances est stockée dans un ordre fixe (`substance_a_id < substance_b_id`) : l'import doit ordonner les identifiants, ce qui évite les doublons (a, b) et (b, a).
- `severity` : `contraindicated`, `not_recommended`, `precaution` ou `consider`. Ces niveaux reprennent ceux du thésaurus de l'ANSM et seront revus selon la source retenue.
- `source` et `source_ref` : d'où vient l'information. Elle n'est jamais présentée sans source.

### Licences des données publiées

Vérifiées le 21/12/2026 (#63). Toutes ces données peuvent être dans le fichier `catalog`.

| Donnée | Source | Licence | Obligations |
|---|---|---|---|
| `product_dispensing`, déduit de `CIS_CPD_bdpm.txt` | [BDPM](https://base-donnees-publique.medicaments.gouv.fr/telechargement) | [Licence Ouverte 1.0](https://base-donnees-publique.medicaments.gouv.fr/docs/telechargement/licence_bdpm.pdf) | Citer la source et sa date de mise à jour ; ne pas altérer ni dénaturer les données ; ne suggérer aucune caution officielle |
| `product_atc`, lu dans `CIS_MITM.txt` | BDPM | Licence Ouverte 1.0 | Les mêmes |
| Classification ATC (préfixes de `atc_class`) | [Centre collaborateur de l'OMS, Oslo](https://atcddd.fhi.no/copyright_disclaimer/) | Copyright du centre | Citer le centre ; pas de copie ni de diffusion commerciale ; ne pas modifier la classification |
| Libellés et `is_biotherapy` de `atc_class` | L'équipe | Aucune licence externe | Ne pas les présenter comme ceux de l'OMS |

- Les codes ATC sont publiés sans modification. Les libellés de l'OMS ne sont jamais repris, même traduits.
- « Sur ordonnance » et « Hôpital » sont des informations dérivées, autorisées par la licence : la règle ne va jamais au-delà de ce que dit la source.
- La date affichée est celle de la base, donnée sur la page de téléchargement. Certains fichiers ont une autre date : `CIS_MITM.txt` datait du 13/10/2026 quand la base datait du 30/11/2026.
- En janvier 2027, la BDPM devient Info Médicament : le catalogue reste figé à la date du dernier import, qui est affichée, et changer de source ne demanderait qu'une nouvelle implémentation de `CatalogueSource`.

### Correspondance des statuts BDPM

L'import traduit les libellés de la BDPM en codes. Un libellé absent de ces tableaux fait échouer l'import (`status = 'failed'`) : il faut alors l'ajouter ici et dans une migration.

`medicinal_product.authorization_status` (fichier `CIS_bdpm.txt`, statut administratif de l'AMM) :

| Libellé BDPM | Code |
|---|---|
| Autorisation active | `active` |
| Autorisation abrogée | `abrogated` |
| Autorisation suspendue | `suspended` |
| Autorisation retirée | `withdrawn` |
| Autorisation archivée | `archived` |

`medicinal_product.marketing_status` (fichier `CIS_bdpm.txt`, état de commercialisation) :

| Libellé BDPM | Code |
|---|---|
| Commercialisée | `marketed` |
| Non commercialisée | `not_marketed` |

`product_presentation.marketing_status` (fichier `CIS_CIP_bdpm.txt`, état de commercialisation de la présentation) :

| Libellé BDPM | Code |
|---|---|
| Déclaration de commercialisation | `declared` |
| Déclaration d'arrêt de commercialisation | `discontinued` |
| Déclaration de suspension de commercialisation | `suspended` |
| Reprise de commercialisation | `resumed` |
| Arrêt de commercialisation (le médicament n'a plus d'autorisation) | `discontinued` |

Le dernier libellé n'était pas prévu : 165 présentations le 15/12/2026, dont 164 d'une spécialité qui n'a plus d'autorisation active. Il est traduit par `discontinued`, sans nouveau code : la perte d'autorisation se lit déjà dans `authorization_status` de la spécialité. « Reprise de commercialisation » n'apparaît dans aucune ligne ce jour-là, mais reste reconnu.

### Fichiers de la BDPM (spike du 15/12/2026)

Les fichiers réels ont été lus en entier par le lecteur de l'import (`catalog.infrastructure.bdpm`), sans aucune ligne refusée : 15 884 spécialités, 20 950 présentations, 32 379 lignes de composition, 10 702 membres de groupes génériques.

- Encodage : `CIS_CIP_bdpm.txt` est en UTF-8 avec des fins de ligne LF ; les trois autres sont en Windows-1252 (et non en Latin-1 : ils contiennent `’` et `–`) avec des fins de ligne CRLF. Le lecteur lit un fichier en UTF-8 s'il est valide, en Windows-1252 sinon.
- Colonnes séparées par des tabulations, sans en-tête : 12 pour `CIS_bdpm.txt`, 13 pour `CIS_CIP_bdpm.txt`, 8 pour `CIS_COMPO_bdpm.txt`, 5 pour `CIS_GENER_bdpm.txt`. Un autre nombre fait échouer l'import. Plus de 2 400 champs ont des espaces au début ou à la fin : le lecteur les retire.
- Taux de remboursement écrits `65%` ou `65 %`. Prix : 514 présentations ont une virgule pour les milliers (`1,466,29`) ; le plus cher vaut 66 596,25 €, ce qui tient dans `NUMERIC(10, 2)`.
- Dosage et référence de dosage vides sur 2 853 lignes de composition : stockés à `NULL`.
- `CIS_MITM.txt`, lu depuis #50 (fichier du 17/12/2026) : Windows-1252, fins de ligne CRLF, 7 colonnes, 7 855 lignes et un seul code par CIS (7 769 codes de niveau 5, 86 de niveau 4). 2 lignes citent un CIS absent de `CIS_bdpm.txt` : elles sont ignorées et journalisées en `WARN`.
- `CIS_CPD_bdpm.txt`, lu depuis #51 (fichier du 18/12/2026) : Windows-1252, fins de ligne CRLF, 2 colonnes, 28 616 lignes, 163 textes différents. Une ligne y est en double : elle est stockée une fois.
- Trois écarts entre fichiers, et ce qu'en fait l'import (#32) :
  - 5 présentations ont un CIS absent de `CIS_bdpm.txt` : elles sont ignorées, et leur nombre est journalisé en `WARN`.
  - 2 501 lignes de `CIS_GENER_bdpm.txt` (sur 10 702) ont un CIS absent de `CIS_bdpm.txt` : ces membres sont ignorés et journalisés en `WARN`. Les 1 700 groupes sont tous créés, y compris les 153 qui n'ont alors aucun membre : un groupe existe toujours pour son code, pour une future recherche groupe → spécialités.
  - 519 codes de substance ont plusieurs noms dans `CIS_COMPO_bdpm.txt` (mots inversés comme `TRAMADOL (CHLORHYDRATE DE)` et `CHLORHYDRATE DE TRAMADOL`, variantes d'orthographe, précision de forme comme `METFORMINE BASE`), alors que `substance` n'en garde qu'un. L'import garde le nom le plus fréquent ; en cas d'égalité (85 codes), le nom sans parenthèses, puis le premier dans l'ordre des caractères. Deux imports de la même source donnent donc le même nom.

### `withdrawn` et `withdrawn_at`

Ce sont deux informations différentes, qui peuvent se combiner :

- `authorization_status = 'withdrawn'` : **la source** publie la spécialité avec le statut « Autorisation retirée ». C'est une décision réglementaire (l'AMM a été retirée), et la ligne est toujours présente dans les fichiers.
- `withdrawn_at` : **le serveur** a constaté qu'un import réussi ne contenait plus la spécialité (ou la présentation). C'est la date de ce constat, pas une date réglementaire. La source ne dit pas pourquoi elle ne publie plus la ligne.

Une spécialité peut donc avoir `authorization_status = 'withdrawn'` et `withdrawn_at IS NULL` (retirée mais encore publiée), ou un autre statut et `withdrawn_at` renseigné (disparue des fichiers). Le statut garde la dernière valeur vue avant la disparition.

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
| Statut de la source | `TEXT` + `CHECK` | code normalisé, traduit à l'import depuis le libellé de la source |

Toutes les tables ont `created_at`, et celles qui peuvent changer ont `updated_at`, mis à jour par un trigger (`set_updated_at()`, défini une seule fois dans V001). Les noms de tables et de colonnes sont en anglais, en snake_case. Une clé étrangère n'a jamais `ON DELETE CASCADE` : l'import ne supprime rien, sauf les lignes de `product_substance`, de `generic_group_member`, de `product_atc`, de `dispensing_condition` et de `product_dispensing`, remplacées à chaque import.

## Évolutions prévues

| Entité | Champs | Pourquoi |
|---|---|---|
| Disponibilité | créer la table `availability` décrite plus haut | publiée dans le fichier `availability` (api-catalog.md) |
| Recherche | retirer les index trigramme, `immutable_unaccent`, `pg_trgm` et `unaccent` | QO-3 : la recherche se fait sur le téléphone |
| Interaction | remplir la table, avec une source fiable | QO-2 : décision provisoire (a) en v1, la table est prête pour la suite |
| Excipient | remplir les deux tables | selon le spike : la source les fournit-elle ? |
| Spécialité | informations importantes | QO-5 : distinguer retrait définitif et rupture temporaire |

Chaque ajout passera par une migration Flyway (`V008__xxx.sql`, etc.). Une migration appliquée n'est jamais modifiée. L'import sera isolé derrière une interface (`CatalogueSource`) : changer de source ne devrait pas changer le schéma, tant que les codes CIS et CIP restent les mêmes.

## Questions ouvertes

Prioritaires :

1. Quel prix afficher comme « prix public » : `price_eur` ou `price_with_fees_eur` ? Le CDC ne le précise pas. À trancher avec les fichiers réels.
2. Les excipients sont-ils disponibles, dans la BDPM ou dans les nouveaux fichiers ? Sinon, comment gérer les intolérances aux excipients (CDC 2.5) ?
3. Quelle source fiable pour les interactions (QO-2) ? Le thésaurus de l'ANSM n'est plus mis à jour depuis septembre 2023 et disparaît en juin 2027. Les RCP et notices structurés d'Info Médicament sont à évaluer.

Autres :

4. Résolu au spike du 15/12/2026 : les libellés réels sont ceux des tableaux de « Correspondance des statuts BDPM », plus un libellé d'arrêt de commercialisation traduit par `discontinued`. Un libellé nouveau fera échouer l'import.
5. Résolu au spike du 15/12/2026 : `generic_type` vaut 0, 1, 2 ou 4 (aucun 3) ; le sens de 2 et 4 reste à documenter.
6. Source à ajouter pour cette date : le thésaurus de l'ANSM disparaît en juin 2027.

Décidé : les colonnes de la source que l'application n'utilise pas aujourd'hui (`cip7`, `link_number`, `dispensing_fee_eur`, `sort_order`, etc.) sont conservées dans V001, leur impact est faible. L'import ne supprime jamais de ligne, sauf la composition et les membres des groupes génériques, remplacés à chaque import (#32), les codes ATC (#50) et les conditions de délivrance (#51).
