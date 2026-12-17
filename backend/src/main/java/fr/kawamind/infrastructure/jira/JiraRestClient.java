package fr.kawamind.infrastructure.jira;

import fr.kawamind.domain.jira.CreatedIssue;
import fr.kawamind.domain.jira.IssueTrackerException;
import fr.kawamind.domain.jira.IssueTrackerException.Kind;
import fr.kawamind.domain.jira.JiraEndpoint;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.jira.JiraIssueSummary;
import fr.kawamind.domain.jira.IssueType;
import fr.kawamind.domain.jira.JiraSearchPage;
import fr.kawamind.domain.jira.LinkedJiraTicket;
import fr.kawamind.domain.jira.RequiredField;
import fr.kawamind.domain.port.ClockPort;
import fr.kawamind.domain.port.EpicLookup;
import fr.kawamind.domain.port.IssueTracker;
import fr.kawamind.domain.port.WikiMarkup;
import fr.kawamind.domain.port.SprintReader;
import fr.kawamind.domain.sprint.Sprint;
import fr.kawamind.domain.sprint.SprintOutcome;
import fr.kawamind.domain.sprint.SprintSnapshot;
import fr.kawamind.domain.jira.IssueLinkType;
import fr.kawamind.domain.jira.IssueStatus;
import fr.kawamind.domain.jira.TicketLink;
import fr.kawamind.domain.jira.TrackedIssue;
import fr.kawamind.domain.jira.TrackedIssuePage;
import fr.kawamind.domain.jira.ParentIssue;
import fr.kawamind.domain.jira.Subtask;
import fr.kawamind.domain.jira.Transition;
import java.util.Optional;
import io.quarkus.rest.client.reactive.QuarkusRestClientBuilder;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import org.jboss.logging.Logger;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.core.HttpHeaders;
import fr.kawamind.infrastructure.platform.ProxySettings;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Client Jira Server / Data Center (research.md R10) : jeton d'accès personnel en
 * {@code Authorization: Bearer}, autorité de certification interne facultative. Aucun corps de
 * réponse n'est journalisé ni repris dans les erreurs.
 */
@ApplicationScoped
public class JiraRestClient implements IssueTracker, EpicLookup, SprintReader {

    private static final Logger LOG = Logger.getLogger(JiraRestClient.class);
    private static final DateTimeFormatter JIRA_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
    static final String SEARCH_FIELDS = "summary,status,issuetype,updated";
    static final String ISSUE_FIELDS = "summary,description,updated,issuetype";
    /** Type du champ « Epic Link » de Jira Software (029, R1). */
    static final String EPIC_LINK_SCHEMA = "com.pyxis.greenhopper.jira:gh-epic-link";
    static final String TRACKED_FIELDS = "summary,description,status,issuetype,updated,parent,subtasks,issuelinks,labels";
    static final String STATUS_FIELDS = "status,updated,assignee";
    static final String PARENT_FIELDS = "summary,status,issuetype,subtasks";
    private static final int KEYS_PAGE = 100;
    private static final int AGILE_PAGE = 50;
    private static final int MAX_KEYS = 50_000;

    private final JiraThrottle throttle = new JiraThrottle();

    @Inject
    ClockPort clock;

    @Inject
    ProxySettings proxy;

    @Inject
    WikiMarkup markup;

    @Override
    public String serverVersion(JiraEndpoint endpoint) {
        return call(endpoint, api -> String.valueOf(api.serverInfo().get("version")));
    }

    @Override
    public String currentUser(JiraEndpoint endpoint) {
        return call(endpoint, api -> String.valueOf(api.myself().get("name")));
    }

