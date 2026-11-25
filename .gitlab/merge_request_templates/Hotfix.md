<!--
Correction urgente d'un bug en production : hotfix-<n° ticket>-<nom> vers main (Gitflow).
Ouverte en brouillon et remplie par le bouton hotfix:start d'un pipeline de main.
À la main : le numéro du ticket Bug après « Closes # ».
Une fois la correction committée, passer la MR en « prête » (Marquer comme prête).
Après le merge, tout est automatique : tag, release, livrable et MR de retour.
-->

## Bug corrigé
Closes #

## Cause et correction
<!-- D'où venait le bug et ce qui a été changé, en 2-3 phrases. -->

## Comment vérifier
1. Suivre les étapes « Pour reproduire » du ticket : le bug ne doit plus se produire.

## Avant de merger
- [ ] La correction est minimale (pas d'autre changement)
- [ ] Le code appelé par un autre fichier a une KDoc
