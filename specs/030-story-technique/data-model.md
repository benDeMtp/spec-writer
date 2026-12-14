# Data Model: Story fonctionnelle ou technique

## StoryNature (domaine, `domain/session`)

`FUNCTIONAL` | `TECHNICAL`. Défaut : `FUNCTIONAL`.

## Session (modifié)

| Champ | Type | Règle |
|---|---|---|
| `nature` | `StoryNature` | non nul ; `start`/`imported` reçoivent la nature choisie (défaut FUNCTIONAL) ; `importedAsIs` reçoit la nature proposée (R10) |

`withNature(StoryNature, Instant)` : copie avec `updatedAt`. Les versions existantes ne changent pas
(FR-010).

Persistance (V41) :

```sql
alter table session add column nature text not null default 'FUNCTIONAL'
    check (nature in ('FUNCTIONAL', 'TECHNICAL'));
```

## AcceptanceScenario (règle modifiée)

| Champ | Avant | Après |
|---|---|---|
| `useCaseCode` | toujours un code `UC-nn` | nul pour un cas d'acceptation de la spécification (story technique) |
| `code` | `SC-uu-nn` | `SC-00-nn` quand `useCaseCode` est nul |

Contenu stocké en JSON dans `specification_version.content` : aucune migration de données.

## Règles de validation par nature

| Règle | FUNCTIONAL | TECHNICAL |
|---|---|---|
| Au moins un use case | oui | non |
| Source valide pour chaque use case présent | oui | oui |
| Scénario NOMINAL par use case présent | oui | oui |
| Scénario rattaché à un use case | obligatoire | facultatif (`SC-00-nn`) |
| Structure d'un scénario (acteur, action, résultat) | oui | oui |
| Énoncé de story | facultatif à la lecture (inchangé) ; demandé par la consigne | non demandé ; vide = absent |
| Use case de la version courante absent de la révision | redemandé (`Discussion.missing`, dernière tentative acceptée) | non redemandé : retirer des use cases est un changement attendu |

## ProjectTechnicalIssueTypes (nouveau)

| Champ | Type | Règle |
|---|---|---|
| `projectId` | UUID | PK, FK `project` (cascade) |
| `issueTypes` | liste de chaînes | 0 à 20 types, 1 à 100 caractères, sans doublon (sans casse) |
| `updatedAt` | instant | |

```sql
create table project_technical_issue_type (
    project_id  text primary key references project (id) on delete cascade,
    issue_types text not null check (json_valid(issue_types)),
    updated_at  text not null
);
```

`proposes(issueType)` : vrai si le type figure dans la liste (comparaison sans casse) ; type nul →
faux.

## JiraIssue (modifié)

`issueType` (chaîne, nullable), lu par `issuetype` dans `ISSUE_FIELDS`. Renseigne
`linked_jira_ticket.issue_type` à l'import.

## TaskProposalRequest.Basing (modifié)

`MODULES` | `USE_CASES` | `REQUIREMENTS` (nouveau : ni modules ni use cases). En `REQUIREMENTS`,
une tâche a la base `NONE`.

## Erreur

`USE_CASE_REQUIRED` (422, action EDIT) : « Une story fonctionnelle garde au moins un use case.
Passez-la en story technique pour une spécification sans use case. »
