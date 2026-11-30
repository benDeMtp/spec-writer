# Contrat d'interface (028)

## Coquille

- Bouton « Agent » (`data-tour="agent-toggle"`, `aria-expanded`, `aria-controls="agent-panel"`)
  dans l'en-tête, sur toutes les routes du projet sauf : `/premiers-pas/**`, présentation de
  séance, `/conversation`, `/conversations/:cid`.
- Panneau `<aside id="agent-panel" aria-labelledby="agent-panel-title">` à droite, réglable
  (poignée clavier et pointeur), par-dessus l'écran sous 1 100 px (`role="dialog"`, `aria-modal`).
- Raccourci : Échap ferme le panneau quand le focus y est.

## Panneau

De haut en bas :
1. En-tête : titre (nom de la conversation, ou « Agent »), « Historique » (menu : conversations du
   projet avec story et date, renommer, supprimer), « Nouvelle conversation », « Agrandir »,
   « Fermer ».
2. Barre de discussion (seulement conversation de la story sur une version) : « Proposer une
   nouvelle version », rédaction suivie, « Revenir à la proposition ».
3. Fil (`sw-conversation-thread`) : questions avec leur contexte (« Conflits, v3 »), réponses,
   étapes, sources.
4. Ligne de contexte au-dessus de la saisie : « L'agent voit : Conflits, v3 » + bouton « Retirer »
   (`aria-label="Retirer le contexte Conflits, v3"`) ; retiré : « Sans contexte » + « Remettre ».
   Écran sans objet : « Projet Aurora ».
5. Saisie et envoi (comme aujourd'hui, mentions @, pièces jointes).

## Routes

| Route | Changement |
|---|---|
| `/conversation`, `/conversations/:cid` | vue plein écran ; « Réduire » revient à la page précédente, panneau ouvert ; hors du menu |
| `/sessions/:id/versions/:n?discussion=1` / `?edit=1` | ouvrent le panneau sur la conversation de la story |
| menu | Accueil, Stories (plus « Conversation ») |

## Visite guidée

Arrêt « agent » à la place de « conversation » : cible `agent-toggle` sur l'accueil. 13 arrêts.
