# Contrat REST : feature d'une story (029)

Toutes les routes demandent le cookie de session et l'en-tête `Origin` habituels. Les erreurs ont
le format `Problem` existant.

## `GET /api/sessions/{id}/feature`

Rend la dernière résolution gardée. Si elle a plus de 5 minutes ou s'il n'y en a pas, une
résolution est lancée en arrière-plan et `refreshing` vaut `true` (R7).

```json
{
  "mode": "AUTO",
  "state": "FOUND",
  "reason": null,
  "epic": { "key": "FEAT-12", "summary": "Réservation de salles", "url": "https://jira…/browse/FEAT-12" },
  "page": { "id": "123456", "title": "Feature — Réservation", "url": "https://confluence…/pages/viewpage.action?pageId=123456",
            "version": 7, "updatedAt": "2026-11-28T10:00:00Z", "verified": true },
  "candidates": [],
  "level": "REFERENCE",
  "checkedAt": "2026-12-02T09:00:00Z",
  "refreshing": false
}
```

- `state` vaut `FOUND`, `CHOSEN`, `EXCLUDED`, `AMBIGUOUS`, `NONE` ou `UNREADABLE`.
- `reason` n'est présent que pour `NONE` et `UNREADABLE`.
- `candidates` n'est non vide que pour `AMBIGUOUS`.
- `page` est `null` quand aucune page n'est retenue.

Erreurs : 404 `NOT_FOUND` (story inconnue ou d'un autre projet).

## `PUT /api/sessions/{id}/feature`

Corps, un seul des trois :

```json
{ "mode": "CHOSEN", "address": "https://confluence…/display/FEAT/Reservation" }
{ "mode": "CHOSEN", "pageId": "123456" }
{ "mode": "EXCLUDED" }
{ "mode": "AUTO" }
```

Résout aussitôt et rend la même vue que `GET`, avec `refreshing: false`.

Erreurs :
- 422 `VALIDATION_FAILED` : corps invalide, adresse et identifiant donnés ensemble, ou
  identifiant non numérique ;
- 422 `VALIDATION_FAILED` avec `detail` = `OTHER_HOST`, `NOT_A_PAGE`, `ACCESS_DENIED` ou
  `UNREACHABLE`, et le texte de l'ajout de racine (016, `ManageDocSources`) : l'adresse est d'un
  autre hôte, n'est pas une page, ou ne peut pas être lue ;
- 409 `CONFLUENCE_NOT_CONFIGURED` ;
- 404 `NOT_FOUND`.

Une page inaccessible n'est pas une erreur : la vue rendue est en `UNREADABLE`.

## Messages de conversation (028, étendu)

`POST /api/conversations/{id}/messages` accepte `withoutContext` (booléen, défaut `false`).
`true` est refusé (422) si `context` est aussi donné. La trace du message (`context`) gagne
`withdrawn: true` dans ce cas.

## Contexte d'écran (028, étendu)

`GET /api/projects/{id}/screen-context` : pour STORY et VERSION, le `label` se termine par
` · feature : <titre>` quand la feature est transmissible (`FOUND` ou `CHOSEN`).

## Fiabilité (016, étendue)

`GET` et `PUT /api/projects/{id}/reliability` : la liste des sortes comprend
`{ "origin": "FEATURE", "label": "Feature", "level": "REFERENCE", "default": "REFERENCE" }`.
