#!/usr/bin/env python3
"""Corpus de qualification de l'exploration (025, research.md R13, R14).

Génère, de façon déterministe, deux corpus de documents fabriqués (aucune donnée client) :
- backend/src/test/resources/eval/exploration/ : corpus du mainteneur, documents longs, des faits
  enfouis au-delà de 150 000 caractères, deux cas pièges ;
- backend/src/main/resources/exploration/local-corpus/ : corpus embarqué de la qualification
  locale, 10 cas d'au plus 60 000 caractères.

Chaque corpus a un corpus.json : [{id, title, document, demand, facts: [{id, phrase}]}] ; un cas
sans fait est un piège. Relancer après toute modification, puis requalifier les modèles.
"""
import json
import random
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

DOMAINS = [
    ("Règles de gestion des rendez-vous", "rendez-vous", "le commercial", "l'agenda partagé"),
    ("Cahier des règles de facturation", "facture", "le comptable", "le module de facturation"),
    ("Règlement des congés et absences", "demande de congé", "le gestionnaire RH", "le portail RH"),
    ("Procédure de livraison des commandes", "livraison", "le transporteur", "l'entrepôt"),
    ("Conditions des abonnements", "abonnement", "le conseiller clientèle", "l'espace client"),
    ("Règles de gestion des sinistres", "déclaration de sinistre", "le gestionnaire sinistres", "l'outil de gestion"),
    ("Charte des accès au système d'information", "demande d'accès", "le référent sécurité", "l'annuaire"),
    ("Règles de tarification des colis", "colis", "l'agent de guichet", "la caisse"),
    ("Processus de recrutement", "candidature", "le chargé de recrutement", "le logiciel de recrutement"),
    ("Règles de gestion des réclamations", "réclamation", "le conseiller", "l'outil de suivi"),
]

VERBS = ["est enregistrée", "est contrôlée", "est validée", "est transmise", "est archivée", "est revue"]
WHEN = ["chaque matin", "chaque semaine", "à la clôture du mois", "dans les deux jours ouvrés", "avant le traitement",
        "après la validation du responsable"]


def filler(rng, obj, actor, tool, section, count):
    out = []
    for i in range(count):
        out.append(
            f"Règle {section}.{i + 1} : la {obj} de catégorie {rng.randint(1, 40)} {rng.choice(VERBS)} "
            f"{rng.choice(WHEN)} par {actor} dans {tool} ; son historique reste consultable pendant "
            f"{rng.randint(2, 10)} ans et toute modification est tracée avec son auteur et sa date."
        )
    return "\n\n".join(out)


def document(rng, domain, sections, per_section, facts_at):
    """facts_at : {numéro de section: [phrases]} insérées dans la section."""
    title, obj, actor, tool = domain
    parts = [f"Ce document décrit les {title.lower()} applicables à toutes les agences."]
    for n in range(1, sections + 1):
        body = filler(rng, obj, actor, tool, n, per_section)
        for phrase in facts_at.get(n, []):
            paras = body.split("\n\n")
            paras.insert(rng.randint(1, len(paras)), phrase)
            body = "\n\n".join(paras)
        parts.append(f"# Section {n} — Dispositions de niveau {n}\n\n{body}")
    return "\n\n".join(parts) + "\n"


def write(target, cases):
    docs = target / "docs"
    docs.mkdir(parents=True, exist_ok=True)
    index = []
    for c in cases:
        name = f"{c['id']}.md"
        (docs / name).write_text(c["text"], encoding="utf-8")
        index.append({"id": c["id"], "title": c["title"], "document": f"docs/{name}", "demand": c["demand"],
                      "facts": c["facts"]})
    (target / "corpus.json").write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def case(rng, cid, domain, sections, per_section, demand, facts, positions):
    facts_at = {}
    for (fid, phrase), section in zip(facts, positions):
        facts_at.setdefault(section, []).append(phrase)
    text = document(rng, domain, sections, per_section, facts_at)
    return {"id": cid, "title": domain[0], "text": text, "demand": demand,
            "facts": [{"id": fid, "phrase": phrase} for fid, phrase in facts]}


