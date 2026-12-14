# Contribuer à spec-writer

Front Angular 22, backend Quarkus 4 (Java 25), base SQLite embarquée. La feature en cours est
décrite dans [`specs/001-local-spec-assistant/`](specs/001-local-spec-assistant/) (spec, plan,
recherche, tâches). La constitution du projet est dans
[`.specify/memory/constitution.md`](.specify/memory/constitution.md).

## Prérequis

- JDK 25 et Maven 3.9 (ou le wrapper `./mvnw`).
- Node.js 24 LTS. `frontend-maven-plugin` l'installe aussi localement pour le build Maven.
- Pour les E2E : un navigateur Chromium pour Playwright, installé une fois par
  `npx --prefix e2e playwright install chromium`.
- Si votre `~/.m2/settings.xml` active des profils d'entreprise qui gênent le build, désactivez-les
  dans `.mvn/maven.config`, propre à votre poste et ignoré par Git (par exemple `-P!mon-profil`).

## Commandes

```bash
# Build complet : front, back, tests unitaires et d'intégration, couverture, SpotBugs, PMD
./mvnw verify

# Lancer l'outil depuis le jar construit, avec un JDK 25 local
./mvnw -B package -DskipTests
dist/scripts/spec-writer.sh          # Windows : dist\scripts\spec-writer.cmd

# Dev mode : backend avec rechargement à chaud sur 127.0.0.1:47625, données dans .dev-data/,
# LLM rejoué, GitHub et trousseau simulés (aucun compte, aucun AI Credit). L'URL de lancement
# est affichée dans le journal.
./mvnw -pl backend quarkus:dev
# Même chose avec le vrai Copilot et le vrai trousseau (consomme des AI Credits)
./mvnw -pl backend quarkus:dev -Dquarkus.profile=dev,live
# Front avec rechargement à chaud sur http://localhost:4200 (proxy /api vers 47625)
npm --prefix frontend start

# E2E et accessibilité : jar et Jira simulé (WireMock) démarrés par le globalSetup
npm --prefix e2e test

# Suite d'évaluation LLM (vrai Copilot, consomme des AI Credits) : voir plus bas
./mvnw -pl backend verify -Peval

# Toutes les quality gates, comme la CI
ci/verify.sh
```

Le détail des scénarios de validation (V1 à V16) est dans
[`quickstart.md`](specs/001-local-spec-assistant/quickstart.md). Un agent qui travaille sur le
projet suit en plus [`CLAUDE.md`](CLAUDE.md).

## Règles

### Test d'abord (principe III, non négociable)

1. Écrire le test, le lancer, et le voir échouer pour la bonne raison.
2. Écrire le code minimal qui le fait passer.
3. Remanier, tests au vert.

Un changement de comportement sans test qui l'a fait échouer d'abord n'est pas accepté.

### Architecture

