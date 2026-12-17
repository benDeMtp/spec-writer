# Feature Specification: Statut d'une story pas encore rédigée

**Feature Branch**: `feature/035-statut-story-non-redigee`

**Created**: 2026-12-17

**Status**: Draft

**Input**: User description: "Changer le statut d'implémentation d'une story pas encore rédigée.
Aujourd'hui, le statut (brouillon, prête, en cours, implémentée) ne se change que depuis la page
d'une version de spécification : une story importée de Jira telle quelle, ou dont la spécification
n'est pas encore rédigée par spec-writer, n'a pas de sélecteur de statut, alors que l'utilisateur
doit pouvoir la marquer prête, en cours ou implémentée (par exemple une story déjà réalisée sans
spécification)."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Changer le statut depuis la page d'une story pas encore rédigée (Priority: P1)

L'utilisateur ouvre une story qui n'a pas encore de spécification rédigée par spec-writer : un
ticket Jira importé tel quel, ou une story dont le questionnaire est en cours. Il y trouve le statut
d'implémentation de la story et le change, comme sur la page d'une version : brouillon, prête, en
cours ou implémentée. Par exemple, il marque « implémentée » une story déjà réalisée, qu'il ne
rédigera jamais dans spec-writer.

**Why this priority**: c'est le besoin exprimé. Sans lui, une story importée reste « brouillon » et
« à rédiger » pour toujours, et encombre l'accueil, la page Stories et le sprint en cours.

**Independent Test**: importer un ticket Jira tel quel, ouvrir la story, la passer à
« implémentée ». La story est dite terminée partout où son étape s'affiche.

**Acceptance Scenarios**:

1. **Given** une story sans version, **When** l'utilisateur ouvre sa page, **Then** il voit son
   statut d'implémentation actuel et peut le changer.
2. **Given** une story sans version au statut brouillon, **When** il choisit « implémentée »,
   **Then** le statut est enregistré, et la story est dite « Terminée » sur l'accueil, sur la page
   Stories et dans la rubrique du sprint en cours.
3. **Given** une story sans version au statut « implémentée », **When** il choisit un autre
   statut, **Then** l'outil lui demande confirmation en rappelant la date d'implémentation, comme
   pour une story rédigée.
4. **Given** une story sans version au statut « implémentée », **When** l'utilisateur veut la
   rédiger, **Then** la rédaction est refusée tant qu'elle reste implémentée, avec l'explication
   et le moyen d'en sortir, comme pour une spécification implémentée.
5. **Given** une story sans version dont les tâches sont suivies dans Jira, **When** il ouvre le
   sélecteur, **Then** « en cours » et « implémentée » sont indisponibles, comme sur une version.

---

### Edge Cases

- **Story en questionnaire** : le statut se change aussi pendant le questionnaire. Le passage à
  « implémentée » arrête la rédaction (même règle que le verrou d'une spécification implémentée).
- **Story liée à Jira** : changer le statut ne modifie rien dans Jira. Le statut Jira du ticket
  reste celui de Jira.
- **Story illisible** (sauvegarde endommagée) : pas de sélecteur, comme aujourd'hui.
- **Agents de code** : une story sans version marquée « prête » ou « en cours » devient visible des
  agents (liste des features à implémenter), avec le texte de son ticket, comme une story rédigée
  (026).
- **Erreur d'enregistrement** : le statut affiché revient à la valeur enregistrée et l'erreur est
  dite en clair.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: La page d'une story pas encore rédigée MUST montrer le statut d'implémentation de la
  story et permettre de le changer vers chacun des quatre statuts.
- **FR-002**: Les règles du changement MUST être les mêmes que sur une version : confirmation pour
  quitter « implémentée » avec la date d'implémentation, « en cours » et « implémentée »
  indisponibles quand des tâches sont suivies, suivi suspendu en revenant à « brouillon » ou
  « prête ».
- **FR-003**: Une story sans version marquée « implémentée » MUST être dite « Terminée » partout où
  l'étape d'une story s'affiche (accueil, page Stories, sprint en cours, agent).
- **FR-004**: Une story sans version marquée « implémentée » MUST être protégée comme une
  spécification implémentée : aucune rédaction ni réponse au questionnaire tant qu'elle n'en sort
  pas.
- **FR-006**: Une story sans version marquée « prête » ou « en cours » MUST figurer parmi les
  features à implémenter données aux agents de code, sous son nom et avec l'indication qu'elle n'est
  pas encore rédigée ; son contenu est le texte de son ticket (026).
- **FR-005**: Le sélecteur MUST respecter les règles d'accessibilité du projet (étiquette,
  annonce du changement, clavier).

### Key Entities

- **Statut d'implémentation** : brouillon, prête, en cours, implémentée ; porté par la story, et non
  par une version, avec la date d'implémentation quand il vaut « implémentée ».

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: L'utilisateur marque une story importée comme implémentée en deux actions depuis sa
  page (ouvrir le sélecteur, choisir le statut), sans rédiger de spécification.
- **SC-002**: Dans 100 % des cas de test, une story sans version marquée implémentée n'apparaît
  plus parmi les stories en cours de l'accueil, et figure parmi les terminées de la page Stories.
- **SC-003**: Les règles de changement de statut donnent le même résultat sur une story sans version
  et sur une story rédigée, dans 100 % des cas de test.

## Assumptions

- Le statut d'implémentation appartient déjà à la story, qu'elle ait une version ou non : seule
  l'interface manque. Aucune donnée existante ne change.
- La page d'une story sans version est celle qui montre le questionnaire ou « Pas encore de
  spécification rédigée » ; le sélecteur y prend la même place et le même aspect que sur une
  version.
- La synchronisation du statut vers Jira reste hors périmètre, comme pour les stories rédigées.
