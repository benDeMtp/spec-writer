package fr.kawamind.domain.error;

/**
 * 035 (US3) : le ticket d'une feature a changé dans Jira depuis la lecture de l'agent. Le diff est
 * rendu à l'agent à part du message, qui ne cite que la clé.
 */
public class TicketChangedException extends DomainException {

    private static final long serialVersionUID = 1L;

    private final String issueKey;
    private final transient String jiraDiff;

    public TicketChangedException(String issueKey, String jiraDiff) {
        super(ErrorCode.TICKET_CHANGED, "Le ticket " + issueKey + " a changé dans Jira depuis votre lecture : "
                + "relisez la feature (get_feature) avant de continuer.");
        this.issueKey = issueKey;
        this.jiraDiff = jiraDiff;
    }

    public String issueKey() {
        return issueKey;
    }

    public String jiraDiff() {
        return jiraDiff;
    }
}
