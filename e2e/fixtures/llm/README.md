# Échanges rejoués avec le modèle

Les tests de bout en bout (et le dev mode) ne parlent jamais à Copilot : chaque appel au modèle
reçoit la réponse d'un fichier de ce dossier (`ReplayChatModel`, `ReplayStreamingChatModel`).
Le format complet est décrit dans
[`specs/014-couche-llm-quarkus/contracts/replay-format.md`](../../../specs/014-couche-llm-quarkus/contracts/replay-format.md).

## Format

```json
{
  "operation": "converse-agent",
  "userContains": ["E2E-AGENT", "<question>"],
  "afterTools": 1,
  "text": "Les avoirs passent par le bus d'événements [1].",
  "reasoning": "facultatif : réflexion rejouée avant la réponse"
}
```

| Champ | Sens |
|---|---|
| `operation` | Opération lue dans le marqueur `[operation:<nom>]` de la consigne. |
| `userContains` | Fragments qui doivent tous figurer dans le message utilisateur, résultats d'outils compris. |
| `afterTools` | Facultatif : nombre de résultats d'outils (`<resultat …>`) déjà reçus. Absent : toute étape. |
| `response` | JSON d'une opération structurée. |
| `text` | Texte libre, rejoué en morceaux pour une réponse en flux. |
| `toolCalls` | Appels d'outils : `[{"name": "search_knowledge", "arguments": {"query": "…", "kinds": []}}]`. |

Exactement un des champs `response`, `text` ou `toolCalls` est présent. Une entrée invalide fait
échouer le démarrage, avec le nom du fichier.

## Appariement

La première entrée, **dans l'ordre des noms de fichiers**, dont l'opération, l'étape
(`afterTools`) et tous les fragments correspondent est rendue. Mettez donc les entrées les plus
précises avant les plus générales (préfixe numérique).

Les identifiants aléatoires se désignent par des substitutions, dans `response`, `text` et les
`arguments` :
- `"__GOAL__"` (un thème de question) : l'identifiant de la question de ce thème ;
- `"__DISCUSSION_n__"` : la référence du n-ième message de la discussion (011) ;
- `"__MODULE:nom__"` : l'identifiant du module de ce nom (013) ;
- `"__DOC:titre__"` : la référence du document de ce titre transmis à la génération (016).

Un tour de l'agent (`converse-agent`) se rejoue en plusieurs entrées, une par appel au modèle :
`afterTools: 0` avec les `toolCalls` de la première étape, `afterTools: 1` avec ceux de la
suivante, et ainsi de suite, puis le `text` de la réponse. Les résultats des outils sont dans le
message utilisateur : un fragment de `userContains` peut viser une source trouvée (`FACT-7`).

Quand aucune entrée ne correspond, l'erreur `LLM_UNAVAILABLE` donne l'opération, l'étape et, pour
l'entrée la plus proche, les fragments manquants. Le journal du jar E2E
(`e2e/.state/…/spec-writer.log`) la montre.

## Fixtures de la 015

- `63-propose-tasks-parking.json` : `propose-tasks` sur la spécification « parking », trois tâches
  fondées sur `UC-01` (`us15-taches.spec.ts`, US1).
- `64-story-questions.json` et `65-generate-story.json` : besoin marqué `E2E-STORY` et document
  joint `Accueil velos.html` ; la génération rend `story` et `splitProposal` (US4). Les fixtures
  de génération antérieures n'ont pas ces champs : ils sont facultatifs à la lecture.

## Fixtures de la 016

