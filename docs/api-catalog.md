# API du catalogue de médicaments

Le téléphone télécharge le catalogue complet et fait toutes les recherches en local. Le serveur publie des fichiers : il n'a pas de route de recherche et ne reçoit jamais le nom d'un médicament.

Les tables du serveur sont décrites dans [data-model.md](data-model.md).

## Pourquoi la recherche reste sur le téléphone

Un nom de médicament peut révéler une maladie : c'est une donnée de santé (RGPD, art. 9). Envoyé au serveur, il partirait avec l'adresse IP du téléphone et deviendrait identifiable. Le sujet de la SAE l'exclut :

> « En termes de RGPD, les données personnelles doivent rester sur le smartphone (pas d'envoi sur serveur), donc traitement local autant que possible. »

> « Est-ce que les données peuvent transiter sur un serveur ? Non dès lors que ce sont des données qui peuvent être identifiables. »

Ne pas journaliser les recherches ne suffirait pas : le patient n'aurait aucun moyen de le vérifier. En local, la recherche marche aussi hors ligne.

## Ce que le serveur voit

| Le serveur reçoit | Le serveur ne reçoit jamais |
|---|---|
| L'adresse IP et l'heure de chaque requête (l'adresse IP reste en mémoire le temps d'une fenêtre de la limite de requêtes, une minute par défaut, sans jamais être écrite) | Un texte cherché |
| La version du catalogue du téléphone (`If-None-Match`) | Un médicament du patient |
| Le nom du fichier téléchargé | Un identifiant du téléphone ou de l'installation |
| `User-Agent: MICI` | Le modèle ou la version du téléphone |
| Les numéros des lots de notice demandés (toujours un groupe entier de 4, le même pour un téléphone) | |

Le serveur sait qu'une adresse IP utilise l'application, mais jamais quel médicament. Il n'écrit rien de ce qu'il reçoit (ni log, ni fichier, ni base). Le reverse proxy placé devant le serveur ne journalise pas les requêtes vers `/catalog`. Le téléphone n'envoie aucun identifiant, mais son groupe de lots de notice, toujours le même, permet de relier ses demandes entre elles, même depuis deux adresses IP : voir « Risques restants », dans « Notice ». L'écran « Confidentialité » de l'application reprend ce tableau.

Le téléphone vérifie lui-même qu'un médicament du patient est toujours commercialisé, sans envoyer sa liste. Les liens vers le site de l'ANSM révèlent à l'ANSM la page consultée : l'application prévient avant de les ouvrir.

## Données

Les fichiers viennent de la [page de téléchargement de la BDPM](https://base-donnees-publique.medicaments.gouv.fr/telechargement), où le serveur les télécharge lui-même (voir [Importer le catalogue](../README.md#importer-le-catalogue)). Leur contenu est décrit dans [Contenu et format des fichiers téléchargeables](https://base-donnees-publique.medicaments.gouv.fr/download/file/Contenu_et_format_des_fichiers_telechargeables_dans_la_BDM_v5.pdf).

| Fichier source | Utilisé pour | Lignes (25/11/2026) |
|---|---|---|
| `CIS_bdpm.txt` | Nom, forme, voie, commercialisation | 15 845 |
| `CIS_CIP_bdpm.txt` | Boîtes, prix, remboursement | 20 895 |
| `CIS_COMPO_bdpm.txt` | Substances et dosages | 32 297 |
| `CIS_GENER_bdpm.txt` | Groupes génériques | 10 745 |
| `CIS_MITM.txt` | Classe thérapeutique (code ATC) | 7 855 |
| `CIS_CPD_bdpm.txt` | Délivrance : sur ordonnance, à l'hôpital | 28 616 (18/12/2026) |
| `CIS_CIP_Dispo_Spec.txt` | Ruptures et arrêts de commercialisation | 725 |

`CIS_MITM.txt` liste les médicaments d'intérêt thérapeutique majeur avec leur code ATC. Les autres n'en ont pas : la classe thérapeutique n'est connue que pour 57 % des spécialités commercialisées, dont les traitements courants des MICI.

`CIS_CPD_bdpm.txt` donne les conditions de prescription et de délivrance. Le serveur en déduit « Sur ordonnance » et « Hôpital » pour la fiche ; une spécialité absente du fichier n'affiche rien (règle dans `product_dispensing` du [modèle de données](data-model.md)).

Les spécialités qui ne sont plus commercialisées sont gardées : sans elles, l'application ne reconnaîtrait plus un médicament retiré que le patient a déjà enregistré. Un import ne supprime jamais un CIS déjà connu, même si la BDPM ne le publie plus.

Sur le téléphone, un traitement garde le CIS et aussi le nom du médicament. Il reste lisible quoi qu'il arrive au catalogue : pas encore téléchargé, remplacé ou abîmé.

Sources non utilisées : les informations importantes de l'ANSM (des liens vers son site), les avis de la HAS, et le RUIM, dont le téléchargement demande un compte et qui n'apporte rien de plus pour la recherche.

L'application ne vérifie pas l'âge minimal d'un médicament : aucune source ouverte ne le donne sous une forme exploitable, il n'apparaît qu'en texte libre dans les RCP.

## Fichiers publiés

| Fichier | Contenu | Sur le téléphone | Téléchargé (gzip) |
|---|---|---|---|
| `catalog` | Spécialités, présentations, substances, génériques, codes ATC | 13,5 Mo, index compris | 1,26 Mo |
| `availability` | Disponibilité | 0,19 Mo | 15 ko |
| `notice-common` | Conservation de toutes les spécialités, rubriques 2 à 4 des traitements des MICI | 11 Mo | 2,8 Mo |
| `notice-{lot}` | Rubriques 2 à 4 des autres spécialités, 512 lots | Seulement les groupes lus | 90 ko (médiane estimée) |

La disponibilité n'est pas publiée au même rythme que le reste de la BDPM : un fichier séparé évite de retélécharger tout le catalogue quand seule elle change.

Chaque fichier est une base SQLite compressée en gzip (`.db.gz`), décompressée avec `java.util.zip`. Une table `catalog_info` donne `name`, `format`, `version`, `source_updated_on` et `generated_at`. Les codes officiels (CIS, CIP13, code de substance, code du groupe générique) servent de clés, sans `id` technique.

`catalog` ne garde que les colonnes dont l'application se sert. Les autres restent dans la base du serveur ([data-model.md](data-model.md)).

| Table | Colonnes | Utilisées pour |
|---|---|---|
| `medicinal_product` | `cis_code`, `name`, `pharmaceutical_form`, `administration_routes`, `authorization_status`, `marketing_status`, `withdrawn_at`, `hospital_only`, `prescription_only` | La recherche et la fiche ; « commercialisé en France » ; l'alerte « médicament retiré » (QO-5) ; la rubrique « Délivrance » (#51) |
| `product_presentation` | `cip13`, `cis_code`, `label`, `marketing_status`, `reimbursement_rate_percent`, `price_with_fees_eur` | Le prix et le remboursement de chaque boîte (F-TRAIT-3) ; le lien avec `availability` |
| `substance` | `substance_code`, `name` | La recherche par molécule ; les allergies (F-TRAIT-4) |
| `product_substance` | `cis_code`, `substance_code`, `nature` | La substance de la fiche ; les allergies |
| `generic_group_member` | `group_code`, `cis_code`, `generic_type` | La redirection vers les génériques (F-TRAIT-5) |
| `product_atc` | `cis_code`, `atc_code` | Le code ATC de chaque spécialité, qui donne sa classe dans `atc_class` |
| `atc_class` | `atc_prefix`, `label`, `is_biotherapy` | La classe sous chaque résultat et sur la fiche, et l'étiquette « Biothérapie » (#50) |

La BDPM ne donne pas le libellé des classes ATC : l'équipe tient ceux utiles à MICI (#50, liste dans `atc_class` du [modèle de données](data-model.md)). Le téléphone prend la ligne de `atc_class` dont `atc_prefix` est le plus long début du code ATC. Sans ligne, il n'affiche ni classe ni étiquette.

Ce qui n'est pas publié, et pourquoi :

- le prix sans honoraires et les honoraires : l'application affiche le prix payé en pharmacie, honoraires compris ;
- le dosage et sa référence : aucun écran ne les affiche, et le dosage seul coûterait 128 ko compressés. S'il faut l'afficher un jour, il sera ajouté au format ;
- l'élément pharmaceutique et le numéro de liaison : ils ne servent qu'à la clé du serveur ;
- le libellé et l'ordre des groupes génériques, le CIP7 et la date d'autorisation : aucun écran ne les affiche.

Dans `catalog`, la clé de `product_substance` est (`cis_code`, `substance_code`, `nature`). Les lignes qui ne diffèrent que par les colonnes retirées sont fusionnées : sur la BDPM du 14/12/2026, 1 214 couples (spécialité, substance, nature) avaient plusieurs dosages, et n'ont plus qu'une ligne.

Les présentations retirées (`withdrawn_at` renseigné) ne sont pas publiées. Les spécialités retirées le sont, avec leur `withdrawn_at`, pour l'alerte « médicament retiré » (QO-5). Une spécialité retirée peut donc n'avoir aucune présentation, ni prix : la fiche doit le prévoir.

Valeurs des colonnes, SQLite n'ayant ni booléen ni date :

- `administration_routes` : les voies séparées par `;`, comme dans la BDPM (`cutanée;orale`), `NULL` si la source n'en donne pas.
- `withdrawn_at` et `generated_at` : instant ISO 8601 en UTC (`2026-12-18T03:00:00Z`) ; `source_updated_on` : date ISO (`2026-11-27`).
- `hospital_only`, `prescription_only` et `is_biotherapy` : `1` ou `0`. `hospital_only` et `prescription_only` valent `NULL` pour une spécialité sans condition de délivrance : la fiche n'affiche alors rien (#51).

Tant que le premier fichier n'est pas déployé, le format 1 peut encore changer sans passer à `/v2/`.

`availability` contient la table `availability`.

Clés de `product_substance` sur le serveur et de `availability`, vérifiées sur les fichiers du 27/11/2026 :

- `product_substance` : (`cis_code`, `pharmaceutical_element`, `substance_code`, `link_number`). Le couple (CIS, code de substance) n'est pas unique : 1 527 couples reviennent plusieurs fois. Une même substance peut être dans plusieurs éléments pharmaceutiques d'une spécialité (granules et gouttes d'un médicament homéopathique), ou à deux dosages dans le même élément, avec deux numéros de liaison.
- `availability` : `cip13` quand la ligne de la BDPM en donne un, sinon `cis_code` (`UNIQUE (cip13)` et `UNIQUE (cis_code) WHERE cip13 IS NULL`). Un `cip13` vide (`NULL`) veut dire que le statut vaut pour toutes les présentations du CIS : c'est le cas de 687 lignes sur 725. Aucun CIS n'a à la fois une ligne avec CIP13 et une ligne sans.
- La source répète 25 clés de `availability` sur deux lignes : 21 ne diffèrent que par la date de mise à jour (dont 5 lignes identiques), 4 gardent un épisode plus ancien. L'import garde la ligne dont la date de mise à jour est la plus récente.

`format` est la version du schéma. Le serveur l'écrit aussi dans `PRAGMA user_version` de chaque fichier : le téléphone refuse un fichier dont `user_version` n'est pas le format qu'il attend. Le format apparaît dans le chemin (`/catalog/v1/`) : un nouveau schéma est publié sous `/v2/`, à côté de `/v1/`, tant qu'une ancienne version de l'application en a besoin. `version` est la version du contenu, c'est-à-dire l'identifiant de l'import (`catalog_import`) qui a produit le fichier. Un import qui ne change rien ne crée pas de version.

Le téléphone télécharge toujours le fichier complet, jamais une différence : un delta obligerait à calculer et appliquer des différences, avec un risque de catalogue incohérent si une étape échoue, pour un gain faible sur 1,26 Mo.

## Notice : conservation, conseils et effets indésirables

Décision du 14/12/2026 (#52). La fiche d'un médicament montre le texte de la notice tel quel, sans résumé de l'équipe (CDC 2.8), avec sa source et sa date.

### Sources

| Source | Utilisée pour | Conditions |
|---|---|---|
| [RCP et notices de médicaments en HTML — Info Médicament](https://www.data.gouv.fr/datasets/rcp-et-notices-de-medicaments-en-html-info-medicament) (ANSM) | Notices de 12 083 des 13 631 spécialités commercialisées, dont 2 014 des 2 126 produits européens (export du 08/12/2026) | Licence non indiquée : réutilisation libre des informations publiées par une administration (CRPA, titre II du livre III), sans altération, avec la source et la date (analyse de l'équipe) |
| Pages de la BDPM | Notices des 1 436 autres spécialités absentes du jeu ANSM | Licence ouverte |

Dans tous les cas, le texte n'est ni modifié ni résumé, et la source et la date de mise à jour sont affichées. La date est celle de la notice ; si la source n'en donne pas, c'est celle de l'export.

Les 112 produits européens absents du jeu ANSM n'ont pas de texte. Pour eux, la BDPM ne donne que le lien vers l'information produit de l'EMA : un PDF qui réunit le RCP et la notice, dans toutes les langues. En extraire les rubriques sans altérer le texte serait trop fragile : la fiche montre le lien « Lire la notice complète », après l'avertissement.

### Mise à jour

- Chaque semaine, le serveur lit le manifeste du jeu ANSM (2 ko). Il ne télécharge les notices (267 Mo) que si l'export a changé, et vérifie leur `sha256`.
- Le jeu n'annonce pas de fréquence de mise à jour : il a été créé le 03/12/2026 et mis à jour une fois, le 08/12/2026. Si aucun nouvel export n'arrive pendant 2 mois, l'import prend toutes les notices sur la BDPM.
- La BDPM ne propose pas les notices en fichier : le secours lit les pages une par une, au plus une par seconde, une fois par mois (le rythme de la BDPM). Cela fait 1 436 pages aujourd'hui (environ 25 minutes), et 11 505 si tout passe sur la BDPM (environ 3 h 15). Dans ce dernier cas, les 2 126 produits européens n'ont plus que le lien vers l'EMA.
- Les pages sont aujourd'hui à l'adresse `/medicament/{CIS}/extrait`, vers laquelle l'ancienne adresse `affichageDoc.php` redirige. Info Médicament doit remplacer la BDPM : si les adresses changent, l'import garde les notices déjà importées et le signale (#54).
- Les notices n'ont pas le rythme de la BDPM. `notice-common` et les lots ont donc leur propre version dans le manifeste, comme `availability` : une notice modifiée est publiée sans nouveau catalogue, et un nouveau catalogue ne fait pas retélécharger les notices. Les entrées du manifeste, l'`ETag` et les routes des lots sont précisés dans #53 à #56.

### Fichier commun : conservation et traitements des MICI

Le fichier `notice-common` est téléchargé par tous : le serveur ne sait pas quelle notice y est lue. Il contient :

- la rubrique 5 (« Comment conserver ») de toutes les spécialités : 644 caractères en moyenne, environ 2 Mo compressés ;
- les rubriques 2 à 4 des 247 spécialités commercialisées qui traitent les MICI et ont une notice : 243 du jeu ANSM et 4 lues sur la BDPM ; 0,78 Mo compressé, mesuré sur les 243. L'application est faite pour les patients MICI : si ces notices étaient dans des lots, ces lots seraient presque toujours les vrais.

Liste établie d'après le [guide ALD 24 de la HAS](https://www.has-sante.fr/upload/docs/application/pdf/2008-06/lap_crohn_web.pdf) et ses avis sur les biothérapies (par exemple [Stelara](https://www.has-sante.fr/jcms/p_3473772)), avec les codes de l'[index ATC de l'OMS](https://atcddd.fhi.no/atc_ddd_index/). Le code ATC n'est connu que pour 57 % des spécialités : la liste est faite par substance, et le code sert à la vérifier.

| Classe | Substances | Code ATC | Spécialités avec notice dans le jeu ANSM |
|---|---|---|---|
| Aminosalicylés | mésalazine, sulfasalazine, olsalazine | A07EC | 22 |
| Corticoïde à action locale | budésonide, voie orale ou rectale | A07EA06 | 9 |
| Anti-TNF | infliximab, adalimumab, golimumab | L04AB | 48 |
| Anti-intégrine | védolizumab | L04AG05 | 3 |
| Anti-interleukines | ustékinumab, risankizumab, guselkumab, mirikizumab | L04AC | 37 |
| Inhibiteurs de JAK | tofacitinib, upadacitinib, filgotinib | L04AF | 8 |
| Modulateurs S1P | ozanimod, étrasimod | L04AE | 1 |
| Thiopurines | azathioprine, mercaptopurine | L04AX01, L01BB02 | 8 |
| Autres immunosuppresseurs | méthotrexate (hors chimiothérapie), ciclosporine (hors collyre) | L04AX03, L04AD01 | 65 |
| Corticoïdes | prednisone, prednisolone, méthylprednisolone par voie orale ; hydrocortisone, bétaméthasone par voie rectale | H02AB, A07EA | 42 |

Les corticoïdes, le méthotrexate et la ciclosporine servent aussi pour d'autres maladies, mais les laisser dans les lots ferait ressortir les patients MICI qui les prennent.

### Conseils et effets indésirables des autres médicaments : par lots

Les rubriques 2 à 4 font en moyenne 14 500 caractères par spécialité, 175 Mo en tout : trop pour un fichier téléchargé par tous. Le serveur publie celles des autres spécialités en 512 lots : 11 840 notices du jeu ANSM et 1 432 lues sur la BDPM, soit 13 272 (les 4 autres notices de la BDPM traitent les MICI et vont dans `notice-common`). Le lot d'une spécialité est son CIS modulo 512 ; un lot contient environ 26 spécialités.

| Lot compressé (estimé le 14/12/2026) | Médiane | Maximum |
|---|---|---|
| Texte seul | 90 ko | 171 ko |
| Avec paragraphes et listes | environ 25 % de plus | |

Les notices de la BDPM ne sont pas encore lues : pour l'estimation, chacune est remplacée par une notice nationale du jeu ANSM tirée au hasard. Sans elles, la médiane mesurée est de 81 ko.

- Chaque téléphone répartit une seule fois les 512 lots en 128 groupes de 4, au hasard, à partir d'un secret qu'il garde. Ouvrir un médicament demande toujours le groupe entier de son lot : les 4 requêtes partent en parallèle, dans un ordre mélangé.
- Les 4 lots d'un groupe donnent exactement la même requête : ouvrir des médicaments de plusieurs lots du même groupe ne fait ressortir aucun lot.
- Les lots restent sur le téléphone jusqu'à la version suivante des notices.
- Le serveur voit un groupe de 4 lots, sans savoir lequel est lu, ni quelle spécialité de ce lot (environ 26 par lot).
- Le lien « Lire la notice complète » reste en dernier recours (notice absente, lot indisponible, jamais sur un `429` : voir « Routes »), après l'avertissement : le site de l'ANSM ou de l'EMA saura quel médicament est consulté.

Risques restants, acceptés :

- Une adresse IP qui utilise l'application est probablement celle d'un patient MICI : les lots n'y changent rien.
- Un groupe couvre environ 104 spécialités, mais elles ne sont pas toutes aussi probables : un médicament souvent pris avec une MICI (fer, vitamine D, antidouleur) rend son lot plus probable que les trois autres. Cette probabilité n'est pas chiffrée.
- La répartition en groupes est propre à chaque téléphone et ne change pas : deux demandes du même groupe viennent probablement du même téléphone, même depuis deux adresses IP. Le groupe ne dit toujours pas quel médicament est lu.
- Une substance des MICI qui n'est pas dans la liste passe par les lots jusqu'à ce qu'on l'ajoute.

## Routes

Les routes sont publiques, sans authentification : elles ne servent que des fichiers publics et immuables, qui se mettent en cache. Aucune route ne reçoit de paramètre de requête, de cookie ou de corps.

Chaque adresse IP a deux limites, décidées dans QO-1 du cahier des charges (#58), chacune avec son propre compteur :

| Limite | Routes | Par défaut | Variables |
|---|---|---|---|
| `requests` | Manifeste et autres routes légères | 60 requêtes par minute | `RATE_LIMIT_REQUESTS`, `RATE_LIMIT_REQUESTS_WINDOW_SECONDS` |
| `downloads` | Fichiers du catalogue (environ 1,26 Mo chacun) | 10 téléchargements par minute | `RATE_LIMIT_DOWNLOADS`, `RATE_LIMIT_DOWNLOADS_WINDOW_SECONDS` |

Une route est placée sous l'une des deux avec `limitedPerIp(IpLimit.REQUESTS)` ou `limitedPerIp(IpLimit.DOWNLOADS)` (`plugins/RateLimiting.kt`). Au-delà, le serveur répond `429` avec `Retry-After`. Le compteur d'une adresse reste en mémoire jusqu'à la fin de sa fenêtre, puis il est oublié. Il n'est jamais écrit : ni log, ni fichier, ni base. Le plugin de Ktor écrit l'adresse dans ses logs de niveau DEBUG et TRACE : `logback.xml` les coupe, et `IpAddressPrivacyTest` vérifie qu'aucun log ne la contient.

Les deux chiffres sont larges, car beaucoup de téléphones peuvent partager une même adresse IP : celle d'un opérateur mobile (CGNAT en 4G) ou du Wi-Fi d'un hôpital, où se retrouvent justement des patients MICI. Ouvrir une fiche demande déjà 4 requêtes (un groupe de lots). Un téléphone ne télécharge un fichier du catalogue qu'à une nouvelle version, une fois par mois environ : 10 par minute laisse passer de nombreux téléphones derrière la même adresse, tout en empêchant un client seul de télécharger le catalogue en boucle (plus de 12 Mo par minute). Les chiffres seront ajustés après le déploiement, sans changer le code.

Derrière le reverse proxy, le serveur voit l'adresse du proxy pour toutes les requêtes. Avec `TRUSTED_PROXY=true`, il prend l'adresse du téléphone dans la dernière valeur de `X-Forwarded-For`, celle qu'ajoute le proxy. Sans ce réglage (par défaut), il ignore cet en-tête : n'importe quel client pourrait l'écrire pour changer d'adresse à chaque requête et échapper à la limite. Ne l'activer que si le serveur n'est joignable qu'à travers le proxy.

Risque accepté : une attaque DDoS menée depuis plusieurs machines n'est pas arrêtée par ces limites, et reste à la charge de l'hébergeur.

Sur un `429`, le téléphone attend le nombre de secondes de `Retry-After`, puis réessaie. Un `429` n'est jamais traité comme un lot indisponible : il n'ouvre jamais le lien « Lire la notice complète », car le site de l'ANSM apprendrait quel médicament est consulté.

| Route | `operationId` | Réponses |
|---|---|---|
| `GET /catalog/v1/manifest` | `getCatalogManifest` | `200` ; `304` si le téléphone est à jour ; `503` si aucun fichier n'est encore généré ; `429` au-delà de la limite `requests` |
| `GET /catalog/v1/files/{fileName}` | `downloadCatalogFile` | `200` ; `404` si le nom n'est pas un fichier publié ; `429` au-delà de la limite `downloads` |

### Manifeste

Le manifeste est envoyé avec `Cache-Control: no-cache` : un cache peut le garder, mais doit le revalider auprès du serveur avant chaque usage.

Le téléphone envoie `If-None-Match` avec l'`ETag` de sa dernière réponse, par exemple `"42-2026-11-20-9f2c41ab_318-2026-11-03-07d5e6b8"` : pour chaque fichier, sa version, la date de sa source (`unknown` si elle est inconnue) et les 8 premiers caractères de son `sha256`, séparés de ceux du fichier suivant par `_`. La date en fait partie car elle peut changer sans nouvelle version (#41) : avec les seules versions, le serveur répondrait `304` et le téléphone garderait l'ancienne date. Le `sha256` en fait partie car une même version peut être republiée avec un autre contenu, par exemple si la base du serveur est recréée. Si rien n'a changé, le serveur répond `304` sans corps. Sinon :

```json
{
  "format": 1,
  "files": [
    {
      "name": "catalog",
      "version": 42,
      "sourceUpdatedOn": "2026-11-20",
      "path": "/catalog/v1/files/catalog-42-9f2c41ab.db.gz",
      "sizeBytes": 1260000,
      "sha256": "…"
    },
    {
      "name": "availability",
      "version": 318,
      "sourceUpdatedOn": "2026-11-03",
      "path": "/catalog/v1/files/availability-318-07d5e6b8.db.gz",
      "sizeBytes": 15000,
      "sha256": "…"
    }
  ]
}
```

### Fichiers

Le serveur répond avec `Content-Type: application/gzip` et `Cache-Control: public, max-age=31536000, immutable`, et garde les 3 dernières versions de chaque fichier.

Le nom d'un fichier contient sa version et les 8 premiers caractères de son `sha256` : `catalog-42-9f2c41ab.db.gz`. Un autre contenu, même republié sous la même version, a donc une autre adresse, et un cache peut garder chaque fichier un an.

Il cherche `{fileName}` dans la liste des fichiers qu'il a publiés et ne construit jamais de chemin à partir de ce paramètre : un nom comme `../.env` reçoit `404` sans lecture du disque.

### Documentation OpenAPI

Chaque route est décrite avec `describe { }` (Ktor 3.6.0, module `routing-openapi`) : le compilateur vérifie la description, sans dépendance externe ni fichier `openapi.yaml` à garder d'accord avec le code. Essai validé sur la route du manifeste (#42) : `ApiDocsTest`, ktlint et detekt l'acceptent. La façon d'écrire une description est dans [Documenter une route](api-docs.md#documenter-une-route).

## Recherche sur le téléphone

L'index `product_fts` est un index FTS5 avec le tokenizer `trigram` (`remove_diacritics 1`), sur le nom des spécialités et de leurs substances. Le téléphone le construit lui-même : il n'est pas dans le fichier `catalog`. À partir de 3 lettres, il trouve un médicament par n'importe quelle partie du nom, sans tenir compte des accents ni de la casse. Pour 1 ou 2 lettres, l'application cherche par début de nom.

Les substances sont indexées parce que beaucoup de patients connaissent la molécule plutôt que le nom commercial : « adalimumab » n'apparaît dans aucun nom de spécialité, mais trouve HUMIRA.

`product_fts` est sans contenu (`content=''`) : il garde l'index mais pas le texte, et son `rowid` est le CIS en entier. Ses colonnes sont vides à la lecture, et un `LIKE` sur elles ne trouve rien. La recherche relit donc le nom dans `medicinal_product`.

À partir de 3 lettres, le texte tapé est passé à `MATCH` entre guillemets, par exemple `"praz"`, avec chaque guillemet tapé doublé. Il est alors cherché tel quel, même s'il contient `AND`, `OR`, `NOT` ou un caractère spécial de FTS5.

```sql
SELECT m.cis_code, m.name
FROM product_fts f
JOIN medicinal_product m ON m.cis_code = printf('%08d', f.rowid)
WHERE product_fts MATCH ?
ORDER BY m.name;
```

Pour 1 ou 2 lettres, la recherche porte sur le début du nom. Le texte tapé y est passé avec `%`, `_` et `\` précédés d'un `\`, pour qu'ils soient cherchés tels quels et non comme des jokers de `LIKE` :

```sql
SELECT cis_code, name FROM medicinal_product WHERE name LIKE ? || '%' ESCAPE '\' ORDER BY name;
```

Sur la BDPM du 14/12/2026, « praz » (335 résultats), « adalimumab » (46) et « humira » (5) donnent les mêmes résultats qu'avec un index qui garde le texte. Aucun nom ne commence par une lettre accentuée : le début de nom n'a pas besoin d'ignorer les accents.

Le téléphone construit aussi les index secondaires : présentations et génériques par CIS, composition par substance. Mesures sur la BDPM du 30/11/2026, avec le fichier produit par `importCatalog` :

| Index | Téléchargé (gzip) | Sur le téléphone |
|---|---|---|
| Publiés dans `catalog` | 6,01 Mo | 12,9 Mo |
| Construits sur le téléphone | 1,26 Mo | 13,5 Mo |

L'index trigramme se compresse mal : le publier multiplierait le téléchargement par 4,8. Sur le téléphone, le fichier est plus gros de 0,56 Mo, parce que le serveur passe un `VACUUM` sur ce qu'il publie, et que le téléphone n'en passe pas après la construction : le `VACUUM` peut demander jusqu'à deux fois la taille du fichier en place libre, pour 4 % de gain.

La construction prend 0,2 s sur un PC. Sur un téléphone Android 7, elle prendrait 2 à 5 s : c'est une estimation au jugé, pour un PC 5 à 10 fois plus rapide. Elle se fait en arrière-plan, jamais sur le thread de l'interface, une fois par version.

Méthode de mesure : le fichier `catalog-<version>-<sha256>.db.gz` produit par `importCatalog` est décompressé, puis les index et `product_fts` ci-dessus y sont construits avec `sqlite3` (temps donné par `.timer on`). La ligne « Publiés dans `catalog` » ajoute un `VACUUM` et une compression gzip de niveau 6, celle du serveur.

Le tokenizer `trigram` avec `remove_diacritics` demande SQLite 3.45 ou plus. Le SQLite d'Android 7 (`minSdk = 24`) est en 3.9. Le catalogue est donc ouvert avec SQLCipher, que l'application embarque déjà, et une passphrase vide : il n'est pas chiffré, puisque ses données sont publiques. Il reste dans un fichier séparé de `mici.db`.

SQLCipher 4.20.0 (`net.zetetic:sqlcipher-android`) embarque SQLite 3.54.1, avec FTS5 et `remove_diacritics` (vérifié le 27/11/2026).

## Mise à jour sur le téléphone

Le catalogue n'est pas livré dans l'APK : l'application le télécharge au premier lancement. Sans réseau, elle ne bloque pas. Seules la recherche et la fiche d'un médicament affichent « Catalogue pas encore téléchargé », avec un bouton « Réessayer ».

1. Au plus une fois par 24 heures, avec du réseau, l'application demande le manifeste.
2. Elle télécharge chaque fichier dont le `sha256` dans le manifeste n'est pas celui du fichier qu'elle a déjà, même si la version est la même. Elle suit le `path` du manifeste et ne construit jamais le nom du fichier.
3. Elle vérifie la taille et le `sha256`, décompresse dans un fichier temporaire, vérifie `PRAGMA user_version` et `PRAGMA quick_check`, puis construit les index et `product_fts` dans ce fichier. Elle ferme ensuite la connexion SQLCipher au catalogue, remplace l'ancien fichier par un renommage, puis rouvre la connexion. Pendant ce temps, une recherche attend la réouverture. Au moindre échec, y compris par manque de place, elle supprime le fichier temporaire et garde l'ancien catalogue.
4. Elle affiche la date de la source, par exemple « Catalogue mis à jour le 20/11/2026 ».

Pendant la mise à jour, le téléphone garde à la fois l'ancien catalogue, le fichier téléchargé et le fichier temporaire : environ 28 Mo au pic.

## Génération sur le serveur

- Après chaque import réussi, le serveur génère les fichiers SQLite depuis PostgreSQL avec `org.xerial:sqlite-jdbc`, sans index de recherche, puis calcule leur `sha256` (`GenerateCatalogFiles`). Les lignes sont lues en une transaction `REPEATABLE READ` depuis le dernier import réussi : un import qui se termine pendant la génération n'y apparaît pas.
- La génération est lancée par `./gradlew importCatalog`, juste après l'import, et par chaque mise à jour automatique (#59), même quand la BDPM n'a pas changé : une génération qui a échoué après un import est ainsi refaite à la mise à jour suivante, et un contenu identique ne crée pas de version.
- Il calcule aussi une empreinte du contenu, sur les lignes triées par clé, sans `generated_at`. Si elle est la même que celle de la dernière version, le fichier généré est effacé et aucune version n'est créée. Exception : si le fichier de la dernière version a disparu du disque, il est republié. Sans nouvel import, il garde la même version et sa ligne est remplacée ; si son contenu a changé, l'ancien fichier de cette version est effacé une fois le nouveau en place. Sinon, il prend la version du nouvel import et l'ancienne ligne est retirée.
- Si seule la date de la source a changé, `source_updated_on` est mis à jour sur la dernière version, sans nouveau fichier. Le manifeste donne donc la bonne date sans faire retélécharger le fichier : c'est elle que le téléphone affiche, pas celle de `catalog_info`.
- Un fichier est construit dans le dossier `CATALOG_FILES_DIR` sous un nom temporaire (`.catalog-….db.gz.part`), puis renommé en `catalog-<version>-<sha256>.db.gz`, avec les 8 premiers caractères de son `sha256`, et ajouté à la table `catalog_file`. Un fichier à moitié écrit n'est donc jamais proposé. Les versions au-delà des 3 dernières sont retirées de la table, puis effacées du disque.
- Avant #66, le nom ne contenait pas le `sha256` (`catalog-42.db.gz`). La génération suivante republie la dernière version sous son nouveau nom, mais ne supprime pas ces anciens fichiers : les effacer une fois à la main dans `CATALOG_FILES_DIR`.
- Si la génération échoue, l'import reste réussi et les versions déjà publiées ne changent pas.
- `availability` n'est pas encore généré : sa table n'existe pas encore (voir [data-model.md](data-model.md#évolutions-prévues)).
- Le serveur ne journalise pas les deux routes.
- Les fichiers de la BDPM n'ont pas tous le même encodage (vérifié le 27/11/2026). L'import lit chacun avec le sien, et sépare les colonnes aux tabulations.
  - `CIS_CIP_bdpm.txt` est en UTF-8, avec des fins de ligne LF. Lu en Windows-1252, il ne lève aucune erreur mais donne « comprimÃ© ».
  - Les cinq autres sont en Windows-1252, avec des fins de ligne CRLF. Ce n'est pas du Latin-1 : `CIS_COMPO_bdpm.txt` contient par exemple l'apostrophe `’` (octet `0x92`, « 100 unités d’insuline asparte »), qui n'existe pas en Latin-1.
- Dans la BDPM, les prix utilisent la virgule pour les milliers et pour les décimales : `1,466,29` vaut 1 466,29 €. Seule la dernière virgule est la décimale.
