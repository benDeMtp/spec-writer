package fr.kawamind.domain.jira;

/**
 * Filtres de la vue « Tickets Jira » sur le premier niveau (024, US2, research R6) : {@code label}
 * garde les tickets qui le portent (nul : pas de filtre) ; {@code done} garde les tickets terminés ;
 * {@code unlinked} ne garde que les tickets sans story liée dans le projet (027, tickets arrivés).
 */
public record IssueFilters(String label, boolean done, boolean unlinked) {

    /** Aucun filtre : tous les tickets de premier niveau. */
    public static final IssueFilters ALL = new IssueFilters(null, true);

    /** Sans le filtre des tickets non repris (027). */
    public IssueFilters(String label, boolean done) {
        this(label, done, false);
    }
}
