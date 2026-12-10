# Migration du déploiement continu vers GitLab CI et Helm

## Résumé

Le déploiement continu des modules passe de Jenkins à GitLab CI et au chart Helm commun.

## Détails

#### Réalisé

- Module facturation migré.

#### Reste à faire

- Migrer le module portail.
- Migrer le module notifications.
- Supprimer les jobs Jenkins de chaque module migré.

## Cas d'acceptation

#### SC-00-01 : Module déployé par le chart commun
- **En tant que** équipe de livraison
- **Étant donné** le module portail a son pipeline GitLab CI
- **Quand** je fusionne sur la branche principale
- **Alors** le module portail est déployé en recette par le chart Helm commun

## Hypothèses

Aucune.

## Exigences fonctionnelles

Aucune.

## Exigences techniques

- **ET-01** : Chaque module est déployé en recette par le chart Helm commun.
- **ET-02** : Les jobs Jenkins d'un module migré sont supprimés.
