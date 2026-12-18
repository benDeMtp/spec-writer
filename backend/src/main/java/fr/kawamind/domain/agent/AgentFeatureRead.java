package fr.kawamind.domain.agent;

import java.time.Instant;

/** Texte du ticket d'une feature lu par une connexion d'agent (035, research R6). */
public record AgentFeatureRead(String connection, String issueKey, String ticketText, Instant readAt) {
}
