# MICI Server
Serveur Kotlin du projet MICI (SAE5, Équipe 2 TD1).

## Écrire ses commits

On suit les **Conventional Commits** ([guide](https://blog.stephane-robert.info/docs/developper/conventional-commits/)).

Format : `type(scope): description`

| Type | Quand l'utiliser |
|---|---|
| `feat` | Nouvelle fonctionnalité |
| `fix` | Correction de bug |
| `docs` | Documentation (README…) |
| `style` | Mise en forme du code, sans changer la logique |
| `refactor` | Amélioration du code, sans changer le comportement |
| `test` | Ajout ou modification de tests |
| `chore` | Tâches annexes (config, dépendances…) |
| `ci` | Pipeline GitLab CI |

Exemples :
- `feat(api): ajout de l'endpoint médicaments`
- `fix(db): correction de l'import des données`
- `docs: mise à jour du README`

Le `(scope)` est facultatif : il précise la partie du code concernée.

## Activer le hook (obligatoire)

À faire **une seule fois** après avoir cloné le projet :

```bash
git config core.hooksPath .githooks
```

Ensuite, un commit mal écrit est refusé avec un message qui explique le bon format. Il suffit de recommencer le commit avec un message correct.