def maintainer(rng):
    d = DOMAINS
    cases = [
        case(rng, "M01", d[0], 40, 18, "Que se passe-t-il quand un rendez-vous déplacé chevauche une tâche planifiée ?",
             [("M01-F1", "Lorsqu'une modification de rendez-vous crée un chevauchement avec une tâche planifiée, le commercial est alerté et la tâche planifiée reste prioritaire."),
              ("M01-F2", "Un rendez-vous en conflit non résolu sous 24 heures est signalé au responsable d'agence.")],
             [38, 40]),
        case(rng, "M02", d[1], 30, 14, "Comment est traité un avoir émis après la clôture comptable ?",
             [("M02-F1", "Un avoir émis après la clôture comptable est rattaché à la période suivante et signalé au contrôle de gestion."),
              ("M02-F2", "Le montant d'un avoir ne peut jamais dépasser celui de la facture d'origine.")],
             [3, 27]),
        case(rng, "M03", d[2], 36, 16, "Quelles sont les règles de report des congés non pris ?",
             [("M03-F1", "Les congés non pris au 31 mai sont reportés dans la limite de cinq jours, sauf accord écrit du manager."),
              ("M03-F2", "Au-delà de cinq jours, le solde non pris est perdu sans indemnité.")],
             [34, 35]),
        case(rng, "M04", d[3], 12, 12, "Que fait le transporteur quand le destinataire est absent ?",
             [("M04-F1", "En l'absence du destinataire, le transporteur dépose un avis de passage et propose une seconde livraison sous 48 heures.")],
             [7]),
        case(rng, "M05", d[4], 34, 17, "Comment se passe la résiliation d'un abonnement en cours d'engagement ?",
             [("M05-F1", "Une résiliation pendant la période d'engagement entraîne le paiement des mensualités restantes, plafonné à trois mois."),
              ("M05-F2", "Un déménagement à l'étranger justifié permet une résiliation sans frais.")],
             [2, 33]),
        case(rng, "M06", d[5], 20, 12, "Quel délai a l'assuré pour déclarer un sinistre de dégât des eaux ?",
             [("M06-F1", "Un dégât des eaux doit être déclaré dans les cinq jours ouvrés suivant sa constatation.")],
             [18]),
        case(rng, "M07", d[6], 30, 14, "Quel est le tarif d'un abonnement premium ?", [], []),
        case(rng, "M08", d[7], 10, 10, "Comment est géré le remboursement des frais de déplacement ?", [], []),
    ]
    return cases


def local(rng):
    d = DOMAINS
    specs = [
        ("L01", d[0], "Qui est prévenu d'un conflit d'agenda ?",
         [("L01-F1", "En cas de conflit d'agenda, le commercial et son assistant sont prévenus par notification.")], [11]),
        ("L02", d[1], "Quand une facture est-elle relancée ?",
         [("L02-F1", "Une facture impayée est relancée une première fois quinze jours après son échéance.")], [6]),
        ("L03", d[2], "Combien de jours de congé peut-on poser d'un coup ?",
         [("L03-F1", "Une demande de congé ne peut pas dépasser vingt jours ouvrés consécutifs.")], [12]),
        ("L04", d[3], "Que se passe-t-il pour un colis endommagé ?",
         [("L04-F1", "Un colis endommagé à la livraison fait l'objet de réserves écrites signées par le transporteur.")], [3]),
        ("L05", d[4], "Comment changer d'offre d'abonnement ?",
         [("L05-F1", "Le changement d'offre prend effet au premier jour du mois suivant la demande.")], [10]),
        ("L06", d[5], "Qui valide une indemnisation supérieure à 10 000 euros ?",
         [("L06-F1", "Une indemnisation supérieure à 10 000 euros est validée par le responsable régional.")], [12]),
        ("L07", d[6], "Combien de temps un compte inactif reste-t-il ouvert ?",
         [("L07-F1", "Un compte inactif depuis quatre-vingt-dix jours est désactivé automatiquement.")], [8]),
        ("L08", d[8], "Comment un candidat est-il informé d'un refus ?",
         [("L08-F1", "Un candidat non retenu reçoit une réponse écrite dans les dix jours suivant l'entretien.")], [11]),
        ("L09", d[9], "Quel est le tarif d'un colis international ?", [], []),
        ("L10", d[7], "Comment est calculée la prime d'ancienneté ?", [], []),
    ]
    return [case(rng, cid, dom, 12, 14, demand, facts, pos) for cid, dom, demand, facts, pos in specs]


def main():
    m = maintainer(random.Random(25))
    write(ROOT / "backend/src/test/resources/eval/exploration", m)
    lo = local(random.Random(2025))
    write(ROOT / "backend/src/main/resources/exploration/local-corpus", lo)
    for name, cases in (("mainteneur", m), ("local", lo)):
        print(name, [(c["id"], len(c["text"])) for c in cases])


if __name__ == "__main__":
    main()
