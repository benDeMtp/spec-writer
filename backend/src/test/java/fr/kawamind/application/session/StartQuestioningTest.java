package fr.kawamind.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.application.jira.ImportJiraIssue;
import fr.kawamind.application.knowledge.SessionKnowledge;
import fr.kawamind.domain.consent.ConsentService;
import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import fr.kawamind.domain.jira.JiraIssue;
import fr.kawamind.domain.llm.ProposeQuestionsResult;
import fr.kawamind.domain.llm.ProposedQuestion;
import fr.kawamind.domain.question.QuestionTheme;
import fr.kawamind.domain.session.ImplementationStatus;
import fr.kawamind.domain.session.SessionState;
import fr.kawamind.domain.specification.Specs;
import fr.kawamind.domain.specification.SpecificationVersion;
import fr.kawamind.domain.specification.VersionOrigin;
import fr.kawamind.support.JiraWorld;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T019 (026, US3, R5) : la rédaction d'une story reprise commence par le questionnaire. */
class StartQuestioningTest {

    final JiraWorld w = new JiraWorld().configureJira().grant(ConsentService.JIRA).grant(ConsentService.COPILOT);
    StartQuestioning start;
    UUID story;

    static ProposeQuestionsResult batch() {
        return new ProposeQuestionsResult(List.of(new ProposedQuestion(QuestionTheme.ACTORS, "Qui est alerté ?",
                "Cadrer", List.of(), "", List.of())), List.of(), Set.of(QuestionTheme.GOAL));
    }

    @BeforeEach
    void setUp() {
        w.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        story = new ImportJiraIssue(w.tracker, w.jira, w.markup, w.llm, w.policy, w.sessions, w.projects, w.versions,
                w.tickets, w.clock, w.ids).asIs("PAY-4").session().id();
        start = new StartQuestioning(w.sessions, w.versions, w.llm, w.policy, w.clock, w.ids,
                SessionKnowledge.sheetOnly(w.projects));
    }

    @Test
    void premierLotDeduitDuTexteDuTicket() {
        w.llm.questions.add(batch());
        SessionSnapshot s = start.run(story);
        assertThat(s.session().state()).isEqualTo(SessionState.QUESTIONING);
        assertThat(s.questionnaire().pending()).hasSize(1);
        assertThat(w.llm.questionRequests.getFirst().need()).startsWith("Les clients doivent pouvoir payer");
        assertThat(w.sessions.questionnaire(story).orElseThrow().pending()).hasSize(1);
    }

    @Test
    void rienADemanderLaStoryResteAGenerer() {
        w.llm.questions.add(new ProposeQuestionsResult(List.of(), List.of(), Set.of(QuestionTheme.values())));
        SessionSnapshot s = start.run(story);
        assertThat(s.session().state()).isEqualTo(SessionState.READY_TO_GENERATE);
        assertThat(s.questionnaire().questions()).isEmpty();
    }

    @Test
    void refuseeSiDejaQuestionneeOuRedigee() {
        w.llm.questions.add(batch());
        start.run(story);
        assertThatThrownBy(() -> start.run(story)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        JiraWorld v = new JiraWorld().configureJira().grant(ConsentService.JIRA).grant(ConsentService.COPILOT);
        v.tracker.issues.put("PAY-5", new JiraIssue("PAY-5", "Remboursement",
                "wiki:Les clients doivent pouvoir être remboursés de leur panier annulé.", JiraWorld.JIRA_T0));
        UUID written = new ImportJiraIssue(v.tracker, v.jira, v.markup, v.llm, v.policy, v.sessions, v.projects,
                v.versions, v.tickets, v.clock, v.ids).asIs("PAY-5").session().id();
        v.versions.save(new SpecificationVersion(UUID.randomUUID(), written, 1, Specs.valid(), "h",
                VersionOrigin.GENERATED, "# R", v.clock.now()));
        StartQuestioning other = new StartQuestioning(v.sessions, v.versions, v.llm, v.policy, v.clock, v.ids,
                SessionKnowledge.sheetOnly(v.projects));
        assertThatThrownBy(() -> other.run(written)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void consentementCopilotExige() {
        JiraWorld c = new JiraWorld().configureJira().grant(ConsentService.JIRA);
        c.tracker.issues.put("PAY-4", new JiraIssue("PAY-4", "Paiement en ligne",
                "wiki:Les clients doivent pouvoir payer leur panier en ligne par carte bancaire.", JiraWorld.JIRA_T0));
        UUID id = new ImportJiraIssue(c.tracker, c.jira, c.markup, c.llm, c.policy, c.sessions, c.projects,
                c.versions, c.tickets, c.clock, c.ids).asIs("PAY-4").session().id();
        StartQuestioning s = new StartQuestioning(c.sessions, c.versions, c.llm, c.policy, c.clock, c.ids,
                SessionKnowledge.sheetOnly(c.projects));
        assertThatThrownBy(() -> s.run(id)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.CONSENT_REQUIRED));
        assertThat(c.llm.calls()).isZero();
        assertThatThrownBy(() -> start.run(UUID.randomUUID())).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    /** 032, FR-004 : une story implémentée sans version ne se rédige pas. */
    @Test
    void startQuestioningRefuseUneStoryImplementee() {
        new ChangeStatus(w.sessions, w.clock).run(story, ImplementationStatus.IMPLEMENTED, false);
        w.llm.questions.add(batch());
        assertThatThrownBy(() -> start.run(story)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.SPECIFICATION_LOCKED));
        assertThat(w.llm.calls()).isZero();
        assertThat(w.sessions.questionnaire(story).orElseThrow().questions()).isEmpty();
        assertThat(w.sessions.find(story).orElseThrow().state()).isEqualTo(SessionState.READY_TO_GENERATE);
    }
}
