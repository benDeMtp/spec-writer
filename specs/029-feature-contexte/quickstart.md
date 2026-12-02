# Quickstart : valider la 029

Pré-requis : outil lancé depuis le jar de `verify`, ou E2E (Jira et Confluence simulés par
WireMock). Le rejeu LLM vient de `e2e/fixtures/llm/29-*.json`.

1. **Feature retrouvée (US1)** : une story liée à `AUR-1`, dont le lien d'Epic pointe sur
   `FEAT-12` (autre projet), lui-même avec un lien distant vers la page `123456`. Ouvrir la story :
   « Feature : … » s'affiche, avec « par l'Epic FEAT-12 ». La vue Jira du projet ne montre pas
   `FEAT-12` (SC-006).
2. **Raisons (US1)** :
   - ticket sans Epic → « Le ticket … n'est rattaché à aucun Epic » ;
   - Epic sans page → raison `NO_PAGE` ;
   - story sans ticket → « Choisir une page ».
3. **Plusieurs pages (US3, Q2-C)** : l'Epic a deux liens distants. La story affiche les deux
   pages, et rien n'est transmis (vérifier une génération : pas de source `feature`). Un clic en
   choisit une, qui devient `CHOSEN`.
4. **Transmission (US2)** :
   - générer les questions puis la spécification : les sources transmises contiennent
     `source="feature"`, `fiabilite="reference"`, en tête des documents ;
   - avec un budget réduit, elle reste (SC-003).
5. **Agent (US2)** : sur la version 1, ouvrir le panneau. La ligne finit par « · feature : … ».
   Question « E2E-FEATURE Quel délai d'annulation ? » : la réponse cite la feature. Retirer le
   contexte, reposer la question : rien n'est transmis.
6. **Écarter, revenir (US3)** : écarter, recharger, la feature reste écartée ; revenir à
   l'automatique, elle revient.
7. **Fraîcheur (US4)** :
   - passer la page à la version 8 dans WireMock : la question suivante transmet le nouveau
     texte ;
   - Confluence en erreur 500 : « non vérifiée », le travail continue ;
   - 404 : `UNREADABLE`.
8. **Fiabilité (Q3-C)** : Réglages du projet, Fiabilité, Feature à « À confirmer » : la source
   part avec `fiabilite="a-confirmer"`.
9. **Gates** : `./mvnw -B verify -DskipDependencyCheck`, puis les E2E, puis l'évaluation LLM
   (consigne de l'agent changée), avec l'accord du mainteneur.
