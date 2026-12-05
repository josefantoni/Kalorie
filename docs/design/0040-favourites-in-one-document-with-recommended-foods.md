# Design: Favourites in one document, with recommended foods

- **Status:** Implemented in `7651da18`, `e2a7c192` and `e74612e3`
- **Scope:** Backend, Cross-platform, iOS, Android
- **Date:** 2026-12-02

## Context and scope

Favourites are one document per food in `users/{uid}/favouriteFoods`, each a full snapshot of the food
([design 0003](0003-favourite-foods.md), [ADR 0009](../adr/0009-denormalised-nutrition-snapshots.md)).
The add-food sheet reads them on every open with `orderBy favourited_at desc, limit 50`, and Firestore
bills one read per returned document: a user with ten favourites pays ten reads per open.

A new user has no favourites, so the sheet opens empty: there is nothing to tap until they search.

This document does two things together, because the second is cheap only after the first:

1. Moves all of a user's favourites into one document, so the sheet reads one document whatever the
   number of favourites.
2. Adds recommended foods: a list chosen on the backend, written into the same document when an account
   is created (and by a migration for existing accounts), and shown in a separate *Recommended*
   section while the user has fewer than five favourites.

It covers the data model, the backend functions, the client behaviour on both platforms, the
migration and the rollout. It is rehearsed in `kalorie-test` ([design 0039](0039-test-firebase-project.md)).

## Goals

- Opening the add-food sheet costs one document read for every user.
- A user with fewer than five favourites sees the recommended foods in a *Recommended* section below
  *Favourites*, in the order the backend lists them, without the foods they already favourited.
- Favouriting a recommended food moves it to *Favourites*; removing the heart puts it back among the
  recommendations.
- The recommended list changes with a backend deploy, not an app release.
- No existing user loses a favourite, and released app versions keep working until the minimum
  version is raised.

## Non-goals

- Changing which foods are recommended per user, language or goal. Everyone gets the same list.
- Recommended foods in search. Search hoists only real favourites, as today.
- A heart, outlined or filled, on a recommended row. The section title says what the row is.
- Cheaper propagation of catalogue changes (see *Accepted trade-offs*).
- Manual reordering of favourites or recommendations.

## Design

### Data model

One document per user, `users/{uid}/stats/favourites`, next to `stats/foodFrequency`
([design 0020](0020-search-ranked-by-log-frequency.md)), which uses the same shape:

```
users/{uid}/stats/favourites
  entries: {
    "<food id>": {
      ...the favouriteFoods field set (id, food_item_kind, names, nutrition, portions, measure_unit,
         alcohol_by_volume, photo_url),
      favourited_at: number, seconds   // present = favourite
      recommended_order: number        // present = recommended, position in the backend list
    }
  }
```

- A favourite is an entry with `favourited_at`. A recommendation is an entry with `recommended_order`.
  An entry may have both: a favourited recommendation.
- `entries` is a map, not an array, so one entry is written or removed by its field path without
  rewriting the others.
- Security rules do not change: `users/{userId}/{document=**}` already lets the owner read and write it.

### Recommended foods

The list lives in `backend/functions/favourites.js` (`RECOMMENDED_FOOD_IDS`), in display order:

| Food | Catalogue id |
|---|---|
| Vejce slepičí | `7102695429905` |
| Kuřecí prsa syrová | `2000000000206` |
| Ovesné vločky | `6038882153971` |
| Rajče | `2000000000138` |
| Banán | `2000000000046` |
| Olej řepkový | `6535137888295` |
| Olivový olej | `5546229762423` |

Where the catalogue has several candidates, the plain item is chosen over a brand.

### Backend

- **`seedRecommendedFoods`** (`auth.user().onCreate`, v1 API of `firebase-functions`): reads the
  listed catalogue items and creates `stats/favourites` with them as recommendations. It never
  overwrites an existing document, and skips an id missing from the catalogue. Every install creates
  an anonymous account (ADR 0001), so it runs once per install.
- **`deleteFavouritesWithAccount`** (`auth.user().onDelete`): deletes the document. A released client's
  `DeleteAccountUseCase` knows only `stats/foodFrequency`, so without this the document would outlive
  the account.
- **`mirrorLegacyFavourites`** (`onDocumentWritten` on `users/{uid}/favouriteFoods/{id}`): copies a
  write by a released client into the document, merging so a recommendation's order survives. A
  removal drops the entry, or only its `favourited_at` when it is a recommendation, and never creates
  the document.
- **`propagateCatalogueChanges`** also renames and re-photographs entries in `stats/favourites`, at
  `entries.<id>` (in `foodFrequency` the snapshot is at `entries.<id>.item`), recommendations included
  ([ADR 0049](../adr/0049-catalogue-names-and-photos-propagate-into-users-copies.md)).

### Clients (iOS and Android alike)

- **Fetch** reads the one document and returns the favourites ordered by `favourited_at` descending,
  and all recommendations ordered by `recommended_order`. The 50-item limit goes away.
- **The sheet** shows *Favourites* (filled heart) and below it *Recommended* (no heart), the latter
  only while there are fewer than five favourites and without the favourited recommendations. Tapping
  a recommendation behaves like tapping a favourite: the snapshot is refreshed from the catalogue
  before the quantity screen opens ([ADR 0044](../adr/0044-external-favourites-are-upgraded-when-the-food-enters-the-catalogue.md)).
- **Add** writes the entry with `favourited_at`, keeping `recommended_order` if the entry had one.
- **Remove** deletes the entry, or for a recommendation writes it back without `favourited_at`.
- **Is favourite** checks `favourited_at` of the entry.
- **Refresh** rewrites the entry from the catalogue, keeping `favourited_at` and `recommended_order`.
- **Account deletion** deletes `stats/favourites` too, and the legacy `favouriteFoods` collection
  while it exists.
