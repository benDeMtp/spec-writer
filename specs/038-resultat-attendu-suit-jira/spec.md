# Feature Specification: Le résultat attendu d'une tâche suit sa description Jira

**Feature Branch**: `feature/041-resultat-attendu-suit-jira`

**Created**: 2026-12-22

**Status**: Draft

**Input**: User description: "Le résultat attendu (outcome) d'une sous-tâche suit sa description Jira une fois la tâche créée."

## Contexte

Une tâche d'une spécification (015) porte deux textes :

- son **résultat attendu**, proposé puis validé dans spec-writer, recopié comme description initiale
  de la sous-tâche à sa création dans Jira ;
- la **description** de la sous-tâche, relue dans Jira à chaque appel d'un agent et à chaque
  ouverture de l'écran des tâches.

Une fois la sous-tâche créée, le résultat attendu est figé : il ne peut plus être modifié ni
régénéré. Constat sur un projet réel : après une décision métier, les descriptions ont été
corrigées dans Jira, mais les agents de code reçoivent toujours, à côté de la description à jour,
l'ancien résultat attendu, qui la contredit. Rien ne permet de le remettre d'accord.

Décision : une fois la tâche créée, **Jira fait foi**. Le résultat attendu suit la description de
la sous-tâche.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Un agent reçoit un résultat attendu conforme à Jira (Priority: P1)

Un agent de code demande la tâche suivante d'une feature. La description de la sous-tâche a été
corrigée dans Jira après sa création. L'agent reçoit un résultat attendu qui reprend la description
corrigée, et non plus l'ancienne formulation.

**Why this priority**: c'est le défaut constaté : deux textes contradictoires sur la même tâche
font travailler l'agent sur une décision abandonnée.

**Independent Test**: créer une tâche dans un Jira simulé, modifier sa description dans Jira,
appeler la tâche suivante par l'API des agents : le résultat attendu est la nouvelle description.

**Acceptance Scenarios**:

1. **Given** une tâche créée dont la description Jira a été modifiée, **When** un agent lit la
   feature ou demande la tâche suivante, **Then** le résultat attendu est la description Jira.
2. **Given** une tâche créée dont la description Jira était déjà relue avant cette évolution et
   diffère du résultat attendu stocké, **When** la relecture suivante a lieu, **Then** le
   résultat attendu est corrigé sans aucune action de l'utilisateur.
3. **Given** une description Jira identique au résultat attendu, **When** la relecture a lieu,
   **Then** rien ne change.

---

### User Story 2 - L'écran des tâches montre le même texte (Priority: P2)

L'utilisateur ouvre l'écran des tâches d'une story : chaque tâche créée affiche comme résultat
attendu le texte de sa sous-tâche Jira.

**Why this priority**: l'utilisateur et les agents doivent voir le même texte ; il découle de la
même relecture.

**Independent Test**: après modification d'une description dans Jira, ouvrir l'écran des tâches :
le résultat attendu affiché est la nouvelle description.

**Acceptance Scenarios**:

1. **Given** une description modifiée dans Jira, **When** l'utilisateur ouvre l'écran des tâches,
   **Then** le résultat attendu affiché est la nouvelle description.

### Edge Cases

- **Description vidée dans Jira** : le résultat attendu reste celui connu (un texte vide n'est pas
  une consigne).
- **Description plus longue que la limite du résultat attendu (300 caractères)** : le résultat
  attendu en reprend le début et signale qu'il est coupé ; la description entière reste servie aux
  agents comme aujourd'hui.
- **Sous-tâche introuvable ou Jira injoignable** : rien ne change (aucune description relue).
- **Tâche pas encore créée dans Jira** : son résultat attendu reste modifiable et inchangé par
  cette évolution.
- **Différences de mise en forme seules** (texte Jira relu en Markdown) : le résultat attendu
  prend le texte tel que relu ; c'est un remplacement unique, ensuite stable.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: À chaque relecture des sous-tâches dans Jira, pour chaque tâche créée dont la
  description relue n'est pas vide, le résultat attendu DOIT devenir le texte de cette description
  s'il en diffère.
- **FR-002**: Une description plus longue que 300 caractères DOIT donner un résultat attendu coupé
  à 300 caractères au plus, terminé par une marque visible de coupure.
- **FR-003**: Une description vide, une sous-tâche introuvable ou un Jira injoignable NE DOIVENT
  PAS modifier le résultat attendu.
- **FR-004**: Les tâches non créées NE DOIVENT PAS être concernées.
- **FR-005**: La description complète servie aux agents DOIT rester inchangée.
- **FR-006**: La description des outils des agents DOIT dire que le résultat attendu d'une tâche
  créée reprend sa description Jira.
- **FR-007**: Aucune écriture dans Jira ne DOIT découler de cette évolution.

### Key Entities

- **Tâche** : titre, résultat attendu (≤ 300 caractères), clé de sous-tâche une fois créée,
  description relue dans Jira.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Après une modification de description dans Jira, 100 % des lectures suivantes (agent
  ou écran) montrent un résultat attendu conforme à Jira, dès la première relecture.
- **SC-002**: Les tâches existantes dont le résultat attendu est périmé sont corrigées à leur
  prochaine lecture, sans action manuelle.
- **SC-003**: Aucun appel supplémentaire à Jira.

## Assumptions

- La relecture des sous-tâches a déjà lieu à chaque appel d'un agent et à chaque ouverture de
  l'écran des tâches (015) ; aucune relecture nouvelle n'est nécessaire.
- Le résultat attendu d'origine n'a pas besoin d'être conservé : Jira garde l'historique de la
  description.
- La marque de coupure est « … ».