- `70-fiabilite-plan.json` et `71-fiabilite-answer.json` : question marquée `E2E-FIABILITE` ; la
  réponse n'est rendue que si les résultats de la recherche portent la provenance (`source=
  "sharepoint"`, `fiabilite="reference"`, `source="confluence"`) et signale l'écart 500 € contre
  1 000 € (`us16-confluence.spec.ts`).
- `72-fiabilite-questions.json` et `73-fiabilite-specification.json` : génération avec un écart
  entre sources. La demande SharePoint y est désignée par `"__DOC:titre__"`, remplacé par la
  référence du document de ce titre dans le message (sa référence contient l'identifiant, aléatoire,
  de sa source).

## Fixtures de la 021

- `00b-ancres-questions.json` et `00c-ancres-specification.json` : besoin marqué `E2E-ANCRES` ; la
  génération rend une hypothèse rattachée à l'étape 1 du premier use case (`"anchor":
  "USE_CASE:0:1"`), que la séance place sur son élément (`us21-interview.spec.ts`, V4).
- `47c-revise-seance.json` : révision d'après une séance (`us21-interview.spec.ts`, V3), reconnue
  au message de séance (« Décisions à intégrer »). La version garde l'étape modifiée, cite la
  séance (`__DISCUSSION_1__`) et ne reprend pas l'hypothèse confirmée ; la question reportée est
  ajoutée par le code comme point ouvert.

## Fixtures de la 030

Le message des quatre rédactions (`generate-specification`, `edit-specification`,
`structure-imported-text`, `revise-specification`) commence par `<nature-story>FUNCTIONAL` ou
`<nature-story>TECHNICAL`. Une fixture propre à une nature met ce fragment dans `userContains`.

- `30c-tech-questions.json` et `30d-tech-specification.json` : besoin marqué `E2E-TECH`, story
  technique ; la version n'a ni use case ni énoncé de story, un cas d'acceptation
  (`"useCaseIndex": -1`) (`us30-story-technique.spec.ts`, Q1).
- `30e-tech-revise-acceptation.json` : révision d'une story technique qui ajoute deux cas
  d'acceptation (`E2E-ACCEPTATION`).
- `30f` à `30k` (`E2E-RETRAIT`) : story fonctionnelle, discussion qui retire use cases, scénarios et
  story. La révision en `FUNCTIONAL` est refusée (`USE_CASE_REQUIRED`), la même en `TECHNICAL`
  s'applique (Q2, Q3).

## Réenregistrer un échange

1. Lancer le dev mode sur le vrai Copilot (profil `live`, réservé au poste du mainteneur) :
   `quarkus_start` avec `-Dquarkus.profile=dev,live`.
2. Activer le journal de débogage de l'adaptateur pour la seule durée du scénario :
   `quarkus.log.category."fr.kawamind.infrastructure.llm".level=DEBUG`.
3. Jouer le scénario dans le front, avec les données de démonstration du test (jamais des données
   réelles).
4. Pour chaque appel journalisé (`LLM <opération> : …, outils : …`), écrire l'entrée : l'opération,
   un ou deux fragments distinctifs du test (`E2E-…`), l'étape, et la réponse ou les appels
   d'outils observés.
5. Remettre le niveau de journal par défaut, puis passer `npm --prefix e2e test`.

**À ne jamais copier dans une fixture** : un contenu réel de projet (tickets, documents, code), un
nom de personne, un jeton, une adresse interne. Les fixtures sont publiques : elles ne contiennent
que les données de démonstration des tests.

## Fixtures de la 031

- `31a-sprint-plan.json` et `31b-sprint-answer.json` : question marquée `E2E-SPRINT`. L'agent appelle
  `current_sprint` (sans argument), puis répond seulement si l'outil a rendu `SPR-1` (à importer) en
  source 1 et `SPR-2` (story pas encore rédigée) en source 2 (`us31-sprint-en-cours.spec.ts`,
  scénario 5).

## 035 : fusion par l'IA retirée

L'opération `merge-conflict` et sa fixture `08-jira-merge.json` sont supprimées : le conflit à
l'envoi montre le diff Jira, et l'utilisateur écrase, reprend la version Jira ou intègre lui-même.

## Fixtures de la 037

- `37a-retouche-answer.json` : réponse de l'agent dans la discussion d'un ticket marqué `E2E-RETOUCHE`.
- `37b-list-changes-retouche.json` : changement relevé dans cette discussion (« paiement par virement »).
- `89-revise-ticket-text-seance.json` : révision du texte après une séance dont la remarque porte
  `E2E-SEANCE` sur « Passage 2 — Règles » ; avant `90`, que la discussion antérieure ferait sinon gagner.
- `90-revise-ticket-text.json` : `revise-ticket-text` sur un ticket marqué `E2E-RETOUCHE`, quand la
  discussion demande le « paiement par virement » : texte entier retouché (`us37-retouche-ticket.spec.ts`).
- `91-revise-ticket-text-unchanged.json` : même ticket, toute autre discussion : rien à changer.
