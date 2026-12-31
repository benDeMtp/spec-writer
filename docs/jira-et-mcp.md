# Story, ticket Jira et agents de code (MCP)

Ce document explique comment une story de spec-writer et un ticket Jira se relient, comment on passe
de l'un à l'autre, et à quelles conditions une story est servie aux agents de code par le MCP.
Il décrit le code de `main` au 18 décembre 2026 (features 002 à 032). Les classes citées sont sous
`backend/src/main/java/fr/kawamind/`.

## 1. Vocabulaire

| Terme | Sens |
|---|---|
| **Story** | L'objet de travail (une `Session`). Elle naît dans spec-writer ou d'un ticket Jira. |
| **Spécification** | Le contenu rédigé d'une story, en versions numérotées (`SpecificationVersion`). Une story importée telle quelle n'a **aucune version** : elle est « pas encore rédigée » (`written = false`). |
| **Lien Jira** | `LinkedJiraTicket` : au plus un ticket par story, et une story par ticket. Il retient la version présente dans Jira (`linkedVersionNumber`, 0 pour un import tel quel), l'état de synchronisation et, pour un import tel quel, le texte complet du ticket. |
| **Feature** (côté MCP) | Une story vue par un agent de code. |
| **Label de reconnaissance** | Label Jira facultatif d'un projet (024). S'il existe, il délimite les tickets suivis par spec-writer. |

## 2. Vue d'ensemble

```mermaid
flowchart LR
    subgraph SW["spec-writer"]
        S0["Story sans version<br/>(pas encore rédigée)"]
        S1["Story rédigée<br/>(versions 1..n)"]
    end
    subgraph J["Jira"]
        T["Ticket (Story)"]
        ST["Sous-tâches"]
    end
    subgraph A["Agent de code"]
        MCP["Passerelle MCP"]
    end

    T -- "Importer (tel quel)" --> S0
    S0 -- "Rédiger la spécification<br/>puis générer la v1" --> S1
    T -. "Reprendre le texte du ticket<br/>(seulement sans version)" .-> S0
    S1 -- "Créer le ticket Jira" --> T
    S1 -- "Envoyer la version n vers Jira" --> T
    S1 -- "Tâches validées" --> ST
    S0 & S1 -- "statut Prête / En cours" --> MCP
    MCP -- "start_task / complete_task" --> ST
    MCP -- "set_feature_status" --> S0 & S1
```

Il y a deux points d'entrée :

- **Partir de spec-writer** : on rédige la story, puis on **crée** le ticket Jira depuis une version.
  Ensuite, chaque nouvelle version s'**envoie** vers ce ticket.
- **Partir de Jira** : on **importe** le ticket tel quel. La story existe tout de suite, liée, sans
  version. Elle peut être rédigée plus tard, ou jamais : une story importée peut être marquée prête
  et servie aux agents avec le texte de son ticket (032).

## 3. Passer d'une spec à un ticket Jira

