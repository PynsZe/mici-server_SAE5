<!--
Ce modèle s'applique tout seul à chaque MR.
Les commentaires comme celui-ci servent à expliquer quoi écrire :
ils ne s'affichent pas une fois la MR créée, pas besoin de les effacer.

Titre de la MR : reprendre le titre du ticket (ex : Add CONTRIBUTORS.md).
Pour une release (release-X.Y.Z vers main), choisir plutôt le modèle Release.
-->

## Ticket
Closes #
<!--
Mettre le numéro du ticket juste après le #.
Grâce au mot "Closes", le ticket se fermera tout seul quand la MR sera mergée.
GitLab lit aussi ce commentaire : les exemples gardent n° au lieu d'un vrai numéro.
- ticket du même dépôt : Closes #n°
- ticket d'un autre dépôt : Closes gitlab-profile#n°
- si la MR ne termine pas le ticket : Related to #n° (le ticket reste ouvert)
-->

## Ce qui change
<!--
Ce que fait la MR et pourquoi, en 2 ou 3 phrases.
Le relecteur doit comprendre sans ouvrir le code.
ex : Ajout de l'écran qui liste les médicaments du patient.
Les données sont lues depuis la base locale, rien n'est envoyé au serveur.
-->

## Comment tester
1. 
<!--
Les étapes pour que le relecteur vérifie que ça marche.
ex :
1. lancer l'app
2. ajouter un médicament prévu dans 2 minutes
3. vérifier que la notification arrive à l'heure
Pour de la doc ou de la config : expliquer quoi regarder.
-->

## Captures
<!--
Pour un changement d'interface : une capture avant / après.
Glisser l'image directement ici. À supprimer si rien à montrer.
-->

## Commits
%{all_commits}
<!-- Rempli automatiquement avec la liste des commits de la branche, rien à faire. -->

## Avant de merger
<!--
À cocher par l'auteur.
Le PO relit et approuve les MR des autres membres, un autre membre de l'équipe celles du PO.
Puis le PO fusionne, avec le commentaire d'acceptation (CONTRIBUTING.md de gitlab-profile, section 7).
-->
- [ ] Le pipeline est vert
- [ ] Les critères du ticket sont remplis
- [ ] Aucune donnée personnelle n'est envoyée au serveur
- [ ] Le ticket est à jour (cases cochées, temps passé)