- **Merging an anonymous account** (ADR 0002) carries over only real favourites, from the document and
  from a legacy collection, and keeps the target account's own recommendation order. The target's
  recommendations are not touched.

Add and Remove read the document before writing, because only the entry says whether the food is a
recommendation: one read per heart tap, where a heart tap used to be a write alone.

### Migration and rollout

`scripts/migrate-favourites-to-document.js` walks every `users/{uid}` (with `listDocuments`, which also
returns users that have data but no `users/{uid}` document), and in one transaction per user merges the
legacy collection, the existing document and the recommendations into the document. An entry already
in the document wins, except that a `favourited_at` from the legacy collection is kept. `--dry-run`
writes nothing; the script exits non-zero when a user would end with fewer favourites than the legacy
collection holds. Running it twice changes nothing.

1. **Backend first.** Deploy the four functions, then run the migration. Released clients keep reading
   and writing `favouriteFoods`; the mirror keeps the document current.
2. **Release** iOS and Android versions that use only the document.
3. **Raise the minimum version** ([design 0026](0026-minimum-supported-version.md)) once both are in the
   stores. Then delete the legacy collection, `mirrorLegacyFavourites`, the `favouriteFoods.id`
   collection-group index and the `favouriteFoods` query in `propagate.js`.

Each step is rehearsed in `kalorie-test` first, with the released and the new client side by side.

### Cost

| Action | Before | After |
|---|---|---|
| Open the add-food sheet | one read per favourite | 1 read |
| Show recommendations | — | 0 (same document) |
| Heart on or off | 1 write | 1 read + 1 write |
| Account creation (every install) | 0 | 7 catalogue reads + 1 write |
| A catalogue name or photo change | every `stats` document once, plus matching favourites | every `stats` document, now about two per user |

### Accepted trade-offs

- **Propagation reads every `stats` document.** `propagate.js` cannot filter `stats` by the food id,
  because the id is a map key (`entries.<id>`) without an index, so it reads every `stats` document of
  every user on every catalogue name or photo change. That was already one document per user
  (`foodFrequency`); `favourites` makes it about two. At today's ~140 users that is a few hundred
  reads per change. It starts to matter at thousands of users: 20 photo approvals a day at 10 000
  users would be about 400 000 reads instead of 200 000, past the daily free tier. Then the fix is a
  separate task for both documents (an index over the `entries` map, if Firestore supports one for
  arbitrary keys, to be verified), not a reason to keep favourites as a collection.
- **A heart tap reads the document first.** Both screens that toggle the heart already know whether
  the food is a recommendation (the sheet from its fetch, the detail screen from its *is favourite*
  read), so the read could be dropped by passing that through. Hearts are tapped rarely; not done.
- **Seeding reads the catalogue on every install.** Seven reads per new account. A configuration
  document with ready snapshots would make it one, at the cost of keeping that document in sync with
  the catalogue.

## Alternatives considered

- **Recommendations hard-coded in the apps.** Free to read, but a list change needs two releases and
  the two platforms must not drift. Rejected by the owner: the list belongs on the backend.
- **A configuration document read by the client.** One read per open for users with fewer than five
  favourites, on top of the favourites. Seeding puts the recommendations in the document the client
  reads anyway.
- **Seeding recommendations into the `favouriteFoods` collection.** Seven more reads on every open for
  as long as they stay, and every reader of the collection (search hoisting, export, merge, deletion)
  would have to tell them apart. Viable only with one document.
- **Recommendations mixed into *Favourites* with an outlined heart.** Built and tried in `kalorie-test`;
  a *Favourites* list with items that are not favourites reads wrong. Rejected by the owner for a
  separate *Recommended* section.
- **The document outside `stats`** (`users/{uid}/favourites/all`). Propagation would need another
  unfiltered collection-group read with the same cost, and `stats` is already the home of per-user
  single-document aggregates.
- **Lazy migration on the client** (read the collection when the document is missing). Breaks for a
  user with two devices on different versions; the backend migration plus the mirror does not.
- **Mirroring both ways.** A new client's change would also reach a released client on another device,
  but two triggers writing into each other need loop protection. Not worth it for the weeks until the
  minimum version is raised.

## Cross-cutting concerns

- **Privacy.** No new personal data. Recommendations are catalogue content. Account deletion covers the
  document through the client and through `deleteFavouritesWithAccount`. The privacy policy and the
  deletion page already name favourite foods.
- **Document size.** A snapshot with portions is about 1–2 KB, so the 1 MiB document limit holds several
  hundred favourites. The client has no cap today (the old fetch stopped at 50).
- **Online only.** No offline behaviour is designed.

## Risks

- **A user with two devices on different versions** → favourites added on the new version are missing on
  the released one until it updates, because the mirror only runs from the collection to the document.
  Accepted until the minimum version is raised.
- **The seeding function runs after the first sheet open** (cold start) → a brand-new user briefly sees
  no recommendations. In practice the onboarding comes first.
- **Running the migration again after new clients shipped** → a favourite removed on a new client but
  still in the legacy collection would be restored. The migration runs once, before step 2.
- **A user exceeds the document size limit** → writes to favourites fail. Not expected at hundreds of
  favourites; a cap is to be decided if it ever comes close.
- **A recommended id disappears from the catalogue** → it is skipped at seeding and existing copies keep
  their snapshot. Check the list when the catalogue is cleaned up.

## Outcome