- Hexagonale : `domain` (sans dépendance technique), `application` (cas d'usage), `infrastructure`
  (web, persistance, Jira, LLM, plateforme). ArchUnit vérifie ces frontières.
- Les cas d'usage sont câblés dans `infrastructure/config/UseCaseProducer`.
- L'heure vient de `ClockPort`, jamais de `Instant.now()` hors plateforme et web.
- Migrations Flyway : ne jamais modifier une migration déjà appliquée, en ajouter une.
- Confluence (016) : le port `ConfluenceClient` a un seul adaptateur,
  `infrastructure/confluence` (`ConfluenceApi`, client REST ; `ConfluenceThrottle`, 8 requêtes par
  seconde et `Retry-After` ; `ConfluencePageAddress`, les trois formes d'adresse). ArchUnit
  l'interdit ailleurs. Le certificat interne passe par `platform/HttpTlsConfigurer`, partagé avec
  Jira. Ses IT (`ConfluenceRestClientIT`) appellent WireMock : lancez-les sous Maven, comme les IT
  Jira. Dans les E2E, l'arbre de démonstration est servi par le WireMock de Jira, sous
  `/confluence` (`e2e/fixtures/confluence/README.md`).
- Provenance (016) : la source, la date et le niveau d'un extrait se calculent à la lecture
  (`ProvenanceResolver`), jamais dans l'index ; `UserMessages` les écrit sur une ligne
  `<provenance …/>` sous la balise de l'extrait, pour que les balises existantes ne changent pas.

### Passerelle MCP

- `fr.kawamind.mcp` est un processus à part, sans Quarkus ni CDI : il ne dépend ni du domaine,
  ni de l'application, ni de l'infrastructure (règle ArchUnit). Il ne parle à l'outil que par
  `/api/agent/**`, en HTTP/1.1, avec le secret de `agent-endpoint.json`.
- Depuis les sources : `java -cp 'backend/target/quarkus-app/app/*:backend/target/quarkus-app/lib/main/*'
  fr.kawamind.mcp.McpBridge`, ou la commande affichée dans **Configuration › Accès des agents**.
- Tests : `McpBridgeTest` rejoue les échanges JSON-RPC contre un serveur HTTP du JDK ;
  `AgentResourceIT` couvre l'API des agents et ses refus ; `e2e/tests/us11-agents.spec.ts` lance
  la passerelle avec le client `e2e/mcp-client.ts`. stdout ne doit porter que du JSON-RPC.
- Outils de tâches (015) : `next_task`, `start_task`, `complete_task` envoient l'en-tête
  `X-Agent-Connection` (pid et démarrage du processus de l'agent) ; la tâche tenue l'est par
  cette connexion. `AgentTaskResourceIT` et `e2e/tests/us15-taches.spec.ts` les couvrent.
- Le lanceur `spec-writer-mcp` des installeurs est déclaré dans `jreleaser.yml`
  (`dist/launchers/spec-writer-mcp.properties`).

### Quality gates (CI bloquante)

| Gate | Seuil |
|---|---|
| Tests unitaires, d'intégration et E2E | tous au vert |
| Couverture JaCoCo de `domain` et `application` | 80 % par package |
| SpotBugs, PMD, ESLint | aucune alerte |
| Accessibilité (axe, dans les E2E) | aucune violation WCAG 2.1 AA |
| OWASP Dependency-Check, `npm audit` (`ci/npm-audit.sh`) | aucune vulnérabilité haute, hors des avis sans correctif listés dans `ci/npm-audit-ignore.txt` et suivis dans `TODO.md` |
| Semgrep, gitleaks | aucun constat |
| Évaluation LLM (`ci/check-eval.sh`) | à jour si les prompts, le code LLM, le golden set, le Copilot SDK ou le modèle par défaut changent ; scores au-dessus de la base |

### Évaluation LLM (principe IV)

La CI n'appelle jamais Copilot. Elle vérifie que `backend/src/test/resources/eval/last-run.json`
correspond au code (empreinte) et que ses scores n'ont pas reculé. Après toute modification d'un
prompt, du code de `infrastructure/llm`, du golden set, de la version du Copilot SDK ou du modèle
par défaut, la CI demande donc de relancer l'évaluation :

1. Connectez le Copilot CLI une fois : `copilot login`.
2. Lancez `./mvnw -pl backend verify -Peval -DskipDependencyCheck`. Pour 3 exécutions des 3
   besoins, comptez de l'ordre de 150 requêtes Copilot (questions, réponses simulées, jugement,
   génération), décomptées de votre quota selon le modèle.
3. Relisez le détail de `last-run.json` (questions jugées non pertinentes, violations de
   structure), puis committez-le avec le changement.

Options : `-Deval.runs=1` pour un essai rapide (à ne pas committer), `-Deval.model=<id>` pour un
autre modèle, `-Deval.copilot-home=<dossier>` si votre Copilot CLI n'utilise pas `~/.copilot`.

Les seuils sont dans `baseline.json` : un score doit atteindre le plus haut de son minimum (critère
de succès de la spec) et de sa base moins la tolérance (0,02), qui absorbe la variabilité du LLM.
Quand les scores progressent durablement, relevez la base dans la même merge request.

### Ajouter une capacité LLM (014)

La couche LLM repose sur les AI Services de quarkus-langchain4j (`infrastructure/llm/ai`) ; la
boucle d'outils appartient au framework. Une capacité s'ajoute par déclaration :

- **Une opération** : une méthode dans un AI Service (`@RegisterAiService` avec
  `chatLanguageModelSupplier = AppModels.Chat.class`), `@SystemMessage(fromResource =
  "prompts/<operation>.txt")` et `@UserMessage("{data}")`. Les données sont construites et
  échappées par `UserMessages`, le schéma passe en paramètre (`LlmSchemas.params(...)`), la sortie
  est validée par un garde-fou `@OutputGuardrails` (sous-classe de `JsonOutputGuardrail`), et
  l'adaptateur de port l'appelle par `AiCalls.call(...)`. La consigne commence par
  `[operation:<operation>]`, porte la règle de sécurité des balises et ne contient aucune accolade
  (`PromptRulesTest`).
- **Un outil** : une méthode `@Tool` d'un bean `@ApplicationScoped`, déclaré dans `tools` de l'AI
  Service, avec `@ToolInputGuardrails(SearchCap.class)` pour le plafond du tour. Il passe par les
  outils du tour (`TurnTools`, fournis par l'application) et rend au modèle des données balisées et
  échappées ; une erreur devient un résultat `<erreur>` sans détail interne. Le nom de l'outil est
  le seul à figurer sur la liste blanche de la session Copilot : aucun outil de la CLI (shell,
  fichiers, web) n'est jamais exposé. Un AI Service à outils a besoin d'une mémoire : reprenez
  `AgentAi.TurnMemory`, une mémoire par tour.
- **Une consigne réutilisable** : un fichier `prompts/skills/<nom>.md`, inclus dans le message
  système d'une opération par une ligne `[skill:<nom>]` (`SkillLibrary`). Une consigne absente
  arrête le démarrage. Exemples : `decoupage-taches` (opération `propose-tasks`, 015) et
  `redaction-story` (les cinq rédactions de spécification), `fiabilite-sources` (lecture de la
  provenance et arbitrage entre sources, 016 : l'agent, les questions et les cinq rédactions),
  `nature-story` (030 : règles d'une story fonctionnelle ou technique, lues avec le bloc
  `<nature-story>` du message des cinq rédactions).

Dans tous les cas : un test sur le rejeu (`ScriptedChatModel` ou `ReplayChatModel`, voir
`AgentToolsExtensionTest`), une fixture de rejeu pour les E2E
(`e2e/fixtures/llm/README.md`), puis l'évaluation réelle, puisque l'empreinte change.

Exemple (025) : l'exploration des documents est une opération à part (`explore-document`, port
`ExplorationLlm`, AI Service `ExplorationAi`) dont la sortie n'est jamais transmise telle quelle :
`PassageCheck` la vérifie contre la source. Son empreinte (`ExplorationFingerprint` : consigne,
`SCHEMA_VERSION`, seuils) rend les qualifications livrées « à requalifier » ; incrémentez
`SCHEMA_VERSION` si le schéma ou la vérification change, puis relancez `ci/qualify-exploration.sh`.

### Visite guidée (018)

Les arrêts sont déclarés dans `frontend/src/app/core/tour/tour-stops.ts`, dans l'ordre d'usage :
route, cible, titre, texte, et texte de remplacement quand l'écran est encore vide. La cible est
un attribut `data-tour="…"` posé sur l'élément à désigner, dans le gabarit de l'écran. Deux
phrases au plus par bulle, sans donnée de l'utilisateur. Ajouter un arrêt : le déclarer, poser
sa cible, puis l'ajouter à la liste attendue de `e2e/tests/us18-visite.spec.ts`. La visite ne
fait que des lectures : `us18-visite` (V4) échoue si une requête d'écriture part pendant la visite.

### Contexte de l'agent (028)

Un écran qui montre un seul objet le déclare au panneau de l'agent : dans un effet de la page,
`AgentContext.declare(ref)` puis `onCleanup(() => AgentContext.clear(ref))`, avec une référence
`ScreenRef` (`STORY`, `VERSION`, `JIRA_ISSUE`). Le navigateur n'envoie que la référence : le
serveur relit l'objet (`ResolveScreenContext`), vérifie le projet et le périmètre Jira, et le met
en tête des sources du tour. Un nouveau type d'objet : l'ajouter à `ScreenKind` (et au `CHECK` de
`conversation_message.context_kind`, par une migration), le résoudre dans `ResolveScreenContext`,
puis le déclarer dans la page. Le bouton et le panneau sont chargés à part par la coquille
(`features/agent/agent-shell.ts`) : rien du panneau ne doit être importé statiquement par `app.ts`,
le bundle initial est au seuil de 500 ko.

### Feature d'une story (029)

La feature d'une story est résolue par `ResolveStoryFeature` (`application/feature`) : lien d'Epic
du ticket lié (`EpicLookup`, champ « Epic Link » retrouvé par `GET /rest/api/2/field`), Epic lu
seul, liens distants puis adresses de sa description, page lue par `ReadFeaturePage` (cache
`feature_page`, version vérifiée au plus une fois par minute). Le résultat est gardé dans
`story_feature` ; un choix ou un écart (`ChooseStoryFeature`) l'emporte sur l'automatique.
`StoryFeatures` (`StoryFeatureKnowledge`) la rend prête à transmettre, avec `SourceOrigin.FEATURE` :
`SelectKnowledge` la place avant les documents désignés (`KnowledgeBudget.feature()`), `Converse`
juste après l'écran. L'Epic ne doit jamais entrer dans l'index, `ticket_link` ou la passerelle MCP
(règle ArchUnit `featureHorsDesAgentsDeCode`).

### Sécurité

- Aucun jeton dans le code, les journaux, la base ou les fixtures : les jetons vivent dans le
  trousseau. Les E2E le vérifient (`secrets-at-rest.spec.ts`).
- Les données de l'utilisateur ne sont jamais journalisées, ni les entrées et sorties du LLM.
- Rien ne part vers Copilot ou Jira sans le consentement correspondant
  (`network-egress.spec.ts`).

### Commits

- [Conventional Commits](https://www.conventionalcommits.org/), en français :
  `feat(us5): création d'un ticket Jira depuis la spécification`.
- Un commit par tâche ou par groupe logique ; cocher la tâche `[X]` dans `tasks.md`.
- Stager les fichiers explicitement (`git add <fichiers>`), jamais `git add .`.
- Jamais de commit direct sur `main` : branche `feature/…`, puis merge request.
