package fr.kawamind.domain.exploration;

/**
 * Passage retenu (025, research.md R3) : texte pris dans la source, jamais celui du modèle, avec la
 * section d'où il vient ({@code ref#section}) et son titre.
 */
public record Passage(int section, String sectionTitle, String text) {
}