### 3.1 Créer le ticket (`CreateJiraTicket`)

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant SW as spec-writer
    participant J as Jira
    U->>SW: Aperçu (version n, type de ticket)
    SW->>J: types du projet, champs obligatoires
    SW-->>U: résumé = titre de la version, description = Markdown converti
    U->>SW: Créer (confirmation, champs obligatoires)
    SW->>J: création du ticket (+ label du projet s'il existe)
    J-->>SW: clé (ex. AGD-42)
    SW->>J: relecture du ticket (référence pour détecter les conflits)
    SW-->>U: story liée, version n = version Jira, état IN_SYNC
```

Conditions :

- consentement Jira donné, Jira configuré, jeton accepté (`JiraAccess`) ;
- la story n'est pas déjà liée (`ALREADY_LINKED`) ;
- la version choisie existe.

Le type de ticket est celui choisi, sinon « Story », sinon le premier type du projet. Jira peut
refuser le champ `labels` à la création : le ticket est alors créé sans label, puis le label est
ajouté. Si cet ajout échoue, on n'a qu'un avertissement, jamais un blocage.

### 3.2 Envoyer une nouvelle version (`PushToJira`)

Toute nouvelle version d'une story liée, qu'elle soit générée, proposée par l'IA ou issue d'une
discussion, passe le lien en `LOCAL_AHEAD` (« Modifications à envoyer »). L'envoi relit Jira juste
avant d'écrire, pour vérifier que personne n'a touché au ticket depuis le dernier échange.

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant SW as spec-writer
    participant J as Jira
    U->>SW: Envoyer la version n vers Jira
    SW->>SW: story implémentée ? → SPECIFICATION_LOCKED
    SW->>J: relecture du ticket
    alt date ou description inchangées depuis le dernier échange
        SW->>J: mise à jour de la description
        SW-->>U: IN_SYNC, version Jira = n
    else ticket modifié dans Jira
        SW-->>U: 409 JIRA_CONFLICT (diff Jira depuis la référence, texte local)
        U->>SW: choix de résolution
        alt Écraser avec ma version
            SW->>J: envoi forcé → IN_SYNC
        else Reprendre la version Jira
            SW->>SW: nouvelle version structurée par l'IA depuis Jira → IN_SYNC
        else Je les intègre moi-même
            SW->>SW: la référence avance, rien n'est écrit → LOCAL_AHEAD (reste à envoyer)
        end
    end
```

Le conflit est détecté par la date de mise à jour du ticket ou par l'empreinte de sa description
(`ConflictDetector`). Depuis la 035, la boîte de conflit montre **ce qui a changé dans Jira** : un
diff entre le texte de référence (posé au dernier échange, § 3.4) et le texte Jira actuel. Votre
version reste repliée. La fusion par l'IA est retirée : un ancien appel `AI_MERGE` reçoit une erreur
422 `VALIDATION_FAILED`.

### 3.3 États du lien

```mermaid
stateDiagram-v2
    [*] --> IN_SYNC: ticket créé (version n)<br/>ou importé tel quel (version 0)
    IN_SYNC --> LOCAL_AHEAD: nouvelle version locale
    LOCAL_AHEAD --> IN_SYNC: envoi réussi
    LOCAL_AHEAD --> CONFLICT: envoi, ticket modifié dans Jira
    IN_SYNC --> CONFLICT: envoi, ticket modifié dans Jira
    CONFLICT --> IN_SYNC: Écraser / Reprendre la version Jira
    CONFLICT --> LOCAL_AHEAD: Je les intègre moi-même (035)
    LOCAL_AHEAD --> IN_SYNC: suppression des versions non envoyées
    IN_SYNC --> [*]: ticket supprimé dans Jira<br/>(lien retiré, « lien perdu » affiché)
    LOCAL_AHEAD --> [*]: ticket supprimé dans Jira
```

Le lien perdu se constate à la synchronisation de l'index (`ForgetDeletedTickets`). Elle ne retire
rien si Jira renvoie une liste vide face à un index rempli (garde-fou `EMPTY_KEYS`).

### 3.4 Surveillance des tickets en travail (035)

Un ticket sur lequel on travaille est relu **toutes les 2 minutes**, indépendamment de la
synchronisation complète de la 017. Il est aussi relu à l'ouverture de la page de sa story. Un
ticket est « en travail » s'il est lié à une story pas encore implémentée et qui remplit l'une de
ces conditions :

- active dans les dernières 24 heures ;
- « En cours » ;
- une de ses tâches est tenue par un agent ;
- lue par un agent (`get_feature`) dans l'heure.

```mermaid
sequenceDiagram
    participant JOB as Surveillance (toutes les 2 min)
    participant SW as spec-writer
    participant J as Jira
    participant U as Onglet de l'utilisateur
    JOB->>SW: tickets en travail (200 au plus)
    SW->>J: lecture groupée par projet (50 clés par appel)
    alt date de mise à jour inchangée
        SW->>SW: rien
    else date changée
        SW->>J: lecture complète du ticket
        SW->>SW: titre + description (Markdown) comparés au texte de référence
        alt texte différent
            SW-->>U: événement ticket-changed, notification du navigateur
            U->>SW: bandeau avec le diff sur la page de la story
        else statut seul
            SW->>SW: rien
        end
    end
```

- **Texte de référence** : posé à chaque échange avec Jira (création, envoi, import, reprise du
  texte ou de la version Jira, intégration). Il est gardé à part du lien, dans `ticket_watch`. Un
  lien antérieur à la 035 n'a pas de référence : le bandeau montre alors le texte Jira entier.
- **Bandeau** : « Le ticket … a changé dans Jira », le diff, puis deux sorties. La première est
  « Reprendre le texte Jira » pour une story pas encore rédigée, « Reprendre la version Jira » pour
  une story rédigée. La seconde est « Je les intègre moi-même » : la référence avance, Jira n'est pas
  modifié.
- **Accueil** : l'étape « Ticket modifié dans Jira » ; avec des modifications locales à envoyer,
  « Conflit avec Jira ».
- **Rédiger** (questions, génération, évolution) demande confirmation tant que le changement n'est
  pas traité : « Voir les changements », « Générer quand même » ou « Annuler ».
- **Notification** : réglage « Prévenir quand un ticket en travail est modifié dans Jira »,
  activé par défaut. Elle dit la clé et le titre de la story, jamais le texte du ticket.

## 4. Passer d'un ticket Jira à une story

### 4.1 Importer tel quel (026, `ImportJiraIssue.asIs`)

C'est l'action **Traiter** de l'onglet des tickets Jira (034), qui ouvre ensuite la page de la
story, et l'action **Importer** de la rubrique « Sprint en cours » de l'accueil. Un agent de code
déclenche le même import à sa première écriture sur un ticket (§ 6.4).

- Ni IA, ni consentement Copilot.
- La story est créée liée, **sans version** (`linkedVersionNumber = 0`, `IN_SYNC`). Elle garde le
  texte complet du ticket, jusqu'à 100 000 caractères.
- Le label du projet est posé sur le ticket s'il ne le porte pas déjà.
- La nature (fonctionnelle ou technique) est proposée d'après le type du ticket (030).
- Un ticket déjà lié renvoie simplement sa story (réponse 200 au lieu de 201).

### 4.2 Ensuite, sur une story importée

```mermaid
flowchart TD
    I["Story importée<br/>sans version"] --> Q{"Le ticket a changé dans Jira ?<br/>(surveillance, § 3.4)"}
    Q -- oui --> R["Bandeau : « Reprendre le texte Jira »<br/>relit Jira, remplace le texte"]
    R --> I
    Q -- non --> I
    I --> W["« Rédiger la spécification »<br/>questionnaire"]
    W --> G["Génération de la v1"]
    G --> L["Story rédigée, lien LOCAL_AHEAD<br/>(la v1 n'est pas encore dans Jira)"]
    L --> P["Envoyer la version 1 vers Jira (§ 3.2)"]
    I --> S["Changer le statut sans rédiger (032)<br/>Prête, En cours, Implémentée"]
```

- « Reprendre le texte Jira » remplace le texte d'une story **sans version**. Une story rédigée
  propose « Reprendre la version Jira » (nouvelle version structurée par l'IA), ou « Je les intègre
  moi-même ».
- Le changement est détecté par la surveillance (§ 3.4), sans attendre la synchronisation complète.

### 4.2 bis Retoucher le texte sans rédiger (037)

Le texte d'une story sans version (`LinkedJiraTicket.importedText`) se retouche à la main, par une
proposition de l'IA relue par diff (discussion ou séance de relecture), ou en reprenant la version
Jira. Chaque retouche est historisée (`ticket_text_edit`) et passe le lien en `LOCAL_AHEAD`.
**Envoyer vers Jira** (`PushTicketText`) écrit la description, avec la détection de conflit et le
diff Jira du § 3.4 ; la boîte n'offre que « Écraser avec ma version » et « Reprendre la version
Jira ». La story reste sans version (`written = false`).

### 4.3 Les tâches deviennent des sous-tâches (015, 022, 023)

Une story liée peut recevoir des tâches proposées par le modèle. Une fois validées, elles sont
**créées en sous-tâches** du ticket, avec le label du projet. Une sous-tâche existante de même
résumé est reprise au lieu d'être recréée. Il faut :

- un ticket lié (`NO_LINKED_TICKET`) ;
- un type sous-tâche dans le projet (`NO_SUBTASK_TYPE`) ;
- un ticket parent qui n'est pas lui-même une sous-tâche (`PARENT_IS_SUBTASK`).

Le statut de la story **suit alors ses tâches** :

| Tâches | Statut de la story |
|---|---|
| toutes à faire | Prête à implémenter |
| toutes terminées | Implémentée |
| autre cas | En cours |

Une tâche démarrée par un agent passe la story Jira en cours. La dernière tâche terminée la mène
au statut d'arrivée réglé pour le projet (023), sans jamais d'annulation ni de chaîne de
transitions.

## 5. Statut d'implémentation (033)

Dans un projet relié à Jira (Jira configuré et une clé de projet effective), le brouillon est le
seul statut propre à spec-writer. Les trois autres sont le reflet du statut du ticket lié.

```mermaid
stateDiagram-v2
    [*] --> DRAFT: story sans ticket
    DRAFT --> Liee: créer ou importer le ticket
    state Liee {
        READY --> IN_PROGRESS
        IN_PROGRESS --> IMPLEMENTED
        IMPLEMENTED --> READY: avec confirmation
        IN_PROGRESS --> READY
    }
    Liee --> DRAFT: ticket supprimé dans Jira
    note right of Liee
        Statut = statut du ticket, traduit par
        la correspondance du projet, ou par
        la catégorie Jira sans réglage
    end note
```

### 5.1 Lire le statut

```mermaid
flowchart LR
    S[Synchronisation Jira] -->|index| R[ReconcileStoryStatuses]
    O[Ouverture de la page<br/>POST /status/refresh] -->|lecture directe| R
    G[get_feature] -->|lecture directe| R
    C[Création ou import du ticket] -->|lecture directe| R
    R --> T[(story_tracker_status)]
    R -->|acteur TRACKER| I[(session.implementation_status)]
```

Traduction d'un statut Jira (`StatusMapping`) : un nom réglé dans **Statuts de la story dans
Jira** donne son statut ; sinon la catégorie décide (à faire → Prête, en cours → En cours, terminé
→ Implémentée). Jamais Brouillon. Jira injoignable : le dernier statut connu reste, `stale`.

### 5.2 Changer le statut

```mermaid
sequenceDiagram
    participant U as Utilisateur, agent ou tâches
    participant S as StoryStatuses
    participant J as JiraStoryTracker
    participant Jira
    U->>S: change(story, cible)
    S->>S: règles du statut (verrou, agent, tâches)
    S->>J: move(clé, cible, correspondance)
    J->>Jira: transitions disponibles
    J->>J: statut visé, puis « terminer », jamais une annulation
    J->>Jira: affectation, puis transition
    J->>Jira: statut relu
    J-->>S: statut Jira
    S->>S: réconciliation (TRACKER)
```

| Qui | Story liée | Story non liée, projet relié | Projet sans Jira |
|---|---|---|---|
| **Utilisateur** | Prête, En cours, Implémentée par transition Jira ; quitter Implémentée se confirme | Brouillon seulement (`TICKET_REQUIRED`), ou créer le ticket | Toute transition, comme avant |
| **Agent** (`set_feature_status`) | Prête → En cours → Implémentée par transition Jira, sans tâches | — | Prête → En cours → Implémentée |
| **Tâches** | Font avancer le ticket, jamais reculer, puis le statut est relu | — | Le statut suit les tâches |

Refus : `NO_TRANSITION` (aucune transition vers ce statut, le message nomme le statut de départ),
`JIRA_REFUSED` (Jira a refusé), `JIRA_UNREACHABLE`. Dans tous les cas rien ne change.

## 6. Quand une story ou un ticket est-il servi par le MCP ?

### 6.1 Le chemin d'un appel

```mermaid
sequenceDiagram
    participant AG as Agent de code
    participant BR as Passerelle MCP (McpBridge)
    participant F as agent-endpoint.json
    participant SW as spec-writer (/api/agent)
    AG->>BR: list_features(projectId)
    BR->>F: lit port + secret<br/>(dossier de données standard,<br/>ou -Dspecwriter.data-dir)
    alt fichier absent (accès des agents coupé, outil arrêté)
        BR-->>AG: SPEC_WRITER_UNAVAILABLE
    end
    BR->>SW: GET 127.0.0.1:port/api/agent/projects/{id}/features<br/>Bearer secret, sans Origin
    SW-->>BR: features filtrées
    BR-->>AG: résultat
```

> **Piège** : la passerelle appelle **l'instance qui a écrit `agent-endpoint.json` dans le dossier de
> données qu'elle lit**, pas forcément celle que l'on regarde dans le navigateur. Une branche lancée
> en dev mode (port 47625, données dans `.dev-data/`) n'est pas jointe par une passerelle configurée
> par défaut : l'agent interroge l'outil installé (47615), avec son code et sa base. Pour viser une
> autre instance, lancer la passerelle avec `-Dspecwriter.data-dir=<dossier de cette instance>`.

### 6.2 L'arbre de décision

```mermaid
flowchart TD
    A["Accès des agents activé ?<br/>(Réglages → agents de code)"] -- non --> X1["SPEC_WRITER_UNAVAILABLE"]
    A -- oui --> B["La passerelle lit le bon dossier de données ?"]
    B -- non --> X2["Réponses d'une autre instance<br/>(autre code, autre base)"]
    B -- oui --> C["projectId = un id rendu par list_projects ?"]
    C -- non --> X3["NOT_FOUND"]
    C -- oui --> D["Story de ce projet, lisible ?"]
    D -- non --> X4["absente de la liste"]
    D -- oui --> E{"Statut ?"}
    E -- "Brouillon ou Implémentée" --> X5["absente de la liste<br/>get_feature : NOT_FOUND"]
    E -- "Prête ou En cours" --> F{"Le projet a un label Jira ?"}
    F -- non --> OK["Servie"]
    F -- oui --> G{"Story liée à un ticket ?"}
    G -- non --> OK
    G -- oui --> H{"Le ticket porte le label<br/>(dans l'index local) ?"}
    H -- oui --> OK
    H -- non --> X6["absente de la liste<br/>get_feature : NOT_IN_JIRA_SCOPE"]
    OK --> V{"Rédigée ?"}
    V -- oui --> V1["written = true<br/>get_feature : Markdown de la dernière version"]
    V -- non --> V2["written = false, latestVersion = 0<br/>get_feature : texte du ticket, retouché le cas échéant (localChanges)"]
```

Depuis la 034, un **ticket que personne n'a repris** est servi lui aussi, sans import :

```mermaid
flowchart TD
    T["Ticket de l'index local<br/>du projet Jira du projet"] --> T1{"Premier niveau ?<br/>(pas une sous-tâche)"}
    T1 -- non --> Y1["absent<br/>(se traite par next_task de son parent)"]
    T1 -- oui --> T2{"Porte le label du projet ?<br/>(si un label est réglé)"}
    T2 -- non --> Y2["absent<br/>get_feature : NOT_IN_JIRA_SCOPE"]
    T2 -- oui --> T3{"Déjà repris par une story ?"}
    T3 -- oui --> Y3["servi comme story<br/>(source STORY, règles ci-dessus)"]
    T3 -- non --> T4{"Statut Jira traduit (033) ?"}
    T4 -- "Terminé (Implémentée)" --> Y4["absent"]
    T4 -- "Prête ou En cours" --> TK["Servi : id = clé Jira, source TICKET,<br/>written = false"]
```

En résumé, une story est servie quand **toutes** ces conditions sont vraies :

1. l'accès des agents est activé, et la passerelle lit le dossier de données de cette instance ;
2. l'agent demande le bon projet (`list_projects`, puis l'id du projet) ;
3. la story est **Prête à implémenter** ou **En cours**. Un brouillon, statut par défaut d'une story
   importée, n'est jamais servi ;
4. si le projet a un label de reconnaissance et que la story est liée à un ticket, ce ticket porte le
   label. C'est l'**index local** qui fait foi : un label ajouté à la main dans Jira compte après la
   synchronisation suivante.

Qu'elle soit rédigée ou non ne change plus rien depuis la 032.

Un ticket non repris est servi quand il est du premier niveau, porte le label du projet (si un label
est réglé), n'est pas terminé et que son statut, traduit par la correspondance du projet (033), vaut
Prête ou En cours. La liste est lue dans l'**index local**, sans appel à Jira : un ticket arrivé depuis
la dernière synchronisation n'y figure pas encore.

### 6.3 Ce que l'agent peut demander

| Outil | Entrée | Rend / fait |
|---|---|---|
| `list_projects` | — | Projets (id, nom, clé Jira). |
| `list_features` | `projectId`, `sprint` facultatif | Stories et tickets non repris : id, `source` (STORY ou TICKET), clé Jira, titre, statut, statut Jira, dernière version, `written`, sprint. Le sprint en cours d'abord ; `sprint=true` ne rend que lui. |
| `get_feature` | `featureId` : id rendu par `list_features` **ou clé Jira** | Markdown ou texte du ticket (relu dans Jira pour un ticket non repris ; texte retouché pour une story sans version, avec `localChanges` vrai tant qu'il n'est pas envoyé dans Jira, 037), connaissance, clé et type du ticket, ticket parent, sprint en cours, tâches et avancement. 035 : `ticketChanged` et `jiraDiff` depuis la lecture précédente de la connexion ; la lecture est enregistrée. |
| `next_task` | `featureId` | Prochaine tâche dans le périmètre du label, ou `NO_TASKS`, `NONE_LEFT`, `ALL_HELD`. 035 : `ticketChanged`, `jiraDiff`. 038 : le résultat attendu (`outcome`) d'une tâche créée reprend la description de sa sous-tâche, qui fait foi. |
| `start_task` / `complete_task` | `featureId`, `taskKey` (clé Jira de la sous-tâche) | Démarrage ou fin de la sous-tâche dans Jira, compte rendu en commentaire. 035 : refus `TICKET_CHANGED` (409, avec le diff) si le ticket a changé depuis la lecture de la connexion. |
| `set_feature_status` | `featureId`, statut | Pour une feature sans tâches seulement (§ 5). |
| `search_knowledge` | `projectId`, requête | Recherche dans la connaissance du projet. |

Depuis la 034, toute opération accepte une clé Jira (`AGD-42`) à la place de l'id : la clé désigne
la story liée si elle existe, sinon le ticket servi. Une passerelle antérieure à la 034 refuse encore
les clés (« doit être un identifiant rendu par un autre outil ») : relancer l'agent pour qu'il prenne
la nouvelle passerelle.

Les outils de tâches acceptent une feature dans tout statut **sauf Brouillon**, y compris
Implémentée. `get_feature`, lui, ne sert que les statuts Prête et En cours.

### 6.4 Écrire sur un ticket non repris (034)

```mermaid
sequenceDiagram
    participant AG as Agent de code
    participant SW as spec-writer
    participant J as Jira
    AG->>SW: set_feature_status / next_task / start_task / complete_task (AGD-42)
    SW->>SW: AGD-42 lié à une story ?
    alt non, et servi
        SW->>J: lit le ticket
        SW->>SW: import tel quel (sans IA), dans le projet du ticket<br/>journal : IMPORT_TICKET par l'agent
    end
    SW->>SW: l'opération continue sur la story
    SW-->>AG: résultat (id = UUID de la story)
```

L'import est sérialisé par clé : deux écritures simultanées ne créent qu'une story. Une lecture
(`list_features`, `get_feature`) ne crée jamais rien. L'import échoue comme celui de l'interface :
Jira injoignable, ou description trop courte pour un besoin (`IMPORT_UNSTRUCTURABLE`). Dans ce cas
rien n'est créé.

### 6.5 Un ticket qui change pendant qu'un agent travaille (035)

```mermaid
sequenceDiagram
    participant AG as Agent (connexion A)
    participant SW as spec-writer
    participant J as Jira
    AG->>SW: get_feature AGD-42
    SW->>J: relit le ticket
    SW->>SW: lecture enregistrée pour A (texte du ticket)
    Note over J: quelqu'un modifie AGD-42
    AG->>SW: start_task AGD-42 / AGD-43
    SW->>J: relit le ticket
    SW-->>AG: 409 TICKET_CHANGED + diff depuis la lecture de A
    AG->>SW: get_feature AGD-42 (ticketChanged vrai, jiraDiff)
    AG->>SW: start_task AGD-42 / AGD-43 → accepté
```

- La règle vaut par connexion : une connexion qui n'a jamais lu le ticket n'est pas refusée.
- Jira injoignable : le dernier texte connu sert à la comparaison.
- Un ticket lu sans être repris, puis importé implicitement après un changement, est refusé de la
  même façon (la lecture est rangée par clé).
- Les lectures sont purgées après 7 jours.

## 7. Diagnostic rapide

| Symptôme | Causes probables |
|---|---|
| `list_features` renvoie une liste vide | Stories en Brouillon ou Implémentées ; mauvais `projectId` ; tickets sans le label du projet ou pas encore synchronisés ; passerelle qui joint une autre instance (§ 6.1). Avec `sprint=true` : aucun sprint actif lu (voir la rubrique « Sprint en cours » de l'accueil). |
| `get_feature` refuse une clé Jira | Passerelle antérieure à la 034 : relancer l'agent (`/mcp` dans Claude Code). Depuis, la passerelle transmet tout identifiant à spec-writer sans en juger la forme ; seul spec-writer répond `NOT_FOUND`. Sinon `NOT_FOUND` : ticket terminé, sous-tâche, d'un autre projet ou absent de l'index. |
| `IMPORT_UNSTRUCTURABLE` à la première écriture | Le ticket n'a presque pas de texte : compléter sa description dans Jira. |
| `get_feature` : `NOT_FOUND` sur un id valide | Statut Brouillon ou Implémentée, ou story supprimée. |
| `NOT_IN_JIRA_SCOPE` | Le ticket lié (ou la sous-tâche) ne porte pas le label du projet dans l'index local. Ajouter le label dans Jira, puis synchroniser. |
| `SPEC_WRITER_UNAVAILABLE` | Outil arrêté, accès des agents coupé, ou erreur 403, 428 ou 502 côté outil. |
| `STATUS_FOLLOWS_TASKS` | La feature a des tâches : passer par `next_task`, `start_task` et `complete_task`. |
| `TICKET_CHANGED` à `start_task` ou `complete_task` | Le ticket a changé dans Jira depuis le `get_feature` de cette connexion : relire la feature, puis recommencer. |
| Pas de bandeau malgré un changement dans Jira | Seul le statut a changé (le texte comparé est le titre et la description) ; story pas « en travail » (§ 3.4) ; Jira injoignable. Ouvrir la page de la story relit le ticket. |

## 8. Écarts relevés en écrivant ce document

Ces points sont constatés dans le code et ne sont pas encore tranchés :

- **Création d'un ticket depuis une story implémentée** : `CreateJiraTicket` ne vérifie pas
  `SpecificationLock`, alors que le README dit qu'une spécification implémentée ne s'envoie pas vers
  Jira. L'envoi (`PushToJira`) est bien verrouillé.
- **Label à l'envoi** : le label du projet est posé à l'import, à la création et sur les
  sous-tâches, mais **pas** à l'envoi d'une version vers un ticket déjà lié. Un ticket lié avant le
  réglage du label reste hors périmètre des agents tant qu'on ne lui ajoute pas le label dans Jira.
- **Changements Jira sur une story qui n'est pas en travail** : seule la surveillance (§ 3.4) les
  détecte avant l'envoi. Une story inactive depuis plus de 24 heures ne les voit qu'à l'ouverture de
  sa page, ou au prochain envoi, comme un conflit.
- **Lien perdu** : la mention « lien Jira perdu » n'est effacée que par la suppression de la story.
  Depuis la 033, la story redevient un brouillon et son statut Jira est oublié.
