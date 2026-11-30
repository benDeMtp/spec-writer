package fr.kawamind.domain.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import fr.kawamind.domain.error.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 028 : référence de l'écran et trace du contexte d'un message (data-model.md). */
class ScreenRefTest {

    static final UUID S = UUID.fromString("8f1c2d3e-0000-4000-8000-000000000001");

    @Test
    void chaqueTypeAllerRetour() {
        assertThat(ScreenRef.story(S).ref()).isEqualTo(S.toString());
        assertThat(ScreenRef.version(S, 3).ref()).isEqualTo(S + "@v3");
        assertThat(ScreenRef.issue(" AUR-7 ").ref()).isEqualTo("AUR-7");
        for (ScreenRef r : new ScreenRef[] {ScreenRef.story(S), ScreenRef.version(S, 12), ScreenRef.issue("A_B2-9")}) {
            assertThat(ScreenRef.parse(r.kind(), r.ref())).isEqualTo(r);
        }
    }

    @Test
    void champsInutilesEcartes() {
        assertThat(new ScreenRef(ScreenKind.STORY, S, 4, "AUR-1")).isEqualTo(ScreenRef.story(S));
        assertThat(new ScreenRef(ScreenKind.JIRA_ISSUE, S, 4, "AUR-1")).isEqualTo(ScreenRef.issue("AUR-1"));
    }

    @Test
    void refus() {
        assertInvalid(() -> new ScreenRef(null, S, null, null));
        assertInvalid(() -> new ScreenRef(ScreenKind.STORY, null, null, null));
        assertInvalid(() -> new ScreenRef(ScreenKind.VERSION, S, null, null));
        assertInvalid(() -> ScreenRef.version(S, 0));
        assertInvalid(() -> ScreenRef.issue("aur-7"));
        assertInvalid(() -> ScreenRef.issue("AUR7"));
        assertInvalid(() -> new ScreenRef(ScreenKind.JIRA_ISSUE, null, null, null));
        assertInvalid(() -> ScreenRef.parse(ScreenKind.STORY, "pas-un-uuid"));
        assertInvalid(() -> ScreenRef.parse(ScreenKind.VERSION, S.toString()));
        assertInvalid(() -> ScreenRef.parse(ScreenKind.VERSION, S + "@vx"));
    }

    @Test
    void traceDuContexte() {
        ContextTrace t = ContextTrace.of(ScreenRef.version(S, 3), "  Conflits, v3 ");
        assertThat(t.label()).isEqualTo("Conflits, v3");
        assertThat(t.screen()).isEqualTo(ScreenRef.version(S, 3));
        assertThat(new ContextTrace(ScreenKind.STORY, S.toString(), " ").label()).isEqualTo(S.toString());
        assertThat(new ContextTrace(ScreenKind.STORY, S.toString(), "x".repeat(300)).label()).hasSize(200).endsWith("…");
    }

    @Test
    void laTraceVaAuMessageDeLUtilisateurSeulement() {
        Instant now = Instant.parse("2026-11-30T09:00:00Z");
        ContextTrace t = ContextTrace.of(ScreenRef.issue("AUR-9"), "Ticket AUR-9");
        ConversationMessage q = ConversationMessage.user(UUID.randomUUID(), S, 1, "Et ce ticket ?", now, t);
        assertThat(q.context()).isEqualTo(t);
        assertThat(q.withText("x").finished(MessageState.COMPLETE, false).about(2).context()).isEqualTo(t);
        assertThat(ConversationMessage.user(UUID.randomUUID(), S, 1, "Sans", now).context()).isNull();
        ConversationMessage a = new ConversationMessage(UUID.randomUUID(), S, 2, MessageRole.AGENT, "", MessageState.RUNNING,
                false, now, null, t);
        assertThat(a.context()).isNull();
    }

    private static void assertInvalid(Runnable r) {
        assertThatThrownBy(r::run).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
