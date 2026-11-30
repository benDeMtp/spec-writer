# Quickstart : import d'un ticket Jira tel quel (026)

Prérequis : dev mode (CLAUDE.md, boucle R17) avec un Jira simulé, ou les E2E
(`npm --prefix e2e test`, Jira WireMock).

## P1. Import tel quel sans Copilot (US1)

1. Retirer le consentement Copilot (Configuration).
2. Vue Tickets Jira, ouvrir un ticket non lié, cliquer « Importer ».
3. Attendu : la story s'ouvre en moins de 2 s, avec le texte du ticket, le lien Jira et
   « Pas encore de spécification rédigée » ; le journal ne montre aucun appel LLM.
4. Rouvrir le même ticket : il mène à la story, rien n'est réimporté.

## P2. Listes et agents (US2)

1. Liste des spécifications : la story y est, « Pas encore rédigée ».
2. Vue Tickets Jira : le ticket affiche « Pas encore rédigée » et « Ouvrir la story ».
3. `get_feature` sur la story (agent MCP ou `GET /api/agent/...`) : texte du ticket,
   `written: false`, pas d'erreur.

## P3. Ticket modifié (US2, R7)

1. Modifier le ticket dans le Jira simulé, lancer une synchronisation.
2. La story signale « Le ticket a changé dans Jira » ; « Reprendre le texte du ticket » met le
   texte à jour.

## P4. Rédaction (US3)

1. Accorder le consentement Copilot. Sur la story, « Rédiger la spécification ».
2. Attendu : questions déduites du texte du ticket ; « Terminer le questionnaire » passe les
   questions restantes ; « Générer la spécification » produit la v1.
3. La vue Tickets Jira affiche alors « Spécification plus récente ».
4. « Discuter avec l'IA » sur une story non rédigée ouvre une conversation préremplie.
