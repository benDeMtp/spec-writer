# Data Model: Statut d'une story pas encore rédigée

Aucun changement de données ni de migration.

## Statut d'implémentation (existant)

Il est porté par la story (`session.implementation_status`, `session.implemented_at`), qu'elle ait
une version ou non.

| Statut | Libellé | Effet |
|---|---|---|
| `DRAFT` | Brouillon | — |
| `READY` | Prête | La story est proposée aux agents de code. |
| `IN_PROGRESS` | En cours | La story est proposée aux agents de code. |
| `IMPLEMENTED` | Implémentée | La story est verrouillée. Sa date d'implémentation est gardée, et elle est dite « Terminée ». |

### Transitions (inchangées)

- L'utilisateur peut passer de n'importe quel statut à n'importe quel autre.
- Quitter `IMPLEMENTED` demande une confirmation.
- Avec des tâches suivies, l'utilisateur ne peut pas choisir `IN_PROGRESS` ni `IMPLEMENTED`.
- Revenir à `DRAFT`, ou à `READY` depuis un statut plus avancé, suspend le suivi des tâches.

### Écritures refusées sur une story `IMPLEMENTED`

- Liste existante, inchangée.
- Ajoutées par la 032 :
  - lancer la rédaction (`StartQuestioning`) ;
  - reprendre le texte du ticket (`RefreshImportedText`).