    @Override
    public void project(JiraEndpoint endpoint, String projectKey) {
        call(endpoint, api -> api.project(projectKey));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Boolean> permissions(JiraEndpoint endpoint, String projectKey, Set<String> permissions) {
        Map<String, Object> body = call(endpoint,
                api -> api.myPermissions(projectKey, String.join(",", new TreeSet<>(permissions))));
        Map<String, Boolean> out = new HashMap<>();
        Object perms = body.get("permissions");
        if (perms instanceof Map<?, ?> map) {
            for (String p : permissions) {
                Object entry = map.get(p);
                out.put(p, entry instanceof Map<?, ?> e && Boolean.TRUE.equals(((Map<String, Object>) e).get("havePermission")));
            }
        }
        return out;
    }

    @Override
    public JiraSearchPage searchText(JiraEndpoint endpoint, String projectKey, String terms, int startAt, int maxResults) {
        String jql = JqlBuilder.textSearch(projectKey, terms);
        return summaries(call(endpoint, api -> api.search(jql, startAt, maxResults, SEARCH_FIELDS)), startAt);
    }

    private static JiraSearchPage summaries(Map<String, Object> body, int startAt) {
        List<JiraIssueSummary> issues = new ArrayList<>();
        if (body.get("issues") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> issue) {
                    Map<?, ?> fields = map(issue.get("fields"));
                    issues.add(new JiraIssueSummary(String.valueOf(issue.get("key")), text(fields.get("summary")),
                            name(fields.get("status")), name(fields.get("issuetype")), date(fields.get("updated"))));
                }
            }
        }
        return new JiraSearchPage(issues, number(body.get("startAt"), startAt), number(body.get("total"), issues.size()));
    }

    @Override
    public TrackedIssuePage searchUpdatedSince(JiraEndpoint endpoint, String projectKey, Instant since, int startAt,
            int maxResults) {
        String jql = JqlBuilder.updatedSince(projectKey, since);
        return trackedPage(endpoint, call(endpoint, api -> api.search(jql, startAt, maxResults, TRACKED_FIELDS)),
                startAt);
    }

    @Override
    public TrackedIssuePage searchOpenOrUpdatedSince(JiraEndpoint endpoint, String projectKey, Instant since,
            int startAt, int maxResults) {
        String jql = JqlBuilder.openOrUpdatedSince(projectKey, since);
        return trackedPage(endpoint, call(endpoint, api -> api.search(jql, startAt, maxResults, TRACKED_FIELDS)),
                startAt);
    }

    /** Les avertissements de Jira (clé supprimée entre-temps) sont ignorés, jamais journalisés. */
    @Override
    public List<TrackedIssue> issuesByKeys(JiraEndpoint endpoint, String projectKey, List<String> keys) {
        String jql = JqlBuilder.keys(projectKey, keys);
        return trackedPage(endpoint, call(endpoint, api -> api.searchLenient(jql, 0, KEYS_PER_READ, TRACKED_FIELDS,
                "warn")), 0).issues();
    }

    private TrackedIssuePage trackedPage(JiraEndpoint endpoint, Map<String, Object> body, int startAt) {
        List<TrackedIssue> issues = new ArrayList<>();
        if (body.get("issues") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> issue) {
                    String key = String.valueOf(issue.get("key"));
                    Map<?, ?> fields = map(issue.get("fields"));
                    String wiki = text(fields.get("description"));
                    Map<?, ?> status = map(fields.get("status"));
                    issues.add(new TrackedIssue(key, text(fields.get("summary")),
                            wiki == null ? "" : markup.toMarkdown(wiki, browse(endpoint, key)), text(status.get("name")),
                            text(map(status.get("statusCategory")).get("key")), name(fields.get("issuetype")),
                            date(fields.get("updated")), links(fields), labels(fields)));
                }
            }
        }
        return new TrackedIssuePage(issues, number(body.get("startAt"), startAt), number(body.get("total"), issues.size()));
    }

    /** Labels d'un ticket (024) ; vide sans le champ. */
    private static List<String> labels(Map<?, ?> fields) {
        List<String> labels = new ArrayList<>();
        if (fields.get("labels") instanceof List<?> list) {
            list.stream().filter(java.util.Objects::nonNull).map(String::valueOf).forEach(labels::add);
        }
        return labels;
    }

    /** Parent, sous-tâches et liens explicites d'un ticket (research.md R29) ; un lien incomplet est ignoré. */
    private static List<TicketLink> links(Map<?, ?> fields) {
        List<TicketLink> links = new ArrayList<>();
        String parent = text(map(fields.get("parent")).get("key"));
        if (parent != null) {
            links.add(TicketLink.parent(parent));
        }
        if (fields.get("subtasks") instanceof List<?> subtasks) {
            for (Object o : subtasks) {
                String key = text(map(o).get("key"));
                if (key != null) {
                    links.add(TicketLink.subtask(key));
                }
            }
        }
        if (fields.get("issuelinks") instanceof List<?> issueLinks) {
            for (Object o : issueLinks) {
                Map<?, ?> link = map(o);
                Map<?, ?> type = map(link.get("type"));
                String outward = text(map(link.get("outwardIssue")).get("key"));
                String inward = text(map(link.get("inwardIssue")).get("key"));
                if (outward != null) {
                    links.add(TicketLink.link(text(type.get("name")), TicketLink.Direction.OUTWARD,
                            text(type.get("outward")), outward));
                } else if (inward != null) {
                    links.add(TicketLink.link(text(type.get("name")), TicketLink.Direction.INWARD,
                            text(type.get("inward")), inward));
                }
            }
        }
        return links;
    }

    @Override
    public List<String> listKeys(JiraEndpoint endpoint, String projectKey) {
        String jql = JqlBuilder.allKeys(projectKey);
        List<String> keys = new ArrayList<>();
        int startAt = 0;
        while (keys.size() < MAX_KEYS) {
            int from = startAt;
            Map<String, Object> body = call(endpoint, api -> api.search(jql, from, KEYS_PAGE, "key"));
            int before = keys.size();
            if (body.get("issues") instanceof List<?> list) {
                list.stream().filter(Map.class::isInstance).map(o -> String.valueOf(((Map<?, ?>) o).get("key")))
                        .forEach(keys::add);
            }
            int read = keys.size() - before;
            startAt = number(body.get("startAt"), from) + read;
            if (read == 0 || startAt >= number(body.get("total"), 0)) {
                break;
            }
        }
        return keys;
    }

    @Override
    public IssueStatus issueStatus(JiraEndpoint endpoint, String issueKey) {
        requireKey(issueKey);
        Map<String, Object> body = call(endpoint, api -> api.issue(issueKey, STATUS_FIELDS));
        Map<?, ?> fields = map(body.get("fields"));
        Map<?, ?> status = map(fields.get("status"));
        return new IssueStatus(String.valueOf(body.get("key")), text(status.get("name")),
                text(map(status.get("statusCategory")).get("key")), date(fields.get("updated")),
                text(map(fields.get("assignee")).get("name")));
    }

    @Override
    public List<IssueLinkType> linkTypes(JiraEndpoint endpoint) {
        Map<String, Object> body = call(endpoint, JiraApi::issueLinkTypes);
        List<IssueLinkType> types = new ArrayList<>();
        if (body.get("issueLinkTypes") instanceof List<?> list) {
            for (Object o : list) {
                Map<?, ?> t = map(o);
                types.add(new IssueLinkType(text(t.get("id")), text(t.get("name")), text(t.get("inward")),
                        text(t.get("outward"))));
            }
        }
        return types;
    }

    @Override
    public void createLink(JiraEndpoint endpoint, String typeName, String outwardKey, String inwardKey) {
        requireKey(outwardKey);
        requireKey(inwardKey);
        Map<String, Object> link = new LinkedHashMap<>();
        link.put("type", Map.of("name", typeName));
        link.put("outwardIssue", Map.of("key", outwardKey));
        link.put("inwardIssue", Map.of("key", inwardKey));
        call(endpoint, api -> {
            api.createIssueLink(link);
            return null;
        });
    }

    private static String browse(JiraEndpoint endpoint, String key) {
        String server = endpoint.serverUrl();
        return (server.endsWith("/") ? server : server + "/") + "browse/" + key;
    }

    @Override
    public JiraIssue getIssue(JiraEndpoint endpoint, String issueKey) {
        requireKey(issueKey);
        Map<String, Object> body = call(endpoint, api -> api.issue(issueKey, ISSUE_FIELDS));
        Map<?, ?> fields = map(body.get("fields"));
        String description = text(fields.get("description"));
        return new JiraIssue(String.valueOf(body.get("key")), text(fields.get("summary")),
                description == null ? "" : description, date(fields.get("updated")), name(fields.get("issuetype")));
    }

    /** Champ du lien d'Epic de chaque instance, retrouvé une fois ; vide si l'instance n'en a pas (R1). */
    private final Map<String, Optional<String>> epicLinkFields = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public Optional<String> epicKeyOf(JiraEndpoint endpoint, String issueKey) {
        requireKey(issueKey);
        Optional<String> field = epicLinkField(endpoint);
        String current = issueKey;
        // une sous-tâche porte l'Epic par son ticket parent : deux niveaux au plus (FR-002)
        for (int level = 0; level < 2 && current != null; level++) {
            String key = current;
            String wanted = "parent,issuetype" + field.map(f -> "," + f).orElse("");
            Map<String, Object> body = call(endpoint, api -> api.issue(key, wanted));
            Map<?, ?> fields = map(body.get("fields"));
            String linked = field.map(f -> text(fields.get(f))).orElse(null);
            if (linked != null && LinkedJiraTicket.KEY.matcher(linked).matches()) {
                return Optional.of(linked);
            }
            Map<?, ?> parent = map(fields.get("parent"));
            String parentKey = text(parent.get("key"));
            Map<?, ?> parentType = map(map(parent.get("fields")).get("issuetype"));
            if (parentKey != null && isEpic(parentType)) {
                return Optional.of(parentKey);
            }
            boolean subtask = Boolean.TRUE.equals(map(fields.get("issuetype")).get("subtask"));
            current = subtask ? parentKey : null;
        }
        return Optional.empty();
    }

    @Override
    public EpicLookup.Epic epic(JiraEndpoint endpoint, String epicKey) {
        requireKey(epicKey);
        Map<String, Object> body = call(endpoint, api -> api.issue(epicKey, "summary,description,issuetype"));
        Map<?, ?> fields = map(body.get("fields"));
        String description = text(fields.get("description"));
        return new EpicLookup.Epic(String.valueOf(body.get("key")), text(fields.get("summary")),
                description == null ? "" : description);
    }

    @Override
    public List<String> remoteLinks(JiraEndpoint endpoint, String epicKey) {
        requireKey(epicKey);
        List<Map<String, Object>> links = call(endpoint, api -> api.remoteLinks(epicKey));
        List<String> out = new ArrayList<>();
        for (Map<String, Object> link : links == null ? List.<Map<String, Object>>of() : links) {
            String url = text(map(link.get("object")).get("url"));
            if (url != null && !url.isBlank()) {
                out.add(url.strip());
            }
        }
        return out;
    }

    private Optional<String> epicLinkField(JiraEndpoint endpoint) {
        return epicLinkFields.computeIfAbsent(endpoint.serverUrl(), k -> {
            List<Map<String, Object>> all = call(endpoint, JiraApi::fields);
            String byName = null;
            for (Map<String, Object> f : all == null ? List.<Map<String, Object>>of() : all) {
                String id = text(f.get("id"));
                if (id == null) {
                    continue;
                }
                if (EPIC_LINK_SCHEMA.equals(text(map(f.get("schema")).get("custom")))) {
                    LOG.infof("Jira : lien d'Epic lu dans le champ %s", id);
                    return Optional.of(id);
                }
                if (byName == null && "Epic Link".equalsIgnoreCase(text(f.get("name")))) {
                    byName = id;
                }
            }
            if (byName != null) {
                LOG.infof("Jira : lien d'Epic lu dans le champ %s (par son nom)", byName);
            }
            return Optional.ofNullable(byName);
        });
    }

    /** Oublie les champs retrouvés (tests : un même serveur simulé change de champs). */
    void forgetEpicLinkFields() {
        epicLinkFields.clear();
    }

    private static boolean isEpic(Map<?, ?> issueType) {
        // nom du type sur Jira Server, niveau de hiérarchie 1 sur Jira récent
        return "epic".equalsIgnoreCase(text(issueType.get("name")))
                || issueType.get("hierarchyLevel") instanceof Number n && n.intValue() == 1;
    }

    @Override
    public void updateDescription(JiraEndpoint endpoint, String issueKey, String wikiDescription) {
        requireKey(issueKey);
        call(endpoint, api -> {
            api.updateIssue(issueKey, Map.of("fields", Map.of("description", wikiDescription)));
            return null;
        });
    }

    static final int META_PAGE = 100;
    /** Garde-fou : un projet n'a pas des milliers de types ou de champs. */
    static final int META_MAX_PAGES = 10;

    @Override
    public List<IssueType> issueTypes(JiraEndpoint endpoint, String projectKey) {
        List<IssueType> types = new ArrayList<>();
        for (Map<?, ?> v : pages(endpoint, (api, start) -> api.createMetaIssueTypes(projectKey, start, META_PAGE))) {
            if (!Boolean.TRUE.equals(v.get("subtask"))) {
                types.add(new IssueType(String.valueOf(v.get("id")), text(v.get("name"))));
            }
        }
        return types;
    }

    @Override
    public List<RequiredField> requiredFields(JiraEndpoint endpoint, String projectKey, String issueTypeId) {
        List<RequiredField> fields = new ArrayList<>();
        for (Map<?, ?> v : pages(endpoint, (api, start) -> api.createMetaFields(projectKey, issueTypeId, start, META_PAGE))) {
            if (Boolean.TRUE.equals(v.get("required")) && !Boolean.TRUE.equals(v.get("hasDefaultValue"))) {
                fields.add(field(v));
            }
        }
        return fields;
    }

    @Override
    public CreatedIssue createIssue(JiraEndpoint endpoint, String projectKey, String issueTypeId, String summary,
            String wikiDescription, Map<String, Object> extraFields) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("project", Map.of("key", projectKey));
        fields.put("issuetype", Map.of("id", issueTypeId));
        fields.put("summary", summary);
        fields.put("description", wikiDescription);
        fields.putAll(extraFields);
        Map<String, Object> created = call(endpoint, api -> rejecting("la création", () -> api.createIssue(Map.of("fields", fields))));
        return new CreatedIssue(String.valueOf(created.get("id")), String.valueOf(created.get("key")));
    }

    /** Un 400 de Jira est un refus, avec ses causes ; les autres statuts suivent {@link #fromStatus}. */
    private static <T> T rejecting(String what, java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (WebApplicationException e) {
            if (e.getResponse() != null && e.getResponse().getStatus() == 400) {
                throw new IssueTrackerException(Kind.REJECTED, "Jira a refusé " + what, e, rejection(e));
            }
            throw e;
        }
    }

    @Override
    public Optional<IssueType> subtaskType(JiraEndpoint endpoint, String projectKey) {
        for (Map<?, ?> v : pages(endpoint, (api, start) -> api.createMetaIssueTypes(projectKey, start, META_PAGE))) {
            if (Boolean.TRUE.equals(v.get("subtask"))) {
                return Optional.of(new IssueType(String.valueOf(v.get("id")), text(v.get("name"))));
            }
        }
        return Optional.empty();
    }

    @Override
    public ParentIssue parentIssue(JiraEndpoint endpoint, String issueKey) {
        requireKey(issueKey);
        Map<String, Object> body = call(endpoint, api -> api.issue(issueKey, PARENT_FIELDS));
        Map<?, ?> fields = map(body.get("fields"));
        Map<?, ?> status = map(fields.get("status"));
        List<Subtask> subtasks = new ArrayList<>();
        if (fields.get("subtasks") instanceof List<?> list) {
            for (Object o : list) {
                Map<?, ?> sub = map(o);
                Map<?, ?> subFields = map(sub.get("fields"));
                Map<?, ?> subStatus = map(subFields.get("status"));
                String key = text(sub.get("key"));
                if (key != null) {
                    subtasks.add(new Subtask(key, text(subFields.get("summary")), text(subStatus.get("name")),
                            text(map(subStatus.get("statusCategory")).get("key"))));
                }
            }
        }
        return new ParentIssue(String.valueOf(body.get("key")), text(status.get("name")),
                text(map(status.get("statusCategory")).get("key")),
                Boolean.TRUE.equals(map(fields.get("issuetype")).get("subtask")), subtasks);
    }

    @Override
    public CreatedIssue createSubtask(JiraEndpoint endpoint, String projectKey, String parentKey, String issueTypeId,
            String summary, String wikiDescription, List<String> labels) {
        requireKey(parentKey);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("project", Map.of("key", projectKey));
        fields.put("issuetype", Map.of("id", issueTypeId));
        fields.put("parent", Map.of("key", parentKey));
        fields.put("summary", summary);
        fields.put("description", wikiDescription);
        if (labels != null && !labels.isEmpty()) {
            fields.put("labels", List.copyOf(labels));
        }
        Map<String, Object> created = call(endpoint,
                api -> rejecting("la sous-tâche", () -> api.createIssue(Map.of("fields", fields))));
        return new CreatedIssue(String.valueOf(created.get("id")), String.valueOf(created.get("key")));
    }

    @Override
    public void addLabel(JiraEndpoint endpoint, String issueKey, String label) {
        requireKey(issueKey);
        call(endpoint, api -> rejecting("le label", () -> {
            api.updateIssue(issueKey, Map.of("update", Map.of("labels", List.of(Map.of("add", label)))));
            return null;
        }));
    }

    @Override
    public void updateSummary(JiraEndpoint endpoint, String issueKey, String summary) {
        requireKey(issueKey);
        call(endpoint, api -> rejecting("le titre", () -> {
            api.updateIssue(issueKey, Map.of("fields", Map.of("summary", summary)));
            return null;
        }));
    }

    @Override
    public List<Transition> transitions(JiraEndpoint endpoint, String issueKey) {
        requireKey(issueKey);
        Map<String, Object> body = call(endpoint, api -> api.transitions(issueKey));
        List<Transition> out = new ArrayList<>();
        if (body.get("transitions") instanceof List<?> list) {
            for (Object o : list) {
                Map<?, ?> t = map(o);
                Map<?, ?> to = map(t.get("to"));
                out.add(new Transition(text(t.get("id")), text(t.get("name")),
                        text(map(to.get("statusCategory")).get("key")), text(to.get("name"))));
            }
        }
        return out;
    }

    @Override
    public void transition(JiraEndpoint endpoint, String issueKey, String transitionId) {
        requireKey(issueKey);
        call(endpoint, api -> rejecting("la transition", () -> {
            api.transition(issueKey, Map.of("transition", Map.of("id", transitionId)));
            return null;
        }));
    }

    @Override
    public void assign(JiraEndpoint endpoint, String issueKey, String login) {
        requireKey(issueKey);
        call(endpoint, api -> rejecting("l'affectation", () -> {
            api.assign(issueKey, Map.of("name", login));
            return null;
        }));
    }

    @Override
    public void addComment(JiraEndpoint endpoint, String issueKey, String wikiBody) {
        requireKey(issueKey);
        call(endpoint, api -> rejecting("le commentaire", () -> api.addComment(issueKey, Map.of("body", wikiBody))));
    }

    /** Causes d'un 400 de Jira : {@code errorMessages} et {@code errors} (champ : message). Jamais journalisées. */
    private static List<String> rejection(WebApplicationException e) {
        List<String> details = new ArrayList<>();
        try {
            Map<?, ?> body = e.getResponse().readEntity(Map.class);
            if (body.get("errorMessages") instanceof List<?> messages) {
                messages.forEach(m -> details.add(String.valueOf(m)));
            }
            if (body.get("errors") instanceof Map<?, ?> errors) {
                errors.forEach((field, message) -> details.add(field + " : " + message));
            }
        } catch (RuntimeException unreadable) {
            LOG.debug("Corps d'erreur Jira illisible", unreadable);
        }
        return details;
    }

    private static RequiredField field(Map<?, ?> v) {
        Map<?, ?> schema = map(v.get("schema"));
        String type = text(schema.get("type"));
        List<RequiredField.Option> options = new ArrayList<>();
        if (v.get("allowedValues") instanceof List<?> allowed) {
            for (Object o : allowed) {
                if (o instanceof Map<?, ?> m) {
                    Object label = m.get("name") != null ? m.get("name") : m.get("value");
                    options.add(new RequiredField.Option(String.valueOf(m.get("id")), String.valueOf(label)));
                }
            }
        }
        RequiredField.Kind kind;
        if (!options.isEmpty()) {
            kind = "array".equals(type) ? RequiredField.Kind.OPTIONS : RequiredField.Kind.OPTION;
        } else if ("string".equals(type)) {
            kind = RequiredField.Kind.TEXT;
        } else if ("number".equals(type)) {
            kind = RequiredField.Kind.NUMBER;
        } else if ("date".equals(type)) {
            kind = RequiredField.Kind.DATE;
        } else {
            kind = RequiredField.Kind.UNSUPPORTED;
        }
        return new RequiredField(String.valueOf(v.get("fieldId")), text(v.get("name")), kind, options);
    }

    /** Valeurs ({@code values}) de toutes les pages d'une ressource createmeta. */
    private List<Map<?, ?>> pages(JiraEndpoint endpoint, BiFunction<JiraApi, Integer, Map<String, Object>> page) {
        List<Map<?, ?>> values = new ArrayList<>();
        for (int i = 0, start = 0; i < META_MAX_PAGES; i++) {
            int from = start;
            Map<String, Object> body = call(endpoint, api -> page.apply(api, from));
            List<?> list = body.get("values") instanceof List<?> l ? l : List.of();
            list.forEach(o -> {
                if (o instanceof Map<?, ?> m) {
                    values.add(m);
                }
            });
            start += list.size();
            if (list.isEmpty() || start >= number(body.get("total"), start)) {
                break;
            }
        }
        return values;
    }

    private static void requireKey(String issueKey) {
        if (!LinkedJiraTicket.isKey(issueKey)) {
            throw new IllegalArgumentException("Clé de ticket invalide");
        }
    }

    private static Map<?, ?> map(Object o) {
        return o instanceof Map<?, ?> m ? m : Map.of();
    }

    private static String text(Object o) {
        return o == null ? null : o.toString();
    }

    private static String name(Object o) {
        return o instanceof Map<?, ?> m ? text(m.get("name")) : null;
    }

    private static int number(Object o, int fallback) {
        return o instanceof Number n ? n.intValue() : fallback;
    }

    static Instant date(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(o.toString(), JIRA_DATE).toInstant();
        } catch (DateTimeParseException e) {
            return OffsetDateTime.parse(o.toString()).toInstant();
        }
    }

    /**
     * Sprints actifs du projet par l'API Agile (031, research R1, R3) : tableaux Scrum du projet,
     * sprints actifs de chacun, clés des tickets du projet dans chaque sprint. Un 404 sur les
     * tableaux dit un Jira sans Jira Software ; un 403 ou aucun tableau, un projet sans sprint.
     */
    @Override
    public SprintSnapshot read(JiraEndpoint endpoint, String projectKey) {
        String jql = JqlBuilder.project(projectKey);
        List<Long> boards = new ArrayList<>();
        try {
            for (int startAt = 0;;) {
                int from = startAt;
                Map<String, Object> page = call(endpoint, JiraAgileApi.class,
                        api -> api.boards(projectKey, "scrum", from, AGILE_PAGE));
                List<?> values = page.get("values") instanceof List<?> l ? l : List.of();
                values.forEach(v -> {
                    if (map(v).get("id") instanceof Number id) {
                        boards.add(id.longValue());
                    }
                });
                startAt += values.size();
                if (values.isEmpty() || Boolean.TRUE.equals(page.get("isLast"))
                        || startAt >= number(page.get("total"), Integer.MAX_VALUE)) {
                    break;
                }
            }
        } catch (IssueTrackerException e) {
            if (e.kind() == Kind.NOT_FOUND) {
                return new SprintSnapshot(SprintOutcome.NO_AGILE, List.of(), Map.of(), clock.now());
            }
            if (e.kind() == Kind.FORBIDDEN) {
                return new SprintSnapshot(SprintOutcome.NO_BOARD, List.of(), Map.of(), clock.now());
            }
            throw e;
        }
        if (boards.isEmpty()) {
            return new SprintSnapshot(SprintOutcome.NO_BOARD, List.of(), Map.of(), clock.now());
        }
        List<Sprint> sprints = new ArrayList<>();
        Map<Long, Set<String>> members = new HashMap<>();
        for (long board : boards) {
            for (int startAt = 0;;) {
                int from = startAt;
                Map<String, Object> page = call(endpoint, JiraAgileApi.class,
                        api -> api.sprints(board, "active", from, AGILE_PAGE));
                List<?> values = page.get("values") instanceof List<?> l ? l : List.of();
                for (Object v : values) {
                    Map<?, ?> sprint = map(v);
                    String name = text(sprint.get("name"));
                    if (sprint.get("id") instanceof Number id && name != null && !name.isBlank()
                            && !members.containsKey(id.longValue())) {
                        sprints.add(new Sprint(id.longValue(), board, name, date(sprint.get("startDate")),
                                date(sprint.get("endDate"))));
                        members.put(id.longValue(), sprintKeys(endpoint, board, id.longValue(), jql));
                    }
                }
                startAt += values.size();
                if (values.isEmpty() || !Boolean.FALSE.equals(page.get("isLast"))) {
                    break;
                }
            }
        }
        return new SprintSnapshot(SprintOutcome.AVAILABLE, sprints, members, clock.now());
    }

    private Set<String> sprintKeys(JiraEndpoint endpoint, long board, long sprint, String jql) {
        Set<String> keys = new LinkedHashSet<>();
        for (int startAt = 0; keys.size() < MAX_KEYS;) {
            int from = startAt;
            Map<String, Object> page = call(endpoint, JiraAgileApi.class,
                    api -> api.sprintIssues(board, sprint, jql, "key", from, KEYS_PAGE));
            List<?> issues = page.get("issues") instanceof List<?> l ? l : List.of();
            issues.forEach(i -> {
                String key = text(map(i).get("key"));
                if (key != null) {
                    keys.add(key);
                }
            });
            startAt += issues.size();
            if (issues.isEmpty() || startAt >= number(page.get("total"), 0)) {
                break;
            }
        }
        return keys;
    }

    <T> T call(JiraEndpoint endpoint, Function<JiraApi, T> action) {
        return call(endpoint, JiraApi.class, action);
    }

    <A extends AutoCloseable, T> T call(JiraEndpoint endpoint, Class<A> api, Function<A, T> action) {
        for (int attempt = 1;; attempt++) {
            try {
                return once(endpoint, api, action);
            } catch (WebApplicationException e) {
                int status = e.getResponse() == null ? 0 : e.getResponse().getStatus();
                if (status != 429 || attempt >= RateLimitHandler.MAX_ATTEMPTS) {
                    throw fromStatus(status, e);
                }
                Duration delay = RateLimitHandler.delay(e.getResponse().getStringHeaders(), clock.now());
                LOG.infof("Jira limite le débit : nouvelle tentative dans %d s (%d/%d)", delay.toSeconds(), attempt + 1,
                        RateLimitHandler.MAX_ATTEMPTS);
                try {
                    Thread.sleep(delay.toMillis());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw fromStatus(status, e);
                }
            }
        }
    }

    private <A extends AutoCloseable, T> T once(JiraEndpoint endpoint, Class<A> type, Function<A, T> action) {
        throttle.acquire();
        A api = null;
        try {
            api = client(endpoint, type);
            return action.apply(api);
        } catch (ProcessingException e) {
            LOG.warnf("Jira injoignable (%s)", causes(e));
            LOG.debug("Détail de l'erreur Jira", e);
            throw new IssueTrackerException(Kind.UNREACHABLE, "Jira injoignable", e);
        } catch (IllegalArgumentException | IllegalStateException e) {
            LOG.warnf("Configuration Jira invalide (%s)", causes(e));
            throw new IssueTrackerException(Kind.UNREACHABLE, "Configuration Jira invalide", e);
        } finally {
            closeQuietly(api);
        }
    }

    private static void closeQuietly(AutoCloseable api) {
        if (api != null) {
            try {
                api.close();
            } catch (Exception e) {
                LOG.debug("Fermeture du client Jira", e);
            }
        }
    }

    /** Chaîne des types d'exception, sans leurs messages (ils peuvent citer l'adresse ou un en-tête). */
    static String causes(Throwable e) {
        StringBuilder out = new StringBuilder();
        for (Throwable t = e; t != null && out.length() < 300; t = t.getCause()) {
            if (!out.isEmpty()) {
                out.append(" <- ");
            }
            out.append(t.getClass().getSimpleName());
        }
        return out.toString();
    }

    static IssueTrackerException fromStatus(int status, Throwable cause) {
        Kind kind = switch (status) {
            case 401 -> Kind.UNAUTHORIZED;
            case 403 -> Kind.FORBIDDEN;
            case 404 -> Kind.NOT_FOUND;
            case 429 -> Kind.RATE_LIMITED;
            default -> status >= 500 || status == 0 ? Kind.UNREACHABLE : Kind.REJECTED;
        };
        return new IssueTrackerException(kind, "Jira a répondu " + status, cause);
    }

    private <A> A client(JiraEndpoint endpoint, Class<A> type) {
        String token = endpoint.token();
        URI server = URI.create(endpoint.serverUrl());
        QuarkusRestClientBuilder builder = QuarkusRestClientBuilder.newBuilder()
                .baseUri(server)
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .register((ClientRequestFilter) ctx -> ctx.getHeaders().putSingle(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        // le client de Quarkus ignore https.proxyHost : le proxy d'entreprise est appliqué ici (T139)
        proxy.forUri(server).ifPresent(p -> {
            builder.proxyAddress(p.host(), p.port());
            if (p.user() != null) {
                builder.proxyUser(p.user());
                builder.proxyPassword(p.password() == null ? "" : p.password());
            }
        });
        if (endpoint.caCertificatePath() != null) {
            builder.trustStore(JiraTlsConfigurer.trustStoreFromPem(Path.of(endpoint.caCertificatePath())), "");
        }
        return builder.build(type);
    }
}
