package fr.kawamind.domain.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 029 (R9) : une question partie sans contexte n'a ni écran ni référence. */
class ContextTraceWithdrawnTest {

    @Test
    void sansContexteNiEcranNiReference() {
        ContextTrace t = ContextTrace.withdrawnTrace();
        assertThat(t.withdrawn()).isTrue();
        assertThat(t.kind()).isNull();
        assertThat(t.ref()).isNull();
        assertThat(t.screen()).isNull();
        assertThat(t.label()).isEqualTo(ContextTrace.WITHDRAWN_LABEL);
    }

    @Test
    void unContexteDEcranGardeSonEcran() {
        UUID s = UUID.randomUUID();
        ContextTrace t = ContextTrace.of(ScreenRef.version(s, 2), "Salles, v2");
        assertThat(t.withdrawn()).isFalse();
        assertThat(t.screen()).isEqualTo(ScreenRef.version(s, 2));
    }
}
