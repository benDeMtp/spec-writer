# Quickstart : valider la 037

Prérequis : JDK 25 (`JAVA_HOME` et `PATH`), `env -u JAVA_TOOL_OPTIONS`, voir `CLAUDE.md`.

## Tests ciblés

```bash
./mvnw -B -q -pl backend test -DskipDependencyCheck -Dskip.npm -Djacoco.skip=true \
  -Dtest='LinkedJiraTicketTest,TicketPassagesTest,EditTicketTextTest,ProposeTicketTextTest,AcceptTicketTextTest,PushToJiraTest,PrepareInterviewTest,RunInterviewTest,InterviewReportTest,GetFeatureTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -q -pl backend test -DskipDependencyCheck -Dskip.npm -Dtest='TicketTextResourceIT,InterviewResourceIT' -Dsurefire.failIfNoSpecifiedTests=false
npx --prefix frontend ng test --watch=false
```

## Scénarios E2E (`e2e/tests/us37-retouche-ticket.spec.ts`, LLM rejoué)

1. Reprendre un ticket tel quel (onglet Tickets, « Traiter ») → fiche « pas encore rédigée ».
2. « Discuter avec l'IA » : demander « ajoute le cas sans adresse » → proposition par diff →
   « Appliquer au texte du ticket » → texte affiché retouché, mention « pas encore envoyé ».
3. « Modifier le texte » : corriger un mot, Enregistrer → historique à deux retouches.
4. « Envoyer vers Jira » → WireMock reçoit la description convertie ; mention retirée.
5. Modifier le ticket dans WireMock, retoucher, envoyer → boîte de conflit avec le diff Jira ;
   « Reprendre la version Jira » après confirmation → texte Jira.
6. Liste des stories : sélectionner la story, préparer et démarrer une séance → passages ; ajouter
   une remarque sur le passage 2, la trancher « à changer », terminer → compte rendu cite
   « Passage 2 » ; « Réviser le texte du ticket » → proposition par diff, appliquer.
7. API agent : `get_feature` par clé → texte retouché, `localChanges` vrai avant l'envoi.
8. Aucune spécification n'existe à la fin (`written=false`).

## Gates avant commit

```bash
rm -f backend/target/jacoco.exec
./mvnw -B verify -DskipDependencyCheck
npm --prefix e2e test
```

Évaluation LLM réelle de `revise-ticket-text` : seulement avec l'accord du mainteneur (crédits).
