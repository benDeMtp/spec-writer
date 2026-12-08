package fr.kawamind.support;

import fr.kawamind.domain.jira.CreatedIssue;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.IssueLinkType;
import fr.kawamind.domain.jira.IssueStatus;
import fr.kawamind.domain.jira.IssueType;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.jira.TrackedIssuePage;
import fr.kawamind.domain.jira.ParentIssue;
import fr.kawamind.domain.jira.Subtask;
import fr.kawamind.domain.jira.Transition;
import java.util.Optional;
import java.time.Instant;
import fr.kawamind.domain.jira.IssueTrackerException.Kind;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.JiraIssueSummary;
import fr.kawamind.domain.jira.JiraSearchPage;
import fr.kawamind.domain.jira.RequiredField;
import fr.kawamind.domain.port.IssueTracker;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Jira en mémoire : tickets, journal des appels et des écritures, panne simulée. */
public class FakeIssueTracker implements IssueTracker {

    public final Map<String, JiraIssue> issues = new LinkedHashMap<>();
    public final List<JiraIssueSummary> searchResults = new ArrayList<>();
    /** Pages demandées à la recherche, {@code startAt+maxResults}. */
    public final List<String> searchPages = new ArrayList<>();
    /** Tickets du projet, du plus récent au plus ancien. */
    public final List<String> calls = new ArrayList<>();
    public final List<String> writes = new ArrayList<>();
    public Kind failure;
    /** Seuls les appels dont la trace commence ainsi échouent (Jira injoignable). */
    public String failingCall;
    /** Panne inattendue (ni {@code IssueTrackerException}) à la lecture des tickets suivis (005, US1). */
    public java.util.function.Supplier<? extends Throwable> unexpected;
    public final List<IssueType> types = new ArrayList<>(List.of(new IssueType("10002", "Bug"), new IssueType("10001", "Story")));
    public final Map<String, List<RequiredField>> required = new LinkedHashMap<>();
    public final List<Map<String, Object>> created = new ArrayList<>();
    public IssueTrackerException createFailure;
    /** 024 : refuse une création qui porte des labels (champ absent de l'écran de création). */
    public boolean rejectLabelsOnCreate;
    public long searchDelayMillis;
    /** Tickets de l'index de connaissance, par clé (research.md R20). */
    public final Map<String, TrackedIssue> tracked = new LinkedHashMap<>();
    /** Clés des tickets suivis renvoyés par les lectures de l'index, dans l'ordre, doublons compris. */
    public final List<String> read = new ArrayList<>();
    /** Délai simulé par ticket suivi renvoyé : le coût d'une lecture Jira suit le contenu lu (SC-001 de 003). */
    public long readDelayMillis;
    /** Liens créés : {@code type sortant -> entrant}. */
    public final List<String> links = new ArrayList<>();
    /** Panne de la seule création de lien. */
    public Kind linkFailure;

    private void unexpected() {
        if (unexpected != null) {
            Throwable t = unexpected.get();
            if (t instanceof Error e) {
                throw e;
            }
            throw (RuntimeException) t;
        }
    }

    private void fail() {
        if (failure != null) {
            throw new IssueTrackerException(failure, "simulé");
        }
        if (failingCall != null && !calls.isEmpty() && calls.get(calls.size() - 1).startsWith(failingCall)) {
            throw new IssueTrackerException(Kind.UNREACHABLE, "simulé");
        }
    }

    @Override
    public String serverVersion(JiraEndpoint endpoint) {
        calls.add("serverInfo");
        fail();
        return "9.12.3";
    }

    @Override
    public String currentUser(JiraEndpoint endpoint) {
        calls.add("myself");
        fail();
        return login;
    }

    @Override
    public void project(JiraEndpoint endpoint, String projectKey) {
        calls.add("project");
        fail();
    }

    @Override
    public Map<String, Boolean> permissions(JiraEndpoint endpoint, String projectKey, Set<String> permissions) {
        calls.add("mypermissions");
        fail();
        return Map.of(PERM_BROWSE, true, PERM_CREATE, true, PERM_EDIT, true);
    }

