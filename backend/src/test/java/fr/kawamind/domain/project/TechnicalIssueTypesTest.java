package fr.kawamind.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.kawamind.domain.error.DomainException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 030 (R10) : types de ticket Jira importés comme stories techniques. */
class TechnicalIssueTypesTest {

    @Test
    void doublonsRetiresSansCasseEtTypesNettoyes() {
        assertThat(TechnicalIssueTypes.of(List.of(" Tâche technique ", "tâche TECHNIQUE", "Spike")).issueTypes())
                .containsExactly("Tâche technique", "Spike");
        assertThat(TechnicalIssueTypes.NONE.issueTypes()).isEmpty();
    }

    @Test
    void zeroAVingtTypesDeUnACentCaracteres() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            many.add("Type " + i);
        }
        assertThatThrownBy(() -> TechnicalIssueTypes.of(many)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> TechnicalIssueTypes.of(List.of(" "))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> TechnicalIssueTypes.of(List.of("x".repeat(101)))).isInstanceOf(DomainException.class);
        assertThat(TechnicalIssueTypes.of(many.subList(0, 20)).issueTypes()).hasSize(20);
    }

    @Test
    void proposeSansCasseEtTypeNulFaux() {
        TechnicalIssueTypes types = TechnicalIssueTypes.of(List.of("Tâche technique"));
        assertThat(types.proposes("TÂCHE TECHNIQUE")).isTrue();
        assertThat(types.proposes("Story")).isFalse();
        assertThat(types.proposes(null)).isFalse();
        assertThat(TechnicalIssueTypes.NONE.proposes("Story")).isFalse();
    }
}
