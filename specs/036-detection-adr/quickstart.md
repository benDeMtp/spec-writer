# Quickstart: Détection complète des ADR du projet

Prérequis : dev mode (`quarkus_start`) ou jar de `verify`, données de test.

1. **Forme hors menu** (US1) : déclarer une source de documentation qui contient une page « Choix du
   mode de persistance » sous un menu « Conception », avec Contexte, Décision, Conséquences et
   « Statut : Accepté », et une page « FAQ » avec une rubrique « Décisions ». Indexer. La page des ADR
   liste « Choix du mode de persistance », Accepté ; la FAQ n'y est pas.
2. **Menu d'ADR** (US1, scénario 3) : une page sous « Architecture decision record » avec Décision et
   Statut seulement est listée.
3. **Sources** (US2) : déclarer une racine de sources qui contient `docs/adr/0003-choix-du-cache.md`,
   `docs/adr/README.md` et `docs/adr/template.md`. Indexer. Seul « Choix du cache » est listé, avec
   « Sources du code : … ». Les compteurs augmentent de 1.
4. **Réindexation ciblée** (US2, scénario 4) : supprimer le fichier, réindexer « Sources du code
   (ADR) » seule ; l'ADR disparaît, la documentation n'est pas relue.
5. **Doublon** (US3) : ajouter dans la documentation une page « ADR-3 Choix du cache ». Indexer. Une
   seule entrée « Choix du cache », avec « Aussi dans les sources : … » ; le compteur ne bouge pas.
6. **Sensibles** : un fichier `docs/adr/secret-0004.md` n'est jamais lu (pas d'ADR, pas d'erreur).

E2E : `npm --prefix e2e test -- us36-detection-adr`.
