<!-- Correction urgente d'un bug en production : hotfix-<num-ticket> vers main (Gitflow). -->

## Bug corrigé
Closes #
<!-- Le ticket Bug concerné. ex : Closes #42 -->

## Cause et correction
<!-- D'où venait le bug et ce qui a été changé, en 2-3 phrases. -->

## Comment vérifier
1. 

## Avant de merger
- [ ] La correction est minimale (pas d'autre changement)
- [ ] Testé, pipeline vert

## Après le merge
<!-- Le pipeline de main crée le tag vX.Y.Z+1 (ex : v1.2.0 → v1.2.1), la release et publie le jar. -->
- [ ] Pipeline de main vert et release vX.Y.Z+1 créée
- [ ] MR hotfix vers dev ouverte, pour ne pas perdre la correction