    @Override
    public JiraSearchPage searchText(JiraEndpoint endpoint, String projectKey, String terms, int startAt, int maxResults) {
        calls.add("search " + projectKey + " " + terms);
        if (searchDelayMillis > 0) {
            try {
                Thread.sleep(searchDelayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        fail();
        searchPages.add(startAt + "+" + maxResults);
        return new JiraSearchPage(searchResults.stream().skip(startAt).limit(maxResults).toList(), startAt,
                searchResults.size());
    }

    @Override
    public JiraIssue getIssue(JiraEndpoint endpoint, String issueKey) {
        calls.add("get " + issueKey);
        fail();
        JiraIssue issue = issues.get(issueKey);
        if (issue == null) {
            throw new IssueTrackerException(Kind.NOT_FOUND, issueKey);
        }
        return issue;
    }

    @Override
    public void updateDescription(JiraEndpoint endpoint, String issueKey, String wikiDescription) {
        calls.add("put " + issueKey);
        fail();
        writes.add(issueKey);
        JiraIssue old = issues.get(issueKey);
        issues.put(issueKey, new JiraIssue(issueKey, old == null ? issueKey : old.summary(), wikiDescription,
                old == null ? java.time.Instant.EPOCH : old.updated().plusSeconds(1)));
    }

    @Override
    public List<IssueType> issueTypes(JiraEndpoint endpoint, String projectKey) {
        calls.add("issuetypes " + projectKey);
        fail();
        return types;
    }

    @Override
    public List<RequiredField> requiredFields(JiraEndpoint endpoint, String projectKey, String issueTypeId) {
        calls.add("fields " + projectKey + " " + issueTypeId);
        fail();
        return required.getOrDefault(issueTypeId, List.of());
    }

    @Override
    public CreatedIssue createIssue(JiraEndpoint endpoint, String projectKey, String issueTypeId, String summary,
            String wikiDescription, Map<String, Object> extraFields) {
        calls.add("create " + projectKey + " " + issueTypeId);
        fail();
        if (createFailure != null) {
            throw createFailure;
        }
        if (rejectLabelsOnCreate && extraFields.containsKey("labels")) {
            throw new IssueTrackerException(Kind.REJECTED, "simulé", null,
                    List.of("labels : Le champ n'est pas sur l'écran de création."));
        }
        Map<String, Object> fields = new LinkedHashMap<>(extraFields);
        fields.put("summary", summary);
        fields.put("description", wikiDescription);
        created.add(fields);
        String key = projectKey + "-" + (100 + created.size());
        writes.add(key);
        issues.put(key, new JiraIssue(key, summary, wikiDescription, java.time.Instant.parse("2026-10-30T12:00:00Z")));
        return new CreatedIssue(String.valueOf(20000 + created.size()), key);
    }

    @Override
    public TrackedIssuePage searchUpdatedSince(JiraEndpoint endpoint, String projectKey, Instant since, int startAt,
            int maxResults) {
        calls.add("updatedSince " + projectKey + " " + since + " " + startAt);
        fail();
        unexpected();
        List<TrackedIssue> all = tracked.values().stream().filter(i -> i.key().startsWith(projectKey + "-"))
                .filter(i -> since == null || !i.updated().isBefore(since))
                .sorted(java.util.Comparator.comparing(TrackedIssue::updated)).toList();
        List<TrackedIssue> page = all.stream().skip(startAt).limit(maxResults).toList();
        page.forEach(this::readOne);
        return new TrackedIssuePage(page, startAt, all.size());
    }

    @Override
    public TrackedIssuePage searchOpenOrUpdatedSince(JiraEndpoint endpoint, String projectKey, Instant since,
            int startAt, int maxResults) {
        calls.add("openOrUpdatedSince " + projectKey + " " + since + " " + startAt);
        fail();
        unexpected();
        List<TrackedIssue> all = tracked.values().stream().filter(i -> i.key().startsWith(projectKey + "-"))
                .filter(i -> !"done".equals(i.statusCategory()) || !i.updated().isBefore(since))
                .sorted(java.util.Comparator.comparing(TrackedIssue::updated)).toList();
        List<TrackedIssue> page = all.stream().skip(startAt).limit(maxResults).toList();
        page.forEach(this::readOne);
        return new TrackedIssuePage(page, startAt, all.size());
    }

    @Override
    public List<TrackedIssue> issuesByKeys(JiraEndpoint endpoint, String projectKey, List<String> keys) {
        if (keys.isEmpty() || keys.size() > KEYS_PER_READ) {
            throw new IllegalArgumentException("de 1 à " + KEYS_PER_READ + " clés");
        }
        calls.add("byKeys " + projectKey + " " + keys.size());
        fail();
        List<TrackedIssue> found = keys.stream().map(tracked::get).filter(java.util.Objects::nonNull)
                .filter(i -> i.key().startsWith(projectKey + "-")).toList();
        found.forEach(this::readOne);
        return found;
    }

    private void readOne(TrackedIssue issue) {
        read.add(issue.key());
        if (readDelayMillis > 0) {
            try {
                Thread.sleep(readDelayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public List<String> listKeys(JiraEndpoint endpoint, String projectKey) {
        calls.add("keys " + projectKey);
        fail();
        return tracked.keySet().stream().filter(k -> k.startsWith(projectKey + "-")).toList();
    }

    @Override
    public IssueStatus issueStatus(JiraEndpoint endpoint, String issueKey) {
        calls.add("status " + issueKey);
        fail();
        TrackedIssue issue = tracked.get(issueKey);
        if (issue == null) {
            throw new IssueTrackerException(Kind.NOT_FOUND, "simulé");
        }
        return new IssueStatus(issueKey, issue.status(), issue.statusCategory(), issue.updated(), assignees.get(issueKey));
    }

    @Override
    public List<IssueLinkType> linkTypes(JiraEndpoint endpoint) {
        calls.add("linkTypes");
        fail();
        return List.of(new IssueLinkType("10000", "Blocks", "is blocked by", "blocks"),
                new IssueLinkType("10003", "Relates", "relates to", "relates to"));
    }

    @Override
    public void createLink(JiraEndpoint endpoint, String typeName, String outwardKey, String inwardKey) {
        calls.add("link " + outwardKey + " " + inwardKey);
        fail();
        if (linkFailure != null) {
            throw new IssueTrackerException(linkFailure, "simulé");
        }
        links.add(typeName + " " + outwardKey + " -> " + inwardKey);
        writes.add("link " + outwardKey);
    }

    // --- Tâches (015) : sous-tâches gardées dans tracked, workflow simple à trois catégories ---

    /** Type sous-tâche du projet ; vide pour simuler un projet sans sous-tâches. */
    public Optional<IssueType> subtaskType = Optional.of(new IssueType("10005", "Sous-tâche"));
    /** Stories connues : clé → vrai si le ticket est lui-même une sous-tâche. */
    public final Map<String, Boolean> parents = new LinkedHashMap<>();
    /** Sous-tâches d'une story, dans l'ordre de Jira. */
    public final Map<String, List<String>> children = new LinkedHashMap<>();
    /** Transitions propres à une sous-tâche ; sinon le workflow simple. */
    public final Map<String, List<Transition>> workflows = new LinkedHashMap<>();
    /** Transitions offertes selon le statut courant : {@code clé|statut}, prioritaires sur {@link #workflows}. */
    public final Map<String, List<Transition>> workflowsByStatus = new LinkedHashMap<>();
    /** Commentaires ajoutés : {@code clé : texte}. */
    public final List<String> comments = new ArrayList<>();
    /** Refus de Jira (droits, champ requis) à la transition ou au commentaire. */
    public Kind transitionFailure;
    public Kind subtaskCreateFailureAt;
    /** Numéro (1, 2…) de la création de sous-tâche qui échoue, 0 pour aucune. */
    public int failCreateSubtaskNumber;
    private int subtaskCount;

    /** Ajoute une sous-tâche existante sous une story. */
    public void addSubtask(String parentKey, String key, String summary, String category) {
        parents.putIfAbsent(parentKey, false);
        children.computeIfAbsent(parentKey, k -> new ArrayList<>()).add(key);
        tracked.put(key, new TrackedIssue(key, summary, "", statusName(category), category, "Sous-tâche",
                Instant.parse("2026-11-17T09:00:00Z")));
    }

    /** Change le statut d'une sous-tâche comme le ferait l'équipe dans Jira. */
    public void moveTo(String key, String category) {
        moveTo(key, category, statusName(category));
    }

    /** 023 : change le statut d'une sous-tâche vers un statut nommé du workflow (« Réalisée »). */
    public void moveTo(String key, String category, String status) {
        TrackedIssue i = tracked.get(key);
        tracked.put(key, new TrackedIssue(key, i.summary(), i.description(), status, category,
                i.issueType(), i.updated().plusSeconds(1), i.links(), i.labels()));
    }

    public static String statusName(String category) {
        return switch (category) {
            case "new" -> "À faire";
            case "indeterminate" -> "En cours";
            default -> "Terminé";
        };
    }

    @Override
    public Optional<IssueType> subtaskType(JiraEndpoint endpoint, String projectKey) {
        calls.add("subtaskType " + projectKey);
        fail();
        return subtaskType;
    }

    @Override
    public ParentIssue parentIssue(JiraEndpoint endpoint, String issueKey) {
        calls.add("parent " + issueKey);
        fail();
        Boolean subtask = parents.get(issueKey);
        if (subtask == null) {
            throw new IssueTrackerException(Kind.NOT_FOUND, "simulé");
        }
        List<Subtask> subs = children.getOrDefault(issueKey, List.of()).stream().map(tracked::get)
                .filter(java.util.Objects::nonNull)
                .map(t -> new Subtask(t.key(), t.summary(), t.status(), t.statusCategory())).toList();
        return new ParentIssue(issueKey, "À faire", "new", subtask, subs);
    }

    @Override
    public CreatedIssue createSubtask(JiraEndpoint endpoint, String projectKey, String parentKey, String issueTypeId,
            String summary, String wikiDescription, List<String> labels) {
        calls.add("createSubtask " + parentKey + " " + summary);
        fail();
        subtaskCount++;
        if (failCreateSubtaskNumber == subtaskCount) {
            throw new IssueTrackerException(subtaskCreateFailureAt == null ? Kind.UNREACHABLE : subtaskCreateFailureAt,
                    "simulé");
        }
        int number = 120 + tracked.size() + 1;
        String key = projectKey + "-" + number;
        while (tracked.containsKey(key)) {
            key = projectKey + "-" + ++number;
        }
        addSubtask(parentKey, key, summary, "new");
        if (labels != null && !labels.isEmpty()) {
            tracked.put(key, tracked.get(key).withLabels(labels));
            calls.add("labels " + key + " " + String.join(",", labels));
        }
        writes.add(key);
        return new CreatedIssue(String.valueOf(30000 + number), key);
    }

    @Override
    public void updateSummary(JiraEndpoint endpoint, String issueKey, String summary) {
        calls.add("summary " + issueKey + " " + summary);
        fail();
        TrackedIssue i = tracked.get(issueKey);
        tracked.put(issueKey, new TrackedIssue(issueKey, summary, i.description(), i.status(), i.statusCategory(),
                i.issueType(), i.updated()));
        writes.add("summary " + issueKey);
    }

    // --- Labels (024) ---

    /** Refus simulé de l'ajout d'un label, sans toucher aux autres appels. */
    public Kind labelFailure;

    @Override
    public void addLabel(JiraEndpoint endpoint, String issueKey, String label) {
        calls.add("label " + issueKey + " " + label);
        fail();
        if (labelFailure != null) {
            throw new IssueTrackerException(labelFailure, "simulé", null, List.of("labels : Le champ n'est pas sur l'écran."));
        }
        TrackedIssue i = tracked.get(issueKey);
        if (i != null && !i.labels().contains(label)) {
            List<String> labels = new ArrayList<>(i.labels());
            labels.add(label);
            tracked.put(issueKey, i.withLabels(labels));
        }
        writes.add("label " + issueKey);
    }

    // --- Affectation (023, US5) ---

    /** Login du propriétaire du jeton, rendu par {@code myself}. */
    public String login = "ada";
    /** Personne affectée à chaque ticket (login). */
    public final Map<String, String> assignees = new LinkedHashMap<>();
    /** Refus simulé de l'affectation (droit manquant…), sans toucher aux autres appels. */
    public Kind assignFailure;

    @Override
    public void assign(JiraEndpoint endpoint, String issueKey, String login) {
        calls.add("assign " + issueKey + " " + login);
        fail();
        if (assignFailure != null) {
            throw new IssueTrackerException(assignFailure, "simulé", null, List.of("L'utilisateur ne peut pas être affecté."));
        }
        assignees.put(issueKey, login);
    }

    @Override
    public List<Transition> transitions(JiraEndpoint endpoint, String issueKey) {
        calls.add("transitions " + issueKey);
        fail();
        List<Transition> byStatus = tracked.containsKey(issueKey)
                ? workflowsByStatus.get(issueKey + "|" + tracked.get(issueKey).status()) : null;
        if (byStatus != null) {
            return byStatus;
        }
        if (workflows.containsKey(issueKey)) {
            return workflows.get(issueKey);
        }
        String current = tracked.get(issueKey).statusCategory();
        return java.util.stream.Stream.of(new Transition("11", "Remettre à faire", "new"),
                new Transition("21", "Commencer", "indeterminate"), new Transition("31", "Terminer", "done"))
                .filter(t -> !t.toCategory().equals(current)).toList();
    }

    @Override
    public void transition(JiraEndpoint endpoint, String issueKey, String transitionId) {
        calls.add("transition " + issueKey + " " + transitionId);
        fail();
        if (transitionFailure != null) {
            throw new IssueTrackerException(transitionFailure, "simulé");
        }
        Transition t = transitions(endpoint, issueKey).stream().filter(x -> x.id().equals(transitionId)).findFirst()
                .orElseThrow(() -> new IssueTrackerException(Kind.REJECTED, "simulé"));
        calls.remove(calls.size() - 1);
        moveTo(issueKey, t.toCategory(), t.toStatus() == null ? statusName(t.toCategory()) : t.toStatus());
        writes.add("transition " + issueKey + " " + t.toCategory());
    }

    @Override
    public void addComment(JiraEndpoint endpoint, String issueKey, String wikiBody) {
        calls.add("comment " + issueKey);
        fail();
        if (transitionFailure != null) {
            throw new IssueTrackerException(transitionFailure, "simulé");
        }
        comments.add(issueKey + " : " + wikiBody);
    }
}
