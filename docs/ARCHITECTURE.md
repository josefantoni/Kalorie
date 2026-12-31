# Architecture overview

A description of what exists today. This document is **living** — update it when the structure
changes. It is not a plan and not a history; for those see `docs/design/` and `docs/adr/`.

Written retroactively, area by area, following `docs/README.md` → *Documenting code that
already exists*. The areas below are covered; the audit findings each one produced are in
`TODO.md`.

**This document is the entry point into `docs/`.** Each section opens with the ADRs and design
docs covering its area, so reading one section gives the full reading list for that area without
opening anything else. **Where this document and an ADR or design doc disagree, this document
wins** — it is the current state, they are the record of why. A frozen document it contradicts
carries a Status line saying so; changing a section here in a way that contradicts a document on
its *Read first:* line means updating that Status line in the same commit (`docs/README.md` →
*Marking a frozen document as outdated*).

## Contents

1. [Data layer and Firestore model](#1-data-layer-and-firestore-model)
2. [Food search and catalogue](#2-food-search-and-catalogue)
3. [Dashboard and meal types](#3-dashboard-and-meal-types)
4. [Food entry flow](#4-food-entry-flow)
5. [Cross-cutting concerns](#5-cross-cutting-concerns)
6. [Authentication](#6-authentication)
7. [Catalogue moderation](#7-catalogue-moderation)
8. [Data export](#8-data-export)

---

## 1. Data layer and Firestore model

**Scope:** `Backend` for the collection layout, field names and security rules;
`Cross-platform` for the encoding conventions; `iOS` for the provider shape.

**Read first:** [design 0001](design/0001-user-authentication.md) (the `users` collection and the
first version of the security rules), [design 0003](design/0003-favourite-foods.md)
(`favouriteFoods`, and why `food_item_id` is required), [design 0006](design/0006-own-daily-meals.md)
(`myCreatedMeals`, and what `food_item_id` means once a meal can be logged),
[design 0008](design/0008-food-portions.md) (`portions` on `foodItems`/`myCreatedMeals`, and the
barcode-keyed `foodItemPortions` collection), [design 0009](design/0009-catalogue-moderation.md)
(`foodItemSubmissions`, and the maintainer claim narrowing `foodItems` writes — see § 7),
[design 0012](design/0012-report-incorrect-catalogue-data.md) (`foodItemReports`; its fixed
`{barcode}_{userId}` key was replaced by auto ids in design 0033 — see § 7.6),
[design 0031](design/0031-community-product-photos-and-notification-bell.md) (`photoSuggestions` and the
Dashboard bell — see § 7.7),
[design 0033](design/0033-user-notifications-for-own-reports-and-photos.md) (reports and photo suggestions
become kept tickets with a status, a response and a per-user notification — see § 7.7),
[design 0011](design/0011-food-measure-grams-or-millilitres.md) (`measure_unit` on `foodItems`,
`favouriteFoods` and `foodConsumed`, and why the numbers are never converted between grams and
millilitres), [design 0019](design/0019-alcoholic-drink-accuracy-hint.md) (`alcohol_by_volume` on
the same three collections), [design 0020](design/0020-search-ranked-by-log-frequency.md)
(`users/{userId}/stats/foodFrequency`, one document of per-food log counts),
[design 0026](design/0026-minimum-supported-version.md) (`config/app`, the one document readable
without signing in — see § 5.1 for the client side),
[design 0034](design/0034-slovak-catalogue-names.md) (the `sk_name` fields on `foodItems` and
`name_language` on `foodItemSubmissions`), [design 0032](design/0032-propagating-catalogue-changes.md)
(the collection-group index overrides in § 1.6), [design 0040](design/0040-favourites-in-one-document-with-recommended-foods.md) (favourites
move from the `favouriteFoods` collection into one `stats/favourites` document, with recommended foods),
[design 0041](design/0041-usage-statistics.md) (the usage statistics in § 1.8).

### 1.1 Layering

```
View → ViewModel → UseCase → FirestoreDataProviderProtocol → Firestore
                          ↘ AuthProviderProtocol (userId)
```

There is no repository or store between the use case and the provider. A use case that touches
Firestore owns the whole operation: it resolves the current `userId`, builds the DTO, calls one
provider method, and maps the result to a domain type. This is why almost every persistence use
case carries the same two dependencies (`dataProvider`, `authProvider`) and the same opening
line, `guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }`.

Three kinds of type take part:

| Type | Lives in | Role |
|---|---|---|
| **DTO** (`…DTO`) | `Core/Networking/FireStone/` | The Firestore wire shape. Owns `CodingKeys`, therefore owns the field names in the database. |
| **Domain** (`…Domain`) | `Core/Models/` | What the app works with. Non-optional, no Firestore or `Codable` coupling. |
| **Use case** | `Core/UseCases/` | The mapping between the two, plus validation. |

DTO → domain conversion lives on the DTO as `asDomain()`; domain → DTO lives in a DTO `init`.
Every DTO follows this, `FoodItemDTO` included — `SearchFoodItemsUseCase`, `CreateFoodItemUseCase`
and `FetchFoodItemByBarcodeUseCase` all go through it rather than each carrying its own copy of
the mapping.

### 1.2 Collection layout

Collection paths are centralised in `Constants.Firestore` and are the only place a path string
is written.

```
foodItems/{barcode}                        shared, global catalogue
users/{userId}                             profile document (displayName, email)
users/{userId}/mealTypes/{uuid}            the user's meal windows
users/{userId}/foodConsumed/{uuid}         logged entries
users/{userId}/myCreatedMeals/{uuid}       user-composed meals
users/{userId}/foodItemPortions/{barcode}  personal gram-shortcut portions
users/{userId}/stats/foodFrequency         one document, per-food log counts (design 0020)
users/{userId}/stats/favourites            one document, favourites and recommended foods (design 0040)
users/{userId}/bodyWeights/{yyyy-MM-dd}    one entry per calendar day, keyed by the day (design 0028)
users/{userId}/settings/app                one document, app-wide user settings (design 0028)
users/{userId}/settings/goals              one document, the daily-goal history (design 0030)
users/{userId}/mergedAnonymousAccounts/{uid}  marker: the anonymous account {uid} was merged into this user (§ 6.2)
foodItemSubmissions/{uuid}                 shared, a user's pending/rejected catalogue submission
foodItemReports/{autoId}                   shared, a ticket: a report that a catalogue entry looks wrong (design 0033)
photoSuggestions/{autoId}                  shared, a ticket: a user's photo suggestion for a catalogue item (design 0033)
config/app                                 shared, minimum supported app version per platform (design 0026)
```

Everything under `users/{userId}` is private to that user. `foodItems` is shared by every user
and every future client. `config/app` is written by hand in the Firebase Console and is readable
without signing in (§ 1.6).

Product photos ([design 0022](design/0022-food-photos.md)) live in Firebase Storage, not in
Firestore; a document only carries the download URL in `photo_url`:

```
submissionPhotos/{uid}/{uuid}.jpg          a user's photo for a pending/rejected submission
catalogPhotos/{itemId}/{uuid}.jpg          the approved photo of a catalogue item
photoSuggestions/{uid}/{itemId}/{suggestionId}.jpg   a user's suggested photo while its ticket is pending (designs 0031, 0033)
```

Folder names are in `Constants.Storage`. Approving a submission copies the photo from
`submissionPhotos` into `catalogPhotos` (a maintainer cannot be given write access to another
user's folder, and the submitter must be free to delete theirs); replacing or deleting a photo
deletes the old object afterwards, best effort.

Document IDs are meaningful, not random:

- `foodItems` and `foodItemPortions` are keyed by the item's **id**, which is also the `id` field
  on `foodItems`; the `entries` of `stats/favourites` and `stats/foodFrequency` are keyed by it too. The id has exactly two valid shapes, enforced identically by
  `validItemId()` in `firestore.rules` and by `FoodItemValidation`: a **barcode** — 8, 12 or 13
  ASCII digits — or, for a food that has none ([design 0013](design/0013-catalogue-item-without-barcode.md)),
  a **UUID in canonical hyphenated form with uppercase hex** (`[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}`).
  The case matters: `UUID.randomUUID().toString()` on the JVM and `UUID().uuidString` on iOS differ
  here, so a client must uppercase its UUID before writing it, or the rules refuse the write with
  no diagnosable reason. The two shapes are told apart by `FoodItemDomain.barcode`, which is `nil`
  for a UUID id.
- `foodConsumed`, `myCreatedMeals`, `mealTypes` and `foodItemSubmissions` are keyed by a
  client-generated `UUID().uuidString` — see [ADR 0021](adr/0021-meal-type-ids-are-uuids.md) for
  `mealTypes`, which used a client-assigned integer until this record.
- `bodyWeights` is keyed by the **day key** `yyyy-MM-dd`, so "one weight per day" holds by
  construction: a second write for a day replaces the first. The key is built from the Gregorian
  calendar in the device's current time zone with a POSIX locale, never from `Calendar.current`'s
  own calendar; `fixtures/body-weight-day-key-cases.json` pins it for both clients. The zero-padded
  format sorts as dates, which the `id <= dayKey` query relies on. See [design 0028](design/0028-body-weight-tracking.md).
- `foodItemReports` and `photoSuggestions` are keyed by a Firestore auto id generated on the client
  before the write (`newDocumentId(in:)`; a photo needs it for its Storage path). Neither the item nor
  the uid is in the id, so a kept ticket never blocks a later one and an anonymised ticket carries no link to
  the account. "One pending ticket per user and item" is enforced by the client, not the rules
  ([design 0033](design/0033-user-notifications-for-own-reports-and-photos.md)); this reverses the
  composed `{barcode}_{userId}` key of design 0012.

The `users/{userId}` profile document is written **only** by `FillEmptyProfileUseCase`, which the
Apple and Google sign-in and link use cases call. An anonymous user therefore has subcollections but
no parent document — which is legal in Firestore, and means the parent document's existence must
never be used as a signal that a user exists.

### 1.3 Encoding conventions

These are the contract a second client has to match exactly.

- **Field names are `snake_case`** in Firestore and `camelCase` in Swift, bridged by explicit
  `CodingKeys`. Fields whose two spellings coincide (`id`, `name`, `weight`, `date`, `fat`,
  `protein`, `salt`, `fiber`, `grams`, `calories`, `carbohydrate`, `ingredients`) are listed on
  the first `case` line unrenamed.
- **Dates are `TimeInterval`** — a `Double` of **seconds** since 1970, not a Firestore
  `Timestamp` and not milliseconds. See
  [ADR 0008](adr/0008-dates-as-epoch-seconds-not-firestore-timestamp.md).
- **`id` is stored both as the document ID and as a field** inside the document, purely because
  `firestore.rules` checks `request.resource.data.id == itemId` on a `foodItems` write — nothing
  queries it by equality any more; single documents are read by key through `loadAsync(id:from:)`
  / `loadFromServerAsync(id:from:)`.
- **Nutrition is denormalised** into every collection that references a food, rather than
  joined from `foodItems` at read time. See
  [ADR 0009](adr/0009-denormalised-nutrition-snapshots.md).
  Names and photos are the exception: a Cloud Function (`backend/functions`) copies `cz_name`, `sk_name` and `eng_name`
  from `foodItems` into the `foodConsumed` and `stats` copies of catalogue and
  external items, and `photo_url` into the `stats` copies only (`foodConsumed` has no photo); `myCreatedMeals` ingredients and `created_meal` entries keep their own names. The function also runs when a catalogue item is
  created, so approving a submission renames the copies a user logged while it was pending. See
  [ADR 0049](adr/0049-catalogue-names-and-photos-propagate-into-users-copies.md) and
  [design 0032](design/0032-propagating-catalogue-changes.md).
- **Three fields are optional on read** — `energy_kj`, `fat_saturated`, `fiber` — because
  catalogue documents predating them exist. `energy_kj` is derived from macros when absent
  ([ADR 0007](adr/0007-derive-missing-energy-kj-from-macros.md)); the other two stay optional
  through `FoodItemDomain`/`FoodNutritionValues` rather than defaulting to `0`, since neither
  can be derived from the other macros.
- **A food carries a `measure`** (`FoodMeasure`: `.grams` or `.millilitres`), wire field
  `measure_unit`, absent on read meaning grams. This is a **label on the numbers, not a
  conversion of them** — a millilitre item's `weight`, portions and `calories_per_hundred_grams`
  are the same numbers they would be for a per-100 ml label, just read as millilitres; no density
  is ever applied. Only amounts of the food itself carry this label — nutrient amounts (fat,
  protein, sugar, salt, fibre) are always grams of nutrient. See
  [design 0011](design/0011-food-measure-grams-or-millilitres.md).
- **A food may carry `alcohol_by_volume`**, a percentage in `(0, 100]`, optional on read and absent
  meaning *not recorded*. Zero is never written — an empty or zero input is stored as absent — and a
  reader treats zero as absent. An item is an alcoholic drink when the value is above 1.2
  (`MacroKit.isAlcoholicDrink`), which shows the accuracy hint. Every path that copies
  `measure_unit` copies this field too. See
  [design 0019](design/0019-alcoholic-drink-accuracy-hint.md).

### 1.4 Per-collection shape

**`foodItems`** (`FoodItemDTO`) — the catalogue. Values are **per 100 g**
(`calories_per_hundred_grams`) except `weight`, which is the package weight the entry was read
from. The new-item and catalogue-editor forms no longer ask for it: a new item stores `100` (as
external products do), and an edit writes back whatever the loaded item had. Also carries an optional `portions` — named gram shortcuts (`FoodPortionDomain`: `name`,
`grams`). [Design 0008](design/0008-food-portions.md) made them write-once, because `foodItems` then
had no `allow update` rule; since [ADR 0027](adr/0027-catalogue-writes-require-a-maintainer-claim.md)
the maintainer's `update` (§ 1.6) rewrites them through the catalogue editor, and
`UpdateFoodItemUseCase` validates them (`invalidPortion`). Absent on every document written before this shipped, decoded as `nil → []`.
Carries `cz_name_lowercase` / `eng_name_lowercase`, derived by `FoodItemDTO` for every writer; they once fed the
prefix-range search in `SearchFoodItemsUseCase` and are still written and required on decode, though no query reads
them any more — and `cz_name_folded` / `eng_name_folded` alongside them, additionally
diacritics-stripped so the search matches a query typed without diacritics (finding
**A2-3**, fixed — a one-off Admin SDK script, `scripts/backfill-name-folding.js`, has since
written both fields onto every pre-existing catalogue document). The `_folded` fields stay optional
on read, since nothing guarantees a document written before they existed, or outside the apps, carries them.
`cz_name`, `eng_name`, `sk_name`, `cz_name_lowercase` and `eng_name_lowercase` are **not** optional: iOS
fails to decode a `FoodItemDTO` missing any of them, so `validFoodItem()` requires all five as
strings (§ 1.6). The Slovak name ([design 0034](design/0034-slovak-catalogue-names.md)) carries
`sk_name_folded` and `sk_name_search_terms` like the other two, but no `_lowercase` field, since no
search reads the `_lowercase` fields any more. The folded and search-term fields are optional on read but required on write
(`validFoodItem()`, [ADR 0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md)),
so every document written from now on is findable by the search's two queries in each language (§ 2.2). Every field's optionality is tabulated in § 1.7.
Alongside them, `cz_name_search_terms` / `eng_name_search_terms` / `sk_name_search_terms` hold every prefix of every word
in the name, folded the same way — see [ADR 0024](adr/0024-token-array-field-for-whole-word-search.md)
and its own backfill script, `scripts/backfill-search-terms.js`. Also optional on read, for the
same reason. Both backfill scripts re-implement TextKit's folding and tokenisation in JS, since
Node cannot call the compiled XCFramework; [ADR 0026](adr/0026-js-backfill-duplicates-textkit-under-a-shared-fixture.md)
accepts that duplication and pins both sides to a shared fixture,
`TextKit/fixtures/text-kit-cases.json`, which the Kotlin tests now read from `jvmTest`
([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)). Also carries optional `measure_unit` (§ 1.3), absent
meaning grams; there is no backfill script for it, since absent already means the correct value.
Also carries optional `alcohol_by_volume` (§ 1.3), absent meaning not recorded, likewise never
backfilled.

**`foodConsumed`** (`FoodConsumedDTO`) — one logged entry. Values are **absolute for the logged
weight**, already scaled, not per 100 g; `calories` is an `Int`. `food_item_id` points back at
the catalogue entry and is required (no optional, no backfill — see `TODO.md`), and
`food_item_kind` says what it points at: `catalogue` (a `foodItems` document), `external` (an
OpenFoodFacts barcode that did not resolve against `foodItems` when it was selected — ADR 0012, ADR 0044) or `created_meal` (a
`myCreatedMeals` UUID). It is required for the same reason `food_item_id` is, and an absent or
unrecognised value fails the whole day's fetch — see
[ADR 0025](adr/0025-food-item-kind-discriminates-entry-origin.md). This DTO's
field names diverge from the rest of the model (`carbohydrate_sugar` vs.
`carbohydrate_pure_sugar`, `fat_unsaturated` vs. `fat_unsaturated_fatty_acids`) — finding
**A1-8**. It also carries `energy_kj`, `fat_saturated` and `fiber`, all optional so that entries
logged before those fields were persisted still decode — they were never backfilled; `energy_kj`
falls back to `MacroKit.energyKJFromMacros` when absent, `fat_saturated` and `fiber` stay `nil`.
Also carries `measure_unit`, absent meaning grams — `FoodConsumedDomain.copy(...)` must pass it
through explicitly (it is a `var` on a memberwise init, not caught by the compiler), since missing
it would relabel an edited millilitre entry as grams. Also carries optional `alcohol_by_volume`
(§ 1.3), because the consumed-entry detail shows the alcoholic-drink hint from this snapshot, not
from the catalogue (ADR 0009).

**`mealTypes`** (`MealTypeDTO`) — `startMinutes` / `endMinutes` are minutes since midnight
(0–1439), stored **unrenamed in camelCase**, unlike every other DTO except `UserProfileDTO`
(`displayName`, `email`), which also has no `CodingKeys` and so is camelCase on the wire. A window may wrap past
midnight (`endMinutes <= startMinutes`; equal values mean a window covering the whole day);
`MealKit` owns that arithmetic. `defaultKey` is optional and written only by
`SetupDefaultMealsUseCase`: one of `breakfast`, `secondBreakfast`, `lunch`, `snack`, `dinner`,
the suffixes of the `defaultMeals_*` strings (§ 3.4).

**`stats/favourites`** (`FavouritesDocumentDTO`) — a single document, so opening the add-food sheet
costs one read whatever the number of favourites ([design 0040](design/0040-favourites-in-one-document-with-recommended-foods.md)). `entries` is
a map keyed by the food's id, each entry a `FavouriteFoodDTO`: a full copy of the `FoodItemDomain` plus
`favourited_at` and `recommended_order`. An entry with `favourited_at` is a favourite, one with
`recommended_order` a recommended food (its position in `RECOMMENDED_FOOD_IDS` in
`backend/functions/favourites.js`), and an entry may have both. The backend creates the document with
the recommendations when an account is created (`seedRecommendedFoods`) and deletes it with the
account (`deleteFavouritesWithAccount`). Add and Remove read the document first and write one entry
by its field path: adding keeps `recommended_order`, removing a recommendation drops only
`favourited_at`. The snapshot carries `portions` — leaving it out would silently drop a favourited item's
canonical portions, inconsistent with every other copied field. The snapshot is refreshed from the catalogue when the
favourite is tapped (`RefreshFavouriteFoodUseCase`, every kind except `created_meal` — an `external` item that has since
entered the catalogue is upgraded to it, [ADR 0044](adr/0044-external-favourites-are-upgraded-when-the-food-enters-the-catalogue.md) — rewritten only if it
differs, `favourited_at` and `recommended_order` kept, any failure falls back to the stored copy). The entry key is the food's own id, and
`food_item_kind` says which of the three things that id is, exactly as on `foodConsumed`
(ADR 0025) — required here too. Also carries `measure_unit`, for the same reason `portions` is
carried: leaving it out would silently relabel a favourited millilitre item as grams. The same goes
for optional `alcohol_by_volume` (§ 1.3), which would otherwise drop the hint, and for optional `photo_url` ([design 0022](design/0022-food-photos.md)), which lets a favourite open with its photo without a catalogue read. `FetchFavouriteFoodsUseCase`
returns the favourites ordered by `favourited_at` descending and the recommendations by
`recommended_order`.

**`stats/foodFrequency`** (`FoodFrequencyDocumentDTO`) — a single document, not a collection, so
one read returns every count. `entries` is a map keyed by the food's id (the same value as
`food_item_id` on `foodConsumed`), each entry holding `count`, `last_logged_at` and an `item`
snapshot (`FoodFrequencyItemDTO`, the favourite entry field set without `favourited_at` and `recommended_order`).
`RecordFoodFrequencyUseCase` writes it after a successful log with `updateData` on `FieldPath`
keys (`FieldValue.increment(1)` for `count`, `item` replaced wholesale) and falls back to
`setData(merge:)` when the document does not exist yet. It never uses `setAsync`, which would
erase every other entry. `FetchFoodFrequencyUseCase` keeps the 300 most recently logged entries and deletes the
rest, because the document limit is 1 MiB. An entry without a decodable `item` is dropped instead
of failing the read. Failures of either use case are logged and never block logging or search.
Not migrated on the anonymous → signed-in merge (`increment` is not idempotent on a resume).

**`myCreatedMeals`** (`MyCreatedMealDTO`) — `ingredients` is an **array of nested maps**
(`MyCreatedMealIngredientDTO`), each a nutrition snapshot plus `grams`. Also carries an optional
`portions`, the same shape as `foodItems`' — but editable here, through the ordinary
`CreateMyCreatedMealUseCase` / `UpdateMyCreatedMealUseCase` path, since a meal has no write-once
constraint to begin with. Fetched ordered by `updated_at` descending, limit 50. Opening an existing
meal in the editor re-reads its ingredients by `food_item_id` (`FetchFoodItemsByIdsUseCase`) and
applies any catalogue change to the draft as an unsaved edit — nothing is written until the user
saves. An ingredient whose id is not in the catalogue keeps its snapshot; one that later appears
there adopts the catalogue values, because the catalogue outranks OpenFoodFacts.
`MyCreatedMealDomain.asFoodItem()` collapses the meal into a synthetic `FoodItemDomain` whose
per-100 g values are the gram-weighted mean of the ingredients
(`MacroKit.weightedMeanPerHundredGrams`), carrying `portions` straight through unchanged, which is
what lets a saved meal appear in search and be logged like any catalogue food.

**`foodItemPortions`** (`FoodItemPersonalPortionsDTO`) — one document per catalogue item a user
has added a personal portion to, keyed by that item's barcode; `id` plus a `portions` array, the
same `FoodPortionDomain` shape again. Private, `.catalogue`-only (OpenFoodFacts items have no
reliable package size to key a shortcut off — [design 0008](design/0008-food-portions.md); the single portion an external item does get comes from `serving_quantity`, see [ADR 0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md)),
fetched and saved whole by `FetchFoodItemPersonalPortionsUseCase` /
`SaveFoodItemPersonalPortionsUseCase` — the caller does the add/remove and writes the full list
back with `setAsync`, there is no partial-update path.

**`foodItemSubmissions`** (`FoodItemSubmissionDTO`) — a user-submitted catalogue entry awaiting
maintainer review, keyed by a client-generated UUID (not the barcode, so two users submitting the
same barcode don't overwrite each other). Carries a top-level `id` that **must equal the document
id** — `firestore.rules` checks `request.resource.data.id == submissionId` on create, so a client
that omits it is denied — and `barcode` (the food's own identity, duplicated at top level for
rules and queries), **optional**: absent for a food without a barcode, whose identity is then the
UUID in `item.id` ([design 0013](design/0013-catalogue-item-without-barcode.md)). Also
`submitted_by`, `status` (`pending` / `rejected`), `submitted_at`, `name_language` (`cs` / `sk` / `en`,
the language the user wrote the name in — [design 0034](design/0034-slovak-catalogue-names.md)),
an optional `reject_reason`, and `item` — a nested `FoodItemDTO` in the exact shape `foodItems`
expects. There is no `approved` status: approving is `ApproveSubmissionUseCase` writing `item` to
`foodItems` under `barcode` and deleting the submission, so the collection only ever holds queue
entries still awaiting a maintainer. See [design 0009](design/0009-catalogue-moderation.md) and
§ 7 for the full flow.

**`bodyWeights`** (`BodyWeightDTO`) — `id` (the day key, equal to the document id) and `weight_kg`,
kilograms stored unrounded whatever unit the user sees. Range 30.0–300.0 kg, and a day from
1 January 2026 (`Constants.BodyWeight.firstDayKey`) up to today, enforced by
`SaveBodyWeightUseCase`, not by the rules. No earlier day is written because the history screen never reads one, so such an entry could be neither seen nor deleted. **`settings/app`** (`AppSettingsDTO`) — `show_body_weight`
(bool, default `true`) and `body_weight_unit` (`"kg"` / `"lb"`, default `"kg"`, an unknown value reads
as `"kg"`). Every field is optional on read and an absent document means the defaults, so a setting
added later never breaks an older client. It lives in its own document, not on `users/{userId}`,
because `FillEmptyProfileUseCase` writes that profile with `setAsync` and would erase it (§ 1.2). It also holds
`show_daily_goal`, `show_goal_percent` and `show_goal_bars` (bools, default `true`) from [design 0030](design/0030-daily-goals.md).
`height_unit` (`"cm"` / `"ft"`) is independent of `body_weight_unit`; when it is absent it follows the weight unit
(`"lb"` reads as `"ft"`, anything else as `"cm"`), so a user who set pounds before the field existed keeps feet and
inches. The weight unit is changed in Settings and on the goals screen, the height unit only there (onboarding included),
through the segmented switches next to the Weight and Height rows; each writes only its own field.

**`settings/goals`** (`DailyGoalsDTO`, [design 0030](design/0030-daily-goals.md)) — one field, `goals`,
an array of entries. An entry is a complete record of a goal as saved: `valid_from` (a day key, the first
day it applies), `kcal_goal` (absent means the goal was **ended** from that day), `macro_mode`
(`"percent"` / `"grams"`) with either `carbs_pct`, `protein_pct`, `fat_pct` or `carbs_g`, `protein_g`,
`fat_g`, and the calculator inputs `sex` (`"male"` / `"female"`), `birth_year`, `height_cm`, `weight_kg`
and `activity_level` (`"sedentary"`, `"light"`, `"moderate"`, `"high"`, `"very_high"`), and `is_muscle_focused`
(bool, the muscle switch, [design 0037](design/0037-default-macro-split-by-weight-and-activity.md)). Every field is
optional on read, an unknown enum value or a wrong-typed field reads as absent and an unreadable entry is skipped; an entry whose `kcal_goal` or `macro_mode` is present but wrong-typed, or whose `macro_mode` is
an unknown value, is unreadable too, because absence would change what it means. The goal valid on a day is the entry with the
latest `valid_from` not after that day (`DailyGoalHistory.goal(onDayKey:)`); an ended entry yields no goal,
so earlier days keep theirs. Saving stamps today as `valid_from`, replaces an entry of the same day and
writes the whole list through `mergeAsync`. The list lives in one document because goals change a few
times a year. It is a separate document from `settings/app` so the anonymous merge (§ 6.2) can apply
"written only if the account has none" to the goals on their own. The weight inside an entry is the
weight the goal was calculated from, a second kind of weight next to `bodyWeights`; saving also writes it
as today's `bodyWeights` entry when it was edited and none exists.

**`foodItemReports`** and **`photoSuggestions`** (design 0033) — a *ticket*: a user's flag that a `.catalogue`
item's data looks wrong (`FoodItemReportDTO`), or a photo suggested for it (`PhotoSuggestionDTO`). A ticket is
kept after the maintainer resolves it. Besides its content (`barcode`, `reason` of 1–500 characters, `reported_at`
/ `item_id`, `photo_url`, `suggested_at`) and the owner (`reported_by` / `suggested_by`) it carries
`status` (`pending` → `accepted` | `rejected`, final), `locale` (`cs` / `en` / `sk`, the app language the
author used), `hidden`, and after resolution `response` (1–1000 UTF-16 units) and `resolved_at`. The author
writes `seen_at` (every time the detail is shown after an event) and sets `hidden: true`. An anonymised ticket
has no owner field and carries `author_deleted: true`. There is no nested item snapshot: the maintainer needs
the item's *current* values. Create and read DTOs are separate types so a create never sends a maintainer or
read-state field. See [design 0033](design/0033-user-notifications-for-own-reports-and-photos.md), § 1.7 and § 7.

### 1.5 The provider

`FirestoreDataProviderProtocol` is a flat list of one method per **query shape**, not a query
builder:

| Method | Firestore call |
|---|---|
| `loadAsync(from:)` | `collection.getDocuments()` — whole collection |
| `loadFromServerAsync(from:)` | same, `source: .server` — bypasses the offline cache |
| `loadAsync(from:where:isGreaterThanOrEqualTo:isLessThan:)` | numeric range, used for date windows |
| `loadAsync(from:where:hasPrefix:limit:)` | range over `[prefix, prefix + )` — prefix search |
| `loadAsync(from:where:arrayContains:limit:)` | `whereField(_:arrayContains:)` — token search over `*_name_search_terms`, see [ADR 0024](adr/0024-token-array-field-for-whole-word-search.md) |
| `loadAsync(from:where:isEqualTo:)` | equality, `limit(1)`, returns `T?` |
| `loadAsync(id:from:)` | `document(id).getDocument()` — one document by key, returns `T?` |
| `loadFromServerAsync(id:from:)` | same, `source: .server` — one document, bypasses the offline cache |
| `loadAsync(from:orderBy:descending:limit:)` | ordered page |
| `loadAsync(from:where:isLessThanOrEqualTo:orderByDescending:limit:)` | `id <= value`, newest first, `limit` — filter and order on the same field, so the automatic index serves it (body weights) |
| `loadAsync(from:where:isGreaterThan:orderByAscending:)` | `id > value`, oldest first, `limit` — the same shape in the other direction (body weights after the selected day) |
| `loadAsync(from:where:isGreaterThanOrEqualTo:isLessThanOrEqualTo:)` | `id >= lower AND id <= upper`, newest first, no limit — one calendar year of body weights for the history screen. Not in the protocol extension's reach: a double that is asked for it throws |
| `saveAsync(_:to:)` | `addDocument` — Firestore-generated ID |
| `setAsync(_:id:in:)` | `document(id).setData` — full overwrite |
| `mergeAsync(_:id:in:)` | `document(id).setData(_, merge: true)` — used only for `settings/app` and `settings/goals`, so a client never erases a field it does not know |
| `updateAsync(_:id:in:)` | `document(id).updateData` — writes only the encoded fields and fails with `.notFound` (`NotFound` on Android) when the document does not exist, so a late write cannot recreate a deleted one. Used by `UpdateFoodConsumedUseCase`, whose partial DTO has no name fields |
| `batchSetAsync(_:in:)` | one `WriteBatch` per `Constants.Firestore.batchWriteLimit` (500) items |
| `deleteAsync(id:from:)` | `document(id).delete()` |
| `loadDocumentIdsAsync(from:)` | every document id of a collection, without decoding the documents — used only by the account-deletion wipe, so a document that no longer matches its DTO cannot block the deletion. Not in the protocol extension's reach: a conformer that does not implement it throws `.unsupported` |
| `loadDocumentIdsAsync(from:where:isEqualTo:)` | the same for an equality query, no `orderBy` — the wipe's `submitted_by` / `reported_by` / `suggested_by` queries, served by Firestore's automatic single-field index |
| `batchDeleteAsync(ids:from:)` | one `WriteBatch` per `Constants.Firestore.batchWriteLimit` (500) ids — used by the account-deletion wipe for every per-user collection and the user's submissions, so a large history is not deleted one round trip per document. Tickets are anonymised, not batch-deleted |
| `newDocumentId(in:)` | a Firestore auto id, generated before the write (design 0033). Android: `newDocumentId(inCollection:)` |
| `loadAsync(from:whereEqualTo:limit:)` | several equality filters and a limit, read from the server — the "pending ticket for this item" check |
| `loadAsync(from:whereEqualTo:isHidden:orderBy:descending:)` | equality filters plus `hidden ==`, ordered — the user's notification list; needs the `hidden` composite indexes |
| `anonymiseAsync(id:ownerField:in:)` | `updateData` that deletes the owner field and sets `author_deleted: true`, the only write the anonymise rule allows |

Consequences worth knowing before adding a method:

- **All reads are one-shot.** Nothing in the app uses `addSnapshotListener`, so no screen
  updates itself when the data changes underneath — the Dashboard's foreground refresh exists
  because of this.
- **Reads default to Firestore's own source resolution**, which serves the offline cache when
  the server is unreachable. `loadFromServerAsync` exists solely so
  `ConfirmMealTypesEmptyUseCase` can tell "this user genuinely has no meal types" from "the
  cache has not been populated yet" before overwriting them with defaults.
- **A single document is read by `loadAsync(id:from:)`**, which resolves its source the same way
  every other read does. `loadFromServerAsync(id:from:)` is the server-only variant, used where a
  stale cache hit would be wrong rather than just late — `CreateFoodItemUseCase`'s duplicate check
  (see § 2.6 below).
- **`setAsync` replaces the document**, it never merges. Every writer must therefore send every
  field it wants to keep.
- **`batchSetAsync` is atomic only within a single 500-item chunk, not across the whole call.**
  Firestore's `WriteBatch` hard-caps at 500 operations, so a call with more items than that
  splits into several sequential `WriteBatch` commits; if one chunk fails, earlier chunks have
  already landed and later ones never run. `MigrateAnonymousDataUseCase` is safe under this because
  every document is written under the id it already has, so re-running the migrate/resume path after
  a partial failure just re-writes the same documents (`bodyWeights` are the exception: only the
  days the account lacks are written — § 6.2 explains how that merge stays safe to re-run).
  `SetupDefaultMealsUseCase` and `UpdateMealTypeTimesUseCase` call `batchSetAsync` with the user's
  `mealTypes`, which today never approaches 500 — if that ever changes, the same partial-write risk
  applies to them without the retry path migration has.
- **Every method logs its request and full response body under `#if DEBUG`**, via the
  file-private `log(_:)` at the bottom of `FirestoreDataProvider.swift`.

### 1.6 Security rules

`backend/firestore.rules`, deployed via `backend/firebase.json`. In full:

- `users/{userId}` and everything beneath it: read and write require
  `request.auth.uid == userId`. Anonymous users are authenticated users, so this covers them.
- `isMaintainer()` — `request.auth != null && request.auth.token.maintainer == true`, a custom
  claim set out-of-band via `scripts/set-maintainer-claim.js` (see `docs/SETUP.md`). Gates every
  catalogue write; the client only reads it to decide whether to render the moderation panel
  (§ 7), never to allow anything by itself.
- `validItemId(id)` — `[0-9]{8}|[0-9]{12}|[0-9]{13}` **or** an uppercase-hex hyphenated UUID
  (§ 1.2). Applied to `foodItems` document ids, to `data.id` inside `validFoodItem`, and to
  `foodItemReports`' `barcode` and `photoSuggestions`' `item_id`.
- `validFoodItem(data)` — the shared per-field validation: `id` through `validItemId`, the eight
  name fields (`cz_name`, `eng_name`, `sk_name`, `cz_name_lowercase`, `eng_name_lowercase`,
  `cz_name_folded`, `eng_name_folded`, `sk_name_folded`) as strings, the three `*_search_terms`
  fields as lists, the
  numeric fields as numbers, and the optional ones only when present
  ([ADR 0028](adr/0028-foodItemSubmissions-update-rule-validates-the-maintainer-branch.md)) —
  called with either `request.resource.data` (a `foodItems` write) or `request.resource.data.item`
  (a `foodItemSubmissions` write), so `create` and `update` on both collections can't drift apart.
  Also checks that `measure_unit`, when present, is `'grams'` or `'millilitres'`
  ([design 0011](design/0011-food-measure-grams-or-millilitres.md)) — covering both collections
  the same way, for the same reason — and that `alcohol_by_volume`, when present, is a number in
  `(0, 100]` ([design 0019](design/0019-alcoholic-drink-accuracy-hint.md)). `FoodItemValidation`
  mirrors that range check on both clients through `fixtures/food-item-validation-cases.json`. The
  `users/**` subtree has no field validation, so the snapshot copies are unchecked.
- `foodItems`: read requires only `request.auth != null`. `create`/`update` require
  `isMaintainer()`, the document id to pass `validItemId`,
  `request.resource.data.id == itemId`, `validFoodItem`, and `completeNames` — all three names
  non-empty ([design 0034](design/0034-slovak-catalogue-names.md)). `delete` is not granted and falls
  through to Firestore's default deny. Client writes were removed by
  [ADR 0027](adr/0027-catalogue-writes-require-a-maintainer-claim.md), which superseded
  [ADR 0011](adr/0011-foodItems-writable-by-any-authenticated-client.md)'s Decision — ADR 0011's
  Context is still the record of *why* client writes existed in the first place.
- `foodItemSubmissions/{submissionId}`: the first collection with two differently-privileged
  readers of the same document — `allow read` is `isMaintainer() || resource.data.submitted_by ==
  request.auth.uid`. `create` requires the author's own uid, `status == 'pending'`,
  `validFoodItem(item)` and `originalNameFilled` — the name in the submission's `name_language`
  non-empty ([design 0034](design/0034-slovak-catalogue-names.md)); both `update` branches keep
  `name_language` unchanged and check `originalNameFilled` again. `update`'s author branch guards a
  specific field value (`status == 'pending'`) rather than ownership alone, since without it an
  author could approve their own submission by editing its status; the maintainer branch is the
  reject path — `isMaintainer()` plus an unchanged `barcode`/`submitted_by`/`submitted_at`, `status ==
  'rejected'`, a non-empty `reject_reason` and `validFoodItem(item)` — narrowed by
  [ADR 0028](adr/0028-foodItemSubmissions-update-rule-validates-the-maintainer-branch.md), with the
  `submitted_at` check from [ADR 0029](adr/0029-submitted-at-guards-foodItemSubmissions-concurrency.md)
  and the `name_language` checks from design 0034, to match
  exactly what `RejectSubmissionUseCase` writes; approving deletes the submission rather than
  updating it, so this branch never needs to allow that. `delete` is `isMaintainer() ||` the
  author, the latter existing for account deletion, not as a product feature. See
  [design 0009](design/0009-catalogue-moderation.md) for the original rule text and the Rules
  Playground cases it calls out, and ADRs 0028 and 0029 and design 0034 for what changed since.
- `foodItemReports/{reportId}` (design 0033, which replaced the fixed-id rules of design 0012): `read` is
  `isMaintainer()` or the owner (`resource.data.get('reported_by', null) == request.auth.uid`); an ownerless
  ticket is readable only by the maintainer. `create` uses `keys().hasOnly` over `barcode`, `reported_by`,
  `reported_at`, `reason`, `status`, `locale`, `hidden`, with `status == 'pending'`, `hidden == false`, a
  `locale` in `cs`/`en`/`sk` and the author's own uid; the id is no longer validated. There are three
  `update` clauses: the **author** may change only `seen_at` (any number of times, a number) and `hidden`
  (only to `true`); the **author** may **anonymise** — touch only the owner field (removed) and
  `author_deleted: true`; the **maintainer** may **resolve** a `pending` ticket once, writing exactly
  `status` (`accepted` | `rejected`), `response` (1–1000), `resolved_at` and `hidden: false`, so a ticket the
  author hid while pending comes back. `delete` is the maintainer, or the owner while the ticket is `pending`
  (*Withdraw*). The old `resource == null` probe branch is gone with the fixed id.
- `photoSuggestions/{suggestionId}`: the same shape with `suggested_by` / `suggested_at` / `item_id`. `create`
  additionally requires `photo_url` of at most 1024 characters matching
  `…photoSuggestions%2F<uid>%2F<item_id>%2F<suggestionId>.jpg`, and a `foodItems` document that exists and has
  no `photo_url`. No rule lets anyone change `photo_url` after create, so the maintainer's review cannot be
  swapped from under them.
- Photos ([design 0022](design/0022-food-photos.md)): `validFoodItem` accepts an optional
  `photo_url` string of at most 1024 characters. A `foodItemSubmissions` `create` and the author's
  `update` additionally require `ownSubmissionPhoto(item)` — `photo_url` must be present and match
  `https://firebasestorage.googleapis.com/v0/b/<bucket>/o/submissionPhotos%2F<own uid>%2F…`, so a
  submission cannot exist without a photo and cannot point at someone else's. A `foodItems` write
  may only carry a `catalogPhotos%2F…` URL. **The regexes are anchored to the URL without an explicit
  port**: the Firebase iOS SDK returns `…googleapis.com:443/…`, which the rule refuses with a bare
  `permission-denied`, so `StorageDataProvider.uploadAsync` strips the port before the URL is stored.
- `backend/storage.rules`, deployed via the same `firebase.json`: `photoSuggestions/{uid}/{itemId}/{fileName}`
  is readable/deletable by its owner or a maintainer, creatable only by the owner for a photo-less existing
  item (a cross-service `firestore.exists()` / `firestore.get()`, which needs the Storage service agent
  granted Firestore read access) under a file name that is a Firestore auto id plus `.jpg`. The old check
  that no suggestion document exists was removed with the fixed id; the client-side pending check replaces
  it. `submissionPhotos/{uid}/{file}` is
  readable and deletable by its owner or a maintainer and creatable only by the owner;
  `catalogPhotos/{itemId}/{file}` is readable by any signed-in user and writable/deletable only by a
  maintainer. Every `create` requires `contentType == 'image/jpeg'` and a size under 1 MB. Covered
  by `firestore-rules-tests` against the Storage emulator.
- `config/{docId}`: `allow read: if true`, `allow write: if false` — the only read in the project
  that does not require `request.auth`. The version gate runs alongside anonymous sign-in, not
  after it, and the document holds nothing private. Writes come only from the Firebase Console and
  the Admin SDK, which bypass rules; the document is edited by hand following the runbook in
  `docs/SETUP.md` (§ Raising the minimum app version). Covered by `firestore-rules-tests`: an
  unauthenticated and a signed-in read succeed, and a write by an anonymous user, an ordinary user
  and a maintainer is denied. See [design 0026](design/0026-minimum-supported-version.md).
- Everything else is denied by Firestore's default.

`backend/firestore.indexes.json`, deployed via the same `firebase.json`, disables single-field
indexing on `foodItems`' `id`, `measure_unit` and numeric fields via `fieldOverrides` — search queries only the
`*_name_folded` and `*_name_search_terms` fields, and lookups by id go through the document id
(`FieldPath.documentID()`), not the `id` field, so those fields would otherwise be indexed in both
directions for no reason. The plain and `*_lowercase` name fields have no override and are still
indexed, although nothing queries them. One override instead replaces the automatic index of
`foodConsumed.food_item_id` with a collection-group index only, which the propagation function's
`collectionGroup` query needs (`backend/functions/propagate.js`, design 0032); the field is not indexed at
collection scope, so a client query on it within one user's collection fails. It also carries composite
indexes for a `where` + `orderBy` on two different fields, which a single-field index cannot serve:
`foodItemSubmissions` (`status` + `submitted_at` for the maintainer's queue, `submitted_by` + `submitted_at` for
the user's list) and, for each ticket collection (design 0033), the owner + created field (the account-deletion
lookup, which no longer sorts but keeps the index), the owner + `hidden` + created field (the user's
notification list) and `status` + created field (the maintainer's queue). Deploy them, and wait until they are
built, before shipping a client that queries them.

### 1.7 Wire schema

Field-by-field, as the iOS DTOs declare them. **Required on read** means the iOS client fails to
decode the whole document when the key is absent — for a list query, the whole list. **Rules**
names what `firestore.rules` enforces on write; where it says *nothing*, a client that omits or
mistypes the field is accepted by the server and then breaks every iOS reader. Types: *number* is a
Firestore double (an integer is still written as a number), *seconds* is `TimeInterval` per
[ADR 0008](adr/0008-dates-as-epoch-seconds-not-firestore-timestamp.md), *string* is UTF-8.

**Nutrition field set** — shared by `foodItems`, the `stats/favourites` entries and each `myCreatedMeals`
ingredient (§ 1.4), and with the two renames noted below by `foodConsumed`:

| Wire name | Type | Required on read | `foodItems` rules |
|---|---|---|---|
| `calories_per_hundred_grams` | number, per 100 g | yes | number |
| `fat` | number (g) | yes | number |
| `fat_unsaturated_fatty_acids` | number (g) | yes | number |
| `carbohydrate` | number (g) | yes | number |
| `carbohydrate_pure_sugar` | number (g) | yes | number |
| `protein` | number (g) | yes | number |
| `salt` | number (g) | yes | number |
| `energy_kj` | number | no — derived from macros when absent (ADR 0007) | number if present |
| `fat_saturated` | number (g) | no — stays `nil` | number if present |
| `fiber` | number (g) | no — stays `nil` | number if present |

`foodConsumed` uses `carbohydrate_sugar` and `fat_unsaturated` for the second and third rows
(finding **A1-8**), and holds absolute values for the logged weight rather than per-100 g ones.

| Collection (DTO) | Wire name | Type | Required on read | Rules |
|---|---|---|---|---|
| **`foodItems`** (`FoodItemDTO`) — also the nested `item` of a submission | `id` | string | yes | `validItemId`, and equal to the document id on `foodItems` |
| | `cz_name`, `eng_name`, `sk_name` | string | yes | string; all three non-empty on a `foodItems` write (`completeNames`) |
| | `cz_name_lowercase`, `eng_name_lowercase` | string, `lowercased()` of the name; `""` when the name is empty | yes | string |
| | `cz_name_folded`, `eng_name_folded`, `sk_name_folded` | string, lowercased then diacritics-folded | no | string |
| | `cz_name_search_terms`, `eng_name_search_terms`, `sk_name_search_terms` | array of string | no | list |
| | `weight` | number, package weight | yes | number |
| | `date` | number, seconds | yes | number |
| | `portions` | array of `{name: string, grams: number}` | no — absent means `[]` | none |
| | `measure_unit` | `"grams"` or `"millilitres"` | no — absent means grams | that enum if present |
| | `alcohol_by_volume` | number, % in `(0, 100]`; zero is never written | no — absent means not recorded | number in `(0, 100]` if present |
| | `photo_url` | string, Storage download URL without an explicit port (§ 1.6) | no — absent means no photo (`foodItems`, OFF-sourced items); required on a `foodItemSubmissions` item | string ≤ 1024 chars if present; prefix-checked per collection |
| | *nutrition field set* | | | as above |
| **`stats/favourites`** `entries.<id>` (`FavouriteFoodDTO`) | `id`, `cz_name`, `eng_name`, `sk_name`, `weight`, `date`, `photo_url`, `portions`, `measure_unit`, `alcohol_by_volume`, *nutrition field set* | as `foodItems` | as `foodItems` | user-scoped only (§ 1.6) |
| | `food_item_kind` | `catalogue` \| `external` \| `created_meal` | yes | none |
| | `favourited_at` | number, seconds | no — absent means a recommendation only | none |
| | `recommended_order` | number, position in the backend list | no — absent means not recommended | none |
| **`foodConsumed`** (`FoodConsumedDTO`) | `id` | string, UUID | yes | user-scoped only |
| | `food_item_id` | string | yes | |
| | `food_item_kind` | `catalogue` \| `external` \| `created_meal` | yes — an unknown value fails the whole day's fetch (ADR 0025) | |
| | `cz_name`, `eng_name`, `sk_name` | string | yes | |
| | `weight`, `date` (seconds), `protein`, `carbohydrate`, `carbohydrate_sugar`, `fat`, `fat_unsaturated`, `salt` | number | yes | |
| | `calories` | **integer** | yes | |
| | `calories_per_hundred_grams` | number | no — derived from `calories / weight * 100` | |
| | `energy_kj`, `fat_saturated`, `fiber` | number | no | |
| | `meal_type_id` | string | no — absent means "resolve by time of day" (ADR 0022) | |
| | `measure_unit` | as above | no | |
| | `alcohol_by_volume` | as above | no | |
| **`myCreatedMeals`** (`MyCreatedMealDTO`) | `id`, `name` | string | yes | user-scoped only |
| | `ingredients` | array of ingredient map | yes | |
| | `created_at`, `updated_at` | number, seconds | yes | |
| | `portions` | as `foodItems` | no | |
| ingredient map (`MyCreatedMealIngredientDTO`) | `food_item_id`, `cz_name`, `eng_name`, `sk_name` | string | yes | |
| | `grams` | number | yes | |
| | *nutrition field set* | | | |
| **`mealTypes`** (`MealTypeDTO`) | `id`, `name` | string | yes | user-scoped only |
| | `startMinutes`, `endMinutes` | **integer**, minutes since midnight, **camelCase** | yes | |
| | `defaultKey` | string, one of the five default meal keys, **camelCase** | no | absent on user-created meal types |
| **`foodItemPortions`** (`FoodItemPersonalPortionsDTO`) | `id` | string, the barcode | yes | user-scoped only |
| | `portions` | array of `{name, grams}` | yes | |
| **`mergedAnonymousAccounts`** (`MergedAnonymousAccountDTO`) | `id` | string, the uid of the merged anonymous account | yes | user-scoped only, equal to the document id |
| **`users/{userId}`** (`UserProfileDTO`) | `displayName`, `email` | string, **camelCase** | no | user-scoped only |
| **`foodItemSubmissions`** (`FoodItemSubmissionDTO`) | `id` | string | yes | equal to the document id |
| | `barcode` | string | no — absent for a UUID-identified food | unchanged on update, not validated on create |
| | `submitted_by` | string, the author's uid | yes | equal to `request.auth.uid` on create |
| | `status` | `pending` \| `rejected` | yes | `pending` on create; `rejected` on maintainer update |
| | `submitted_at` | number, seconds | yes | unchanged on maintainer update |
| | `reject_reason` | string | no — written by `RejectSubmissionUseCase` (trimmed) | non-empty on maintainer update |
| | `name_language` | `cs` \| `sk` \| `en`, the language the author typed the name in | yes | unchanged on update; the matching name non-empty (`originalNameFilled`) |
| | `item` | a `foodItems` document | yes | `validFoodItem` |
| **`foodItemReports`** (`FoodItemReportDTO`, `FoodItemReportCreateDTO`) | `barcode` | string | yes | `validItemId` |
| | `reported_by` | string, the reporter's uid | yes on create; removed on anonymisation | equal to `request.auth.uid` on create |
| | `reason` | string | yes | 1–500 characters |
| | `reported_at` | number, seconds | yes | number |
| | `status` | `pending` \| `accepted` \| `rejected` | yes | `pending` on create; `accepted` / `rejected` on maintainer resolve, once |
| | `locale` | `cs` \| `en` \| `sk` | yes on create; absent reads as `en` | the app language of the author; selects the language of the pre-filled response |
| | `hidden` | bool | yes on create | `false` on create; the author sets `true`; the maintainer's resolve writes `false` |
| | `response` | string | no — set on resolve | 1–1000 UTF-16 units, maintainer only |
| | `resolved_at` | number, seconds | no — set on resolve | maintainer only |
| | `seen_at` | number, seconds | no — absent means unread | the author, repeatedly; never sent on create |
| | `author_deleted` | bool, `true` | no — set on anonymisation | with the owner field removed, nothing else in the same write |
| **`photoSuggestions`** (`PhotoSuggestionDTO`, `PhotoSuggestionCreateDTO`) | `item_id` | string | yes | `validItemId` |
| | `suggested_by` | string, the author's uid | yes on create; removed on anonymisation | equal to `request.auth.uid` on create |
| | `photo_url` | string, download URL | yes | ≤ 1024 characters, must contain `…%2F<uid>%2F<item_id>%2F<suggestionId>.jpg`; never changes |
| | `suggested_at` | number, seconds | yes | number |
| | `status`, `locale`, `hidden`, `response`, `resolved_at`, `seen_at`, `author_deleted` | | | as on `foodItemReports` |
| **`config/app`** (`AppConfigDTO`) | `min_version_ios` | string, e.g. `1.0.1` | no — absent means no minimum | writes denied; edited in the console |
| | `min_version_android` | string, e.g. `1.0.1` | no — absent means no minimum | writes denied; edited in the console |

Written by: `foodItems` — `CreateFoodItemUseCase` (only via `ApproveSubmissionUseCase`) and
`UpdateFoodItemUseCase`; `stats/favourites` — `AddFavouriteFoodUseCase`, `RemoveFavouriteFoodUseCase`,
`RefreshFavouriteFoodUseCase`, the `seedRecommendedFoods` and `propagateCatalogueChanges` functions;
`foodConsumed` — `SaveFoodConsumedUseCase`, `UpdateFoodConsumedUseCase`, `AssignFoodMealTypeUseCase`,
`CopyFoodsConsumedUseCase`; `myCreatedMeals` —
`CreateMyCreatedMealUseCase`, `UpdateMyCreatedMealUseCase`; `mealTypes` — `SetupDefaultMealsUseCase`,
`CreateMealTypeUseCase`, `UpdateMealTypeTimesUseCase`; `foodItemPortions` —
`SaveFoodItemPersonalPortionsUseCase`; `users/{userId}` — `FillEmptyProfileUseCase` (called by both
sign-in and both link use cases); `mergedAnonymousAccounts` — `MigrateAnonymousDataUseCase`, which also copies the user-scoped documents into the account (§ 6.2); `foodItemSubmissions` — `SubmitFoodItemUseCase` (create),
`UpdateMySubmissionUseCase` (author update), `RejectSubmissionUseCase` (maintainer update); `foodItemReports` — `SubmitFoodItemReportUseCase` (create), `ResolveFoodItemReportUseCase` (maintainer resolve); `photoSuggestions` — `SubmitPhotoSuggestionUseCase` (create), `ApprovePhotoSuggestionUseCase` and `RejectPhotoSuggestionUseCase` (maintainer resolve); both — `MarkUserNotificationSeenUseCase`, `HideUserNotificationUseCase`, `WithdrawUserNotificationUseCase` (author) and `DeleteAccountUseCase` (anonymise);
`config/app` — nobody in the app, only the Firebase Console.

`AppConfigDTO` is the one DTO that decodes leniently: a field whose type is not a string (a number
typed into the console by mistake) decodes as absent instead of throwing, on both platforms. The
version gate fails open by design, and a thrown decode error would be treated as a failed read that
leaves a blocked client blocked. A fixed type error in the console therefore switches the gate off
on the next launch or foreground. The DTO's tests pin this.

`FoodPortionDTO` (`name`, `grams`, both required) has no `CodingKeys`; its two names coincide with
their wire spelling. Wherever a *required on read* field has *none* in the Rules column, a client
that omits it is accepted by the server and then breaks every iOS reader of that document — the
gap the four name fields in `validFoodItem` used to leave open on `foodItems` and on a submission's
`item`.

### 1.8 Usage statistics

**Scope:** `Backend`.

The apps send no analytics. `scripts/usage-stats.js`, run by hand (`docs/SETUP.md` § Usage statistics), reads
Authentication and the per-user collections and prints counts only: the funnel, retention and feature usage. It writes
nothing. The definitions are pure functions in `scripts/lib/usage-stats.js`, which also lists every field it may read
(`COLLECTION_FIELDS`). It never reads `bodyWeights` or the content of a `stats` document. Reading another field needs a
check against the privacy policy first. On production it refuses to run before `ALLOWED_FROM`, which must equal the
effective date in `backend/hosting/privacy.html`.

---

## 2. Food search and catalogue

**Scope:** `Backend` for the folded and search-term index fields and their rules; `Cross-platform` for the search and
fallback behaviour; `iOS` for the scanner.

**Read first:** [design 0020](design/0020-search-ranked-by-log-frequency.md) (ranking by how often
the user logs each food), [design 0003](design/0003-favourite-foods.md) (favourites hoisted into the result
list, and why an OpenFoodFacts item outside the catalogue is accepted),
[design 0040](design/0040-favourites-in-one-document-with-recommended-foods.md) (the *Recommended* section below *Favourites*),
[design 0006](design/0006-own-daily-meals.md) (a created meal appearing in the same search),
[design 0009](design/0009-catalogue-moderation.md) (the author's own pending/rejected submissions
as a fourth such list — see § 7),
[design 0029](design/0029-catalogue-contribution-hint.md) (the dismissible card inviting users to
add a food they did not find),
[ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md) (which rules live
in KMP and which are pinned by `fixtures/` — query derivation, the OpenFoodFacts mapping and food
validation are here),
[ADR 0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md) (the one portion and the measure an OpenFoodFacts item gets from
`serving_quantity`), [ADR 0024](adr/0024-token-array-field-for-whole-word-search.md),
[ADR 0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md),
[ADR 0042](adr/0042-search-matches-the-displayed-name-only.md) and
[ADR 0046](adr/0046-search-words-are-trimmed-of-edge-punctuation.md) (the search fields and how a query matches them, § 2.2),
[ADR 0054](adr/0054-search-requires-every-typed-word-and-ranks-by-name-match.md) (every typed word must match, and how results are ranked, § 2.2),
[ADR 0013](adr/0013-prefix-search-over-lowercased-name-fields.md) (the prefix-range mechanics and their limits, § 2.2),
[design 0034](design/0034-slovak-catalogue-names.md) (the Slovak name and search by device language, §§ 2.2 and 2.6).

### 2.1 The four ways a food is found

Everything in this area answers one question — *which `FoodItemDomain` is the user about to
log?* — through four paths, all converging on `AddFoodSheetViewModel.onSelectFoodItem`:

| Path | Use case | Source |
|---|---|---|
| Typed search, local | `SearchFoodItemsUseCase` | `foodItems` prefix query |
| Typed search, fallback | `SearchFoodExternallyUseCase` | OpenFoodFacts `/cgi/search.pl` |
| Barcode, local | `FetchFoodItemByBarcodeUseCase` | `foodItems` document read by id |
| Barcode, fallback | `FetchFoodByBarcodeExternallyUseCase` | OpenFoodFacts `/api/v2/product/{code}` |

Both fallbacks are strictly *second*: the external call only happens after the local one comes
up empty. Neither writes what it found back into the catalogue — see
[ADR 0012](adr/0012-external-food-is-surfaced-never-imported.md).

A fifth path exists that is not a search at all: the *add a new food* form, reached through the *New
item* segment of the sheet's mode picker. It writes a `foodItemSubmissions` entry
(`SubmitFoodItemUseCase`); `foodItems` itself is written only on a maintainer's approval or edit
(§ 2.6, § 7). Its `scannedCode` field is typed by hand or filled by a scan — the rescan button's
barcode overlay, or the barcode the nutrition-label camera sees (§ 2.5).

[Design 0029](design/0029-catalogue-contribution-hint.md) adds a second way into that
form: with an empty search field, a card between the search field and *Favourites* invites the
user to add a food they did not find, and tapping it switches to the *New item* segment. Its
*Hide* button hides it for a growing time (3, 5, 8, 13, 21, then 30 days), stored per device (`HintVisibilityStore`, the sign-in
spotlight's pattern), never in Firestore.

### 2.2 Local search

`SearchFoodItemsUseCase` is a diacritics-and-case-folded prefix range over the folded name field of
the device language (`cz_name_folded`, `sk_name_folded`, or `eng_name_folded` for every other
language), plus one `array-contains` query on the same language's `*_search_terms` field, described
below — two concurrent queries, de-duplicated by id **first occurrence wins**, prefix
results before token results ([design 0034](design/0034-slovak-catalogue-names.md)). The prefix query returns ten
results; the token query ten for a one-word query and fifty for a longer one. Every catalogue item
carries all three names, so the other languages' fields are never needed. The
concatenation is the order the user sees inside the two groups below — the prefix results arrive
alphabetically by the matched field, the token results in document-id order, and nothing sorts either —
so a client that merges in another order shows a different list. The folded field is what lets "rohlik" find
"Rohlík". The merged result is then cut down to the items whose displayed name
(`displayName`, § 5.3) matches the query
([ADR 0042](adr/0042-search-matches-the-displayed-name-only.md)), and the names that start with the
whole query are put first, all others after them
([ADR 0054](adr/0054-search-requires-every-typed-word-and-ranks-by-name-match.md)). The `*_lowercase` fields are still written and required, but no query reads them any
more ([ADR 0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md)).
The diacritic fold itself
(`foldDiacritics`, a Czech accent-to-base character map) lives in KMP `TextKit`, bridged into
Swift as `String.foldingDiacritics()`, so a second client shares the exact folding rather than
re-deriving it. The mechanics and the limits are recorded in
[ADR 0013](adr/0013-prefix-search-over-lowercased-name-fields.md). The fold map covers the
15 Czech diacritic pairs and the Slovak-specific characters absent from Czech (`ä ô ĺ ľ ŕ`), so a
Slovak name folds the same way a Czech one does
([design 0034](design/0034-slovak-catalogue-names.md)).

One of the two concurrent queries matches by **any word**, not only the first: `array-contains` over
the device language's `cz_name_search_terms` / `sk_name_search_terms` / `eng_name_search_terms`, each
holding every prefix of every word in the name (folded the same way). Only the **longest word** of the
folded query (the first one on a tie) is sent to it (`"polotučné ml"` queries `polotucne`), while the prefix
query gets the whole query. The other words are checked on the client against the displayed name.
That derivation — lowercased query, folded query, its non-empty words (the whole folded query when
there is none) and the lookup word — is `TextKit.searchQuery`, shared with a second client
([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)). This
is what lets "mlék" find "Polotučné mléko" — finding **A2-4**, fixed. The tokenisation (`searchTerms`) lives in KMP `TextKit` alongside `foldDiacritics`, for the
same cross-client reason. See
[ADR 0024](adr/0024-token-array-field-for-whole-word-search.md) for the field shape, the backfill
script, and what this still doesn't do — it is a prefix match per word, not a substring match, and
it adds no ranking of its own. Ranking by log frequency is layered on top of it
([design 0020](design/0020-search-ranked-by-log-frequency.md), below), which closed finding **A2-12**.

Moderation's similar-items lookup (§ 7.3) calls the same use case with `FoodSearchMode.similarName`
(`TextKit.similarNameQuery`), which keeps only the **last** word of the name: it searches by a complete
submitted name to reveal duplicates, so requiring every word would hide them — *Olma jogurt bílý* must
still reveal *Bílý jogurt*.

Ranking happens **above** the use case, in `AddFoodSheetViewModel.displayedResults`, which is a
pure computed property over already-loaded lists:

1. matching **favourites** (`favouriteFoods`, on the displayed name; recommendations are never matched),
2. matching **my created meals** (`asFoodItem()`, on the meal name) not already listed as a
   favourite,
3. matching **own catalogue submissions** ([design 0009](design/0009-catalogue-moderation.md)) not
   already listed as a favourite or meal,
4. the local search results, minus anything already listed,
5. **frequency candidates** — entries of `foodFrequency` whose snapshot matches the query, which
   stand in for catalogue results the per-query limits cut off. Created-meal snapshots are
   excluded, because the live meal already comes from `myCreatedMeals`.

Favourites are ranked before the rest and sorted by log count. Lists 2–5 are merged, deduplicated by id and
stably sorted by `count` descending, then by the more recent `last_logged_at`; foods never logged
keep the order above beneath every counted food ([design 0020](design/0020-search-ranked-by-log-frequency.md)).
The counts are read once in `onAppear` (`FetchFoodFrequencyUseCase`), so ranking costs one read per
sheet opening. Last, the ranked list is split the same way as in the use case: names that start with the
whole query come first, all others after them, so favourites are first **inside each of the two groups**
and a favourite that only contains the word is listed below a food whose name starts with it
([ADR 0054](adr/0054-search-requires-every-typed-word-and-ranks-by-name-match.md)). Tapping a catalogue or `external` candidate goes through `onSelectResult`, which refreshes the
stored snapshot with `RefreshFavouriteFoodUseCase` before the quantity screen opens.

A created-meal row carries a trailing chevron and a swipe-to-delete with confirmation. Editing happens on the meal's quantity screen instead (§ 4.2): a pencil in the leading toolbar pushes `MyCreatedMealEditorView`, and a *Delete meal* button closes the list. Those two places are the only ones where created meals are edited or deleted ([design 0006](design/0006-own-daily-meals.md), *Update — 2026-09-19*).

That matching uses the catalogue's own rule, `TextKit.matchesSearchQuery`: the folded name starts
with the folded query, or every word of the query is a prefix of its own word of the name (one name word never serves two
typed words), in any order. So "rohlik" finds
a favourited *Rohlík* and "mlék" finds a favourited *Polotučné mléko*, exactly as the server
queries do. Favourites, submissions and frequency candidates match the displayed name, and created meals the meal name; a food is not found by its name in the other language ([ADR 0042](adr/0042-search-matches-the-displayed-name-only.md)).
The local matching is not gated by query length, so a single letter still lists matching
favourites, meals and submissions
([ADR 0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md)).
`displayedResults` feeds § 2.3's external-fallback gate, so both clients fold consistently and
trigger the OpenFoodFacts search in the same cases.

Favourites, meals and submissions are loaded once in `onAppear`, not per keystroke, so this
re-ranking costs nothing. With an empty query, `displayedResults` returns `localFoodItems`, which
is empty — the Favourites and My submissions sections in the view render from `favouriteFoods` /
`mySubmissions` directly. Below *Favourites*, a *Recommended* section (no heart) lists
`visibleRecommendedFoods`: the recommendations not already favourited, only while there are fewer than
`Constants.Favourites.recommendedFoodsThreshold` (5) favourites. Tapping one refreshes its snapshot
like a favourite; hearting it moves it to *Favourites*, and removing the heart puts it back. A submission row carries a *pending* or *rejected* marker
(`FoodItemRow.submissionStatus`); tapping a rejected one reopens the new-food form pre-filled from
it instead of pushing to the quantity screen (§ 7).

### 2.3 Search orchestration

`onSearchTextChanged` is driven by `.task(id: viewModel.searchText)`, so SwiftUI cancels and
restarts it on every keystroke, and again when the search screen reappears after a pushed detail.
The view model remembers the last query that finished (`lastSearchedQuery`) and returns at once for the
same text, so the results survive the push; a cancellation never clears them. The external lookup shows
its loader as an overlay below the search field, not as a row, and the results section appears only when it has rows.
The loader and the empty state share one position on both clients: centred at 48 % of the screen height, but never
above the search field (plus 16) and never lower than the keyboard allows, so a small screen with the keyboard open
centres it at 60 % of the free space under the field instead.
When a query finishes with no local and no external rows, an empty state replaces the list
(`hasNoSearchResults`). The view model records the query whose external lookup completed in
`finishedSearchQuery`, so the verdict is never shown for text that is still being typed; a new query or cleared
text resets it, and a repeat run for the same text keeps it. Queries shorter than 3 characters skip the external
lookup but still set it once the local search has finished, and the empty state then reads *Be more specific*
(`isSearchQueryTooShort`) instead of *Not in the catalogue*. A search that throws, local or external, is only
logged and records its query in `failedSearchQuery`; the empty state then reads *Search failed*
(`hasSearchFailed`), never *Not in the catalogue*, because the lookup did not complete. Debouncing is a `Task.sleep(for: .milliseconds(300))` at the
top: a cancelled sleep throws, and the `catch` returns, which is what makes the debounce work.

`SearchFoodItemsUseCase` itself returns `[]` without querying Firestore when the trimmed query is
shorter than 2 characters (`Constants.Search.minimumQueryLength`), so the most expensive search of a
typing session, the one-letter prefix, is never sent
([ADR 0040](adr/0040-search-is-diacritic-insensitive-everywhere-and-drops-the-lowercase-queries.md)).

The external fallback is then gated twice:

```swift
guard displayedResults.isEmpty && searchText.count >= 3 else { … }
```

`displayedResults`, not `localFoodItems` — so one matching favourite or one matching saved meal
suppresses the external search entirely. This reads like a bug until you check
[design 0003](design/0003-favourite-foods.md) §*Favourites first in the search results* and
[design 0006](design/0006-own-daily-meals.md) §*Search integration*, which both document this as
deliberate — a local favourite or meal match is treated as sufficient, so the network fallback is
skipped. [ADR 0012](adr/0012-external-food-is-surfaced-never-imported.md)'s "local search found
nothing" phrasing is a loose paraphrase of this, not a separate decision;
[ADR 0023](adr/0023-external-search-gate-includes-favourites-and-meals.md) corrects that phrasing
for a reader who hits the same "looks like a bug" reaction. A failed external search is still
swallowed into an empty list — interrupting a live search with an alert on every network hiccup
would be worse than showing nothing — but the failure is no longer silent: it is logged through
`Log.warning`, and since § 2.4's fix the thrown error distinguishes a genuine "no such product"
from a service failure rather than conflating the two (finding **A2-5**, fixed — see § 2.4).
`MyCreatedMealEditorViewModel`'s equivalent search path was the same call site copied into a
second feature and got the same logging fix.

### 2.4 OpenFoodFacts integration

One DTO file, `OpenFoodFactsProductDTO.swift`, covering three response shapes: the search
envelope (`products`), the barcode envelope (`status` + optional `product`), and the product
itself with its `nutriments`. The wire contract, which a second client must match to find the
same products and receive the same fields:

- **Host** `world.openfoodfacts.org` (`Constants.OpenFoodFacts.host`), HTTPS.
- **Search:** `GET /cgi/search.pl?search_terms=<query>&json=1&page_size=20&fields=<fields>`. The
  query is the raw search text; no `page` parameter, so only the first 20 hits are ever seen.
- **Barcode:** `GET /api/v2/product/<barcode>?fields=<fields>`, the barcode percent-encoded as a
  path segment; an empty barcode returns "not found" without a request. The response is used only
  when `status == 1` **and** `product` is present — any other `status` is "not found", not an error.
  A well-formed barcode OpenFoodFacts does not know is answered with **HTTP 404** and the body
  `{"status":0,"status_verbose":"product not found"}`, not with 200; a 404 whose body decodes with
  `status == 0` is "not found" too. Any other non-2xx is `.serverError`, below.
- **`fields`**, identical on both calls: `code,product_name,product_name_sk,product_name_cs,product_name_en,nutriments,image_front_url,serving_quantity,serving_quantity_unit`.
  Anything outside that list is never requested, so a field a mapping starts to need must be added
  here on both calls.
- **Headers:** `User-Agent` only (below); no API key.

Both requests send that `fields=` parameter so the API returns only what is mapped.

`URLSession` is used **directly**, not through `FirestoreDataProviderProtocol` — the protocol is
Firestore-shaped and does not apply. Both use cases take a `session: URLSession` in their `init`,
defaulting to `.shared` so every existing call site is unaffected; the parameter exists purely so
`SearchFoodExternallyUseCaseTests` / `FetchFoodByBarcodeExternallyUseCaseTests` can inject a
session configured with `URLProtocolStub` and assert against a real request/response round trip.
The consequence recorded in a comment in `FetchFoodByBarcodeExternallyUseCase` still holds one
level up: `SearchFoodExternallyUseCaseFake` / `FetchFoodByBarcodeExternallyUseCaseFake`, used by
every *other* feature's tests, can only stub a return value and cannot assert which URL was
called — only the two use cases' own tests exercise the network layer for real.

Each request carries a `User-Agent` (`Constants.OpenFoodFacts.userAgent`, `Kalorie-iOS/<app
version>`) and a `Constants.OpenFoodFacts.requestTimeout` of 10 s rather than the default
60 — OpenFoodFacts' terms require an identifying client and rate-limit anonymous ones harder, and
a hanging request must not block the search spinner for a minute. The HTTP status is checked
before decoding: a non-2xx response (bar the 404 "product not found" above) throws `.serverError(statusCode:)` instead of falling into
`JSONDecoder` and surfacing as a generic decode failure indistinguishable from "no such product"
— finding **A2-5**, fixed. A 429 or 5xx is now retried, through the shared
`OpenFoodFactsTransientRequest.data(for:session:retryDelay:)`, up to
`Constants.OpenFoodFacts.maxAttempts` (3) with a linear backoff (`retryDelay * attempt`,
`Constants.OpenFoodFacts.retryDelay` = 500 ms) before the caller gives up — gated on the status
code of a response that was actually received, so it only ever retries the two codes that are
plausibly transient. A thrown `URLError` is retried too, but only `.timedOut` and
`.networkConnectionLost` — the two that stand a real chance of succeeding a moment later; any
other `URLError` (`.notConnectedToInternet` included) is rethrown on the first attempt, since
retrying it would not plausibly change the outcome — finding **A2-5**, fixed. Both use cases take
a `retryDelay` in their `init` alongside `session`, for the same reason: `URLProtocolStub`'s tests
inject `.zero` so a retry-exhaustion test doesn't pay the real backoff.

Mapping OpenFoodFacts → `FoodItemDomain` has a fixed shape:

- **Reject** anything without `nutriments`, without a positive `energy-kcal_100g`, or without
  any usable name. A partial item would render as 0 kcal, which is worse than "not found"; the
  caller treats `nil` as *product not found*.
- **Name preference** is the first non-empty of `product_name_cs` → `product_name_en` →
  `product_name` for the Czech name, and of `product_name_en` → `product_name` → the same raw name
  for the English one. The Slovak name is `product_name_sk`, falling back to that raw Czech name. A
  name that is empty or whitespace only is skipped; a non-empty name is used as received, untrimmed.
  All three run through `TextKit`'s `decodingHTMLEntities()`, because OpenFoodFacts names contain
  raw entities.
- **Every other nutrient defaults to `0`** when absent, and unsaturated fat is *derived* as
  `max(0, fat - saturatedFat)` — OpenFoodFacts does not publish it.
- `weight` is always `100`, because an external product carries no package weight.
- `portions` holds at most one `1 porce` entry, taken from `serving_quantity` (a JSON number, or a
  string of digits with an optional `.` fraction; anything else counts as missing), rounded to one
  decimal. The parse lives in TextKit `servingQuantity`. It is dropped when the value is missing, below `1`, above `5000`, exactly `100`, or when
  `serving_quantity_unit` is not `g` or `ml` ([ADR 0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md)).
- `measure` is millilitres when `serving_quantity_unit` is `ml` and `serving_quantity` is valid
  (`1` to `5000` after rounding, `100` included), grams otherwise
  ([ADR 0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md)).
- `energy_100g` (kJ) falls back to `MacroKit.energyKJFromMacros`, per
  [ADR 0007](adr/0007-derive-missing-energy-kj-from-macros.md).

This mapping lives in `OpenFoodFactsProductDTO.asDomain()`, following the same convention every
other DTO uses, and both external use cases call it rather than each carrying their own copy.
`fixtures/open-food-facts-mapping-cases.json` pins it: a raw `product` object in, the mapped fields
(or `null`) out, read by `OpenFoodFactsProductDTOTests` and, once ported, by the Android client
([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)).

### 2.5 Barcode scanning

`DataScannerRepresentable` wraps VisionKit's `DataScannerViewController`, configured for
barcodes only, one item at a time, accurate quality. The sheet presents the scanner as a
`fullScreenCover` whenever `isScannerVisible`; the cover itself checks nothing. Both
permission-denied paths are therefore guarded explicitly: the scan button in `addFoodItem` checks
`isSupported && isAvailable` before ever calling `onScannerButtonTapped()`, showing
`cameraPermissionAlert` instead when it is not — so `isScannerVisible` never becomes `true` while
access is denied. If access is revoked *while* the scanner is already visible (the app is
backgrounded, the user disables the camera permission, then returns), `AddFoodSheetView`'s
`scenePhase` handler calls `AddFoodSheetViewModel.onScenePhaseActive(isCameraAvailable:)` on the
transition back to `.active`, which closes the scanner and shows the same alert instead of leaving a
blank scanner.

The delivery path is deliberately indirect: the coordinator writes into a `@Binding` bound to
`viewModel.lastScannedBarcode`, and the view's `.task(id:)` on that property calls
`onBarcodeScanned()`. The view model then clears the property, so the same code can be
delivered again later. The coordinator keeps its own `lastDeliveredCode` to suppress the
repeated callbacks VisionKit fires while a barcode stays in frame. It is reset when a lookup ends
(`isSearching` `true → false`, tracked by the coordinator's `wasSearching`; on Android a
`LaunchedEffect(isSearching)` in `DataScannerView`). Most lookups close the scanner (below), so the
next scan starts with a fresh coordinator anyway; the reset is for the one path that leaves it open.

Scanning is stopped while a lookup is in flight (`isSearching` → `stopScanning()`), and a
`LoaderIndicator` over `.ultraThinMaterial` covers the camera preview.

Every lookup outcome other than a cancelled one closes the scanner, on both platforms, in
`AddFoodSheetViewModel` and `MyCreatedMealEditorViewModel`: a hit closes it and opens the item, and
a code that resolves to nothing (neither in `foodItems` nor at OpenFoodFacts) or a failed lookup
(network or server error, after the retries of § 2.4) closes it *before* raising the "not found" /
"load failed" alert. The scanner used to stay open in the last two cases and reset `lastDeliveredCode`
when the lookup ended, so while the same barcode stayed in frame it was delivered again, the
Firestore and OpenFoodFacts lookups repeated (up to 3 OpenFoodFacts attempts each) and the alert
returned after every dismissal — and on iOS the alert was raised under the `fullScreenCover` that
hosts the scanner. One scan is now one lookup; scanning the same code again means reopening the
scanner. A cancelled lookup is the exception: it returns without touching `isScannerVisible`, so the
scanner stays open while `isSearching` drops back to `false`. Without the `lastDeliveredCode` reset
above (finding **A2-8**) the coordinator would go on suppressing the cancelled code and the user could
not scan it again until reopening the scanner. The reset was briefly removed on the assumption that
no path keeps the scanner open after a lookup, and restored for this case. The moderation
editor's barcode field (`ModerationCatalogueEditorViewModel`) is a single lookup with no scanner and
was never affected.

`AddFoodSheetView`'s scanner, `MyCreatedMealEditorView`'s identical one, and the barcode-rescan
`fullScreenCover` on the nutrition-label review screen (§ 7.5) all go through `BarcodeScannerOverlay`
(`Components/`) rather than `DataScannerRepresentable` directly — it adds the one thing all three
need and none had before design 0010's revision: a top-trailing close button, so `isScannerVisible`
(or `isBarcodeRescanVisible`) has an explicit user-driven path back to `false` instead of only
clearing on a successful scan.

**This is a separate scanner from the nutrition-label camera** (§ 7.5): `DataScannerRepresentable`
here is barcode-only, single item, and drives the search flow; `NutritionLabelScannerRepresentable`
recognises text and barcodes together and fills the form from merged live reads instead. Neither
wraps or extends the other, on purpose — reusing this one would mean teaching it to assert on text
items it isn't built to see (§ 7.5).

### 2.6 Creating a catalogue item

**Since [design 0009](design/0009-catalogue-moderation.md), `CreateFoodItemUseCase` is no longer
reachable from `AddFoodSheetViewModel` at all** — its only caller now is `ApproveSubmissionUseCase`
(§ 7). The *add a new food* form still collects the same fields, but `onCreateFoodItem` calls
`SubmitFoodItemUseCase` instead, which writes to `foodItemSubmissions`, not `foodItems`.

Its validation — id a valid barcode or an uppercase UUID (§ 1.2); for a submission the name in its `name_language` non-blank, for a catalogue write all three names non-blank (design 0034);
calories > 0; `alcohol_by_volume`, when present, in `(0, 100]`; portions (`weight` is not validated, since it feeds no calculation) — is `FoodItemValidation`, a static predicate shared with
`SubmitFoodItemUseCase` and `UpdateFoodItemUseCase` (§ 7) so the three write paths cannot drift. `fixtures/food-item-validation-cases.json` pins it: the
`itemId` cases are read by iOS `FoodItemValidationTests`, Android `FoodItemValidationTest` and `firestore-rules-tests`,
the `foodItem` cases by the two client tests only — of those rules the backend enforces just non-empty (not non-blank) names
(`completeNames` on `foodItems`, `originalNameFilled` on submissions) and the `alcohol_by_volume` range (`validFoodItem`, § 1.6) ([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)).
Each use case still wraps the result in its own error enum (`CreateFoodItemError`,
`FoodItemSubmissionError`, `UpdateFoodItemError`) so each caller's exhaustive `switch` keeps its
own alert strings; `AddFoodSheetViewModel` now switches over `FoodItemSubmissionError`, and
`ModerationReviewViewModel` / `ModerationCatalogueEditorViewModel` over the other two.

Two things to know before touching `CreateFoodItemUseCase` itself. First, the existence check reads
the target document straight from the server (`loadFromServerAsync(id:from:)`) rather than the
offline-capable equality query it used before. `firestore.rules` now grants the maintainer
`update` on `foodItems` (§ 1.6), so — unlike before design 0009 — the rule no longer closes the
race by itself; this existence check is the only thing standing between an approval and silently
overwriting a catalogue entry whose barcode entered the catalogue after the submission was filed
(the design's own required test case for this is `ApproveSubmissionUseCaseTests`). A
`permissionDenied` from `setAsync` is re-read and rethrown as `.itemAlreadyExists` rather than
assumed, since the same denial code can also mean an expired auth session. Whether an offline
`setAsync` hangs rather than throwing before reaching this rule is unverified — not reproducible
from a unit test or the simulator's default networking, and nobody has tried it on a real device
yet. Second, the form has one name field: a submission fills only the name in the language it was
written in (`name_language`, [design 0034](design/0034-slovak-catalogue-names.md)), so the other
names — and their `_folded` / `_search_terms` fields, plus `_lowercase` for Czech and English — are
`""` or empty until the
maintainer completes all three before approving (`completeNames`, § 1.6).

`FetchFoodItemsUseCase`, which loaded the entire catalogue with no callers, has been deleted.

---

## 3. Dashboard and meal types

**Scope:** `Cross-platform` for meal assignment and the meal-window rules; `iOS` for the
caching and the screen structure.

**Read first:** [design 0005](design/0005-meal-window-and-html-entity-decoding.md) (the meal-window
arithmetic and which call sites delegate to `MealKit`),
[design 0004](design/0004-shared-macro-calculation-module.md) (macro totalling),
[design 0001](design/0001-user-authentication.md) (why the multi-device meal-type guard exists),
[ADR 0022](adr/0022-meal-assignment-may-be-pinned-by-the-user.md) (how a user moves an entry
between meals without touching its timestamp, and why a new entry is pinned at write time instead
of starting out unpinned), [ADR 0031](adr/0031-meal-type-pin-resolved-by-the-caller-not-the-save-use-case.md)
(why `SaveFoodConsumedUseCase` no longer resolves that pin itself — § 4.2 covers the picker this
enabled),
[ADR 0035](adr/0035-meal-type-creation-rules-are-a-cross-platform-contract.md) (the name and
minimum-length rules a second client must match when creating a meal type),
[ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md) (meal resolution
lives in `MealKit`, over minutes),
[design 0016](design/0016-copy-meal-to-another-window.md) (copying a section into another window and
day — § 3.8),
[design 0024](design/0024-move-entry-between-meals-by-drag.md) (moving an entry to another meal by
dragging it — § 3.7a),
[design 0030](design/0030-daily-goals.md) (the optional daily goal, its ring, macro bars and goals
screen — § 3.3, § 3.6, § 3.9),
[design 0037](design/0037-default-macro-split-by-weight-and-activity.md) (the suggested macro split — § 3.3).

### 3.1 What the Dashboard is

One screen showing one day: a macro summary at the top, then the day's foods grouped into
sections by meal. Around it sit three navigations — a horizontal day picker, a month calendar
sheet, and a meal-type editing sheet — plus the add-food sheet and the account sheet.

`DashboardViewModel` owns all of it. It holds two pieces of server state (`mealTypes`,
`foodsConsumed`), the selected day, the `Bool`s driving its sheets, and the month cache. Everything
displayed is derived from those by computed properties, so no aggregate is ever stored.

### 3.2 Meal assignment

The base rule is still **a food belongs to a meal window if its time of day falls in the
window**, with the calendar date playing no part — see
[ADR 0014](adr/0014-meal-assignment-by-time-of-day-only.md), which is the thing to read before
changing anything here. [ADR 0022](adr/0022-meal-assignment-may-be-pinned-by-the-user.md) layers
one override on top: a `foodConsumed` document may carry an optional `meal_type_id`, pinning the
entry to that meal regardless of what its time of day would otherwise select.

A new entry's `meal_type_id` is resolved before `SaveFoodConsumedUseCase` is ever called — the use
case just persists whatever it is handed
([ADR 0031](adr/0031-meal-type-pin-resolved-by-the-caller-not-the-save-use-case.md)). § 4.2 covers
the picker that does the resolving; the default it falls back to when untouched is still
`mealTypes.mealType(at:)`, the same window match ADR 0022 introduced. An entry logged outside every
window is still written unpinned; there is nothing to resolve it to. The meal-type pickers in
`FoodQuantityView` and `FoodConsumedDetailView` only ever move the pin to another concrete meal
type — there is no "by time" option to revert to the implicit, time-derived state, on either
screen. On the edit screen, picking a meal type stages the change; the screen's single Save
button writes whichever of weight and meal type actually changed. Documents that predate this
field keep `meal_type_id` absent and keep resolving dynamically through the fallback described
next; they are not migrated.

`groupedFoods` resolves each food to at most one meal type id up front, via
`mealTypes.resolvedMealTypeId(for:)` (an adapter over `MealKit.resolvedMealWindowId`, which works
on minutes — [ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)): a food **pinned to it** (`mealTypeId` names a meal type that
still exists) resolves to that pin; otherwise it falls back to `mealType(at:)`, which sorts the
meal types by `startMinutes` and returns the first whose window contains the food's time of day.
`MealTypeDomain` carries `startMinutes`/`endMinutes` exactly as stored, never a `Date`, so a DST
transition day cannot shift a window and the sort is by minutes since midnight and nothing else.
That is the tie-break for overlapping windows — the one starting earlier in the day wins — and a client sorting on anything
else, or on stored dates, assigns an overlapping food to a different meal.
Foods are grouped by their resolved id into a dictionary, then `groupedFoods` walks `mealTypes` in
`startMinutes` order and emits a section for each one with a non-empty group — a meal type with
nothing resolved to it is skipped, so empty meals are not rendered. Foods that resolve to no meal
type at all — outside every window, with no pin or an unresolvable one — collect into a trailing
section with `mealType: nil`, rendered under `L10n.Dashboard.sectionUnassignedFoods`.

Overlapping windows list an unpinned food once, in the earliest-starting window that contains it,
because `mealType(at:)` itself picks exactly one match per lookup — there is no separate
per-meal-type filter or assigned-tracking involved. A pin bypasses the window search entirely,
since `resolvedMealTypeId` returns it directly whenever the named meal type still exists.

Within a section, foods are not reordered — they keep the order the month query returned, which
is by `date`. A pinned entry therefore does not sort to the top of its section; an entry logged at
22:00 and pinned to breakfast appears after every entry actually logged that morning. This is
deliberate ([ADR 0022](adr/0022-meal-assignment-may-be-pinned-by-the-user.md) Consequences), not
an oversight.

The trailing unassigned section is still the answer to "what happens to a food outside every
meal's range and with no usable pin": it is shown, labelled, and counted in the day total — but
always last. What ADR 0022 does not reach: the day a food lands on. A pin governs the section
within a day; the entry's `date` — and therefore which day it appears on — is never touched. An
entry logged just after midnight for the previous day therefore sits on the wrong day, with no pin
able to move it. This is an accepted limitation, not tracked as an open finding: editing an
entry's date/time would add a second axis of state to reconcile against the month cache
([ADR 0015](adr/0015-dashboard-caches-a-month-and-derives-the-day.md)) for a rare edge case, more
complexity than the app's day-boundary case warrants.

### 3.3 Macro aggregation

Two levels, both computed, both delegating to `MacroKit`:

- `DashboardViewModel.dailyMacros` → `DailyMacros(foods: foodsConsumed)` → `MacroKit.total`.
- Per-section, in the header popover: `MealSectionMacroView(name:foods:)` runs the same
  `DailyMacros(foods:)` over that section's foods.

`DailyMacros` is an adapter, not logic — it maps `[FoodConsumedDomain]` into `[Macros]`, calls
`MacroKit.total`, and maps back.

Daily goals ([design 0030](design/0030-daily-goals.md)) are optional. The goal valid on the selected day
(`DashboardViewModel.selectedGoal`, from the `DailyGoalHistory` read together with `settings/app`)
turns the leading slot of `MacroSummaryView` into a progress ring (`GoalRingView`: kcal ÷ kcal goal,
clockwise from 12 o'clock, a further lap past 100 %, at most three) and adds "/ goal", a thin bar and
"x % of goal" to each macro label (the bar and the percentage each have their own setting, § 3.9). Without a goal
the ring reads "Set goal" on today and later days; a past day without a goal has no ring. Macro goals are stored as a
percentage split or in grams and read as grams (`DailyGoalDomain.macroGrams`); the "i" badge opens a
popover with eaten / goal / remaining. The *Daily goal* setting hides the whole element and keeps the stored goal. The donut slices and percentages are **energy shares**
(4 / 4 / 9 kcal per gram, `MacroKit.energyShares`), not shares of grams, with or without a goal. The
rules behind the calculator on the goals screen are shared with Android like the rest of `MacroKit`:
Mifflin-St Jeor (`MacroKit.basalMetabolicRate`, `Energy.kt`), and in `Goals.kt` the activity factors
(`ActivityLevel`), the five ±5 / ±10 % variants raised to the basal rate (`goalVariants`), the reference intake
(`referenceKcal`), the split rounding (`roundedToHundred`) and the 10 kcal tolerance of the grams' kcal info
line (`gramsKcalDiffersFromGoal`). `ActivityLevel` and `GoalVariantKcal` are
MacroKit's own types, not domain types, so ADR 0039 decision 1 is stretched by them: each client maps its
`GoalActivityLevel` onto `ActivityLevel`. The screen is the goals screen pushed from the ring:
the goal being saved, the calculator inputs and one slider with the five variants, which writes the
variant's kcal into the kcal field at once (nothing is saved until Save, which asks for a confirmation first,
as ending the goal does). A change of the sex, the birth year, the height,
the weight or the activity level applies the variant the slider shows again, over a typed kcal goal and an active
goal too (`DailyGoalsViewModel`). The latest body weight prefilled on appearing is not such a change: it leaves a
saved or typed kcal goal as it is. The exception is a kcal goal equal to a variant of the default 70 kg of a weight
wheel the user opened but has not moved: it follows to the new weight. In grams mode any change of the kcal
goal, typed by hand or written by the calculator, rescales the three grams in the same energy ratio, and a changed
gram value moves the kcal goal to the grams' kcal (`DailyGoalsViewModel`). A goal written by the calculator or the
slider rescales at once. A typed one does so only when the editing ends: the field loses focus, or the user taps a
macro step, the mode control or Save (`onKcalEditingEnded`), so the numbers passed through while typing never reach
the grams. The buttons need their own call because tapping one does not take the focus away from the field. On
Android, hiding the keyboard with the back gesture can leave the field focused, so the grams then keep their old
values until one of those happens. This replaces design 0030's rule that a typed kcal goal leaves the grams
unchanged. Goals saved earlier can still differ; they keep the info line until the kcal goal or a macro is edited.
The slider thumb shows where the kcal goal lies between the variants
(`variantSliderPosition`), while dragging it still snaps to one of the five; a change of the body data or the
activity applies the nearest one. In split mode, moving or stepping the slider also repairs a split that does not sum to 100
(`onVariantSliderMoved`): three entered percents are scaled
to 100 in the same ratio, and a missing one or an all-zero split restores the default 20 / 50 / 30. A change of
sex or activity leaves an edited split as typed. Without an active goal, before any switch to grams and once the estimate exists, an untouched
split follows the kcal goal, the weight, the height and the activity, so there the suggested split replaces a restored default
at once. Flipping the muscle switch overwrites the macros with the suggested split in every state, an edited split,
the grams mode and an active goal included
([design 0037](design/0037-default-macro-split-by-weight-and-activity.md), `MacroKit.suggestedSplit`,
`DailyGoalsViewModel.applySuggestedSplit`). A split that does not sum to 100 does not block a switch to grams,
which replaces design 0030's rejection: the typed percents are converted as they are and the kcal goal moves to
the grams' kcal, so a switch back reads a split of 100 that matches the grams. With a split of 100 the kcal goal
stays as typed. With an estimate, a kcal goal below the −10 % or above the +10 % variant shows an error with the
recommended range in its own warning-coloured section between the goal card and Save (`kcalRangeExceededByGoal`), also for a goal saved earlier, and Save stays disabled
until the user turns on the switch in that section saying the goal is not recommended (`isKcalOutsideRangeAccepted`, not
stored, cleared by every change of the kcal goal or of the recommended range); without body data there is no such check. A kcal goal outside the
storable `SaveDailyGoalUseCase.kcalRange` gets no section, because no switch could make it saveable. This adds a confirmation
to design 0030's "a larger change is entered by hand". A rejected macro mode switch keeps
its caption only while the same reason still blocks it (`rejectedMacroModeBlock`).

The *Your body data* section of the goals screen, onboarding included, carries the units of its two measured
fields: a *kg | lb* switch under the Weight row and a *cm | ft* switch under the Height row, each in the same list
row as the field it belongs to so no separator falls between them. They write `body_weight_unit` and `height_unit`
(§ 1.4) through their own use cases (`SaveBodyWeightUnitUseCase`, `SaveHeightUnitUseCase`), each merging only its
field so that onboarding cannot overwrite the other settings, and report the change to the Dashboard, or to the
onboarding context, by callback. A failed save puts the switch back and shows an alert. Onboarding is where a new
user first meets these fields and has no other way to reach them, which is why the switches live here and not only in
Settings. This replaces design 0030's rule that the height unit follows the weight unit.

The day total is computed from `foodsConsumed` directly, while the sections are computed
separately — the two agree only because § 3.2 assigns every food to exactly one section. A
change there that let a food appear twice would inflate the section totals while leaving the day
total right, which is how that class of bug stays invisible.

### 3.4 Meal type lifecycle

`refreshMealTypes()` is the only entry point, and it carries the multi-device guard:

```swift
var types = try await fetchMealTypes()
if types.isEmpty, try await confirmMealTypesEmpty() { types = try await setupDefaultMeals() }
```

`FetchMealTypesUseCase` reads through Firestore's default source, which serves the offline cache
when the server is unreachable — so on a second device with a cold cache it can legitimately
return empty for a user who has meal types. `ConfirmMealTypesEmptyUseCase` re-asks with
`source: .server` before the defaults get written over them. Both calls are needed; dropping
either reintroduces the bug.

The defaults are five contiguous windows covering 05:00–20:00: breakfast 05:00–08:30, second
breakfast 08:30–11:00, lunch 11:00–14:30, snack 14:30–17:00, dinner 17:00–20:00. 20:00–05:00
belongs to no meal, so a food logged then lands in the unassigned section (§ 3.2). Each default
carries a `defaultKey` and a fixed uppercase-UUID `id` (ids only need to be unique within the user's `mealTypes`), so two concurrent setups write the same five documents instead of ten; the name is resolved once where the DTO becomes a domain
(`FetchMealTypesUseCase`, and the domains `SetupDefaultMealsUseCase` returns): a known key gives
the current-language `defaultMeals_<key>` string, an absent or unknown key gives the stored `name`.
`name` is still written (the creating device's string) so a document stays readable by anything
that ignores the key. Every writer that copies a meal type (`UpdateMealTypeTimesUseCase`, the
reorder in `SettingsViewModel`) carries `defaultKey` through; `CreateMealTypeUseCase` never writes
one. There is no migration: meal types without a key keep their stored name. The windows and their
keys are `MealKit`'s `DEFAULT_MEAL_WINDOWS`, which both platforms' `SetupDefaultMealsUseCase` read;
`MealWindowsTest` checks that they are contiguous, each at least `MIN_MEAL_WINDOW_MINUTES` long,
and that the keys are unique.

Editing happens in `SettingsViewModel`, and the set of possible edits is deliberately
narrow:

- **Create** — validated in `CreateMealTypeUseCase` per
  [ADR 0035](adr/0035-meal-type-creation-rules-are-a-cross-platform-contract.md): the name is
  trimmed and must then be non-empty and unique among the existing names, compared trimmed and
  case-insensitively (against the resolved names, so on an English device "Breakfast" is refused
  while the default breakfast exists and "Snídaně" is accepted); the window is at least `MealKit`'s `MIN_MEAL_WINDOW_MINUTES` (30) long and
  overlaps no existing window. The validation runs against the
  `existingMealTypes` array the sheet passes in, i.e. against client state, never against the
  server.
- **Delete** — blocked when only one meal type remains (`errorLastMealType`), so the collection
  can never become empty through the UI. `setupDefaultMeals` therefore only ever fires for a
  genuinely new user.
- **Reorder** — and this one is surprising enough to spell out. `onMove` snapshots the time
  windows *by position*, moves the rows, then writes the original times back by position. The
  time slots stay put; the meals move between them. Dragging "Dinner" above "Lunch" gives
  Dinner the earlier window, it does not carry its 17:00–20:00 with it. This is intentional —
  it is what keeps the windows contiguous and non-overlapping — and it is why the reorder is
  saved through `UpdateMealTypeTimesUseCase` rather than through some ordering field.

There is no path that edits a window's times directly, which is why `UpdateMealTypeTimesUseCase`
needs no overlap validation: it only ever receives a permutation of an already-valid set.

### 3.5 Day selection and the month cache

The month-at-a-time caching strategy and its costs are recorded in
[ADR 0015](adr/0015-dashboard-caches-a-month-and-derives-the-day.md); its invalidation rule was
replaced by [ADR 0041](adr/0041-dashboard-reloads-only-the-affected-day-after-a-write-or-foreground.md) (§ 3.6).

What matters at the call sites is that `selectedDay` is not just a day — it is a full `Date`,
and **its time-of-day is what a newly logged food inherits**. `DashboardView` passes
`viewModel.selectedDay` into `makeAddFoodSheetView(for:)`, which passes it down to
`FoodQuantityViewModel.selectedDate`, which hands it to `SaveFoodConsumedUseCase`. Both ways of
changing the day carry over a sensible time of day:

- `DayPickerView` steps with `calendar.date(byAdding: .day, …, to: selectedDay)`, which
  **preserves** the time of day.
- `MonthCalendarView.selectDay` rebuilds the date from year/month/day components, then sets its
  time from `Date.now` if the picked day is today, otherwise from `selectedDay`'s own time — so
  it never resolves to local midnight.
- `selectedDay` itself is only refreshed to `Date.now` at cold launch and at a calendar-day
  rollover (`advanceSelectedDayIfNeeded`, § 3.6) — a session left open across many hours without
  either of those firing would otherwise hand `FoodQuantityViewModel` a stale time-of-day. That
  view model does not trust the snapshot for a today-entry: its own `onAppear()` re-reads
  `Date.now` whenever `selectedDate` falls on today, before preselecting `selectedMealTypeId` and
  before that date is used as the entry's timestamp — so the value logged is always "now" at the
  moment the quantity screen was opened, not whatever `selectedDay` happened to hold.

### 3.6 Refresh triggers

| Trigger | Method | Effect |
|---|---|---|
| `.task` on the view | `onAppear` | resets `selectedDay` to now (Android keeps it when a process death restores the open add-food sheet, [ADR 0052](adr/0052-the-android-activity-is-not-recreated-on-rotation-or-theme-change.md)), loads meal types and the month |
| `scenePhase` → `.active` (Android `ON_RESUME`) | `onForeground` | meal types + reload `selectedDay` only |
| Calendar-day rollover | `onForeground` | same, after `advanceSelectedDayIfNeeded` |
| Pull to refresh | `onRefresh` | meal types + invalidate and reload the whole month |
| Saved from the add-food sheet, returning from food detail | `onFoodConsumedUpdated` | reload `selectedDay` only |
| Entry deleted | `onDeleteConfirmed` | reload `selectedDay` only |
| Meal copied | `onCopyConfirmed` | reload `copyTargetDay` only, if its month is cached |
| Settings sheet changed the meal types | `onMealTypesChanged` | meal types only |
| Settings sheet changed a body-weight or daily-goal setting | `onAppSettingsChanged` | applies the new settings, no read |
| Weight logged from the badge, returning from the weight history with changes | `onWeightsChanged` | clear `weightCache`, reload the selected day's weights |
| Day changed / picked | `onDayChanged` / `onDaySelected` | cache hit, or load that month |
| Calendar month paged | `onCalendarMonthChanged` | cache hit, or load that month |

A failed weight load is only logged, and only a successful load is cached. What stays on screen depends
on what the failed load was for: with no window shown for the day yet (cold launch, another day) or
after this client's own write or delete, whose result the shown window predates, the circle is empty
and the badge unavailable until the next foreground, pull to refresh or day change; after a foreground
or pull to refresh the window already shown for that day is kept, since nothing known has outdated it.

The weight history screen only reviews and deletes entries; a weight is created or changed solely
through the Dashboard badge.

Body weight rides on the same triggers ([design 0028](design/0028-body-weight-tracking.md)):
`onAppear`, `onForeground` and `onRefresh` also read `settings/app` (1 read) and the selected day's
weights (up to three entries on or before the day plus up to two after it: two queries, at most 5
reads, and only the first query on today), and a day change reads them only on a `weightCache` miss.
The goal history ([design 0030](design/0030-daily-goals.md)) is read together with `settings/app` on the
same triggers (1 more read, `settings/goals`) and is not cached per day: a saved goal is handed back by
callback (`onGoalsChanged`). The goal circle waits for both reads, like the weight circle.
The cache is keyed by the selected day, not the month, and any write clears all of it, because
writing day D changes the window of every day around it. Until the first settings read completes the
circle is not rendered, so it never appears and then vanishes for a user who turned it off on
another device.
A settings read that started before the user changed a setting is discarded when it returns, so it
cannot overwrite the newer value (`DashboardViewModel.settingsChangeCount`).

The weight circle is rendered inside `MacroSummaryView`, which the Dashboard shows only when the selected
day has food entries. Without any, only today's empty state carries the circle and its badge; an empty past or
future day has no circle, badge or route to the weight history.

The weight state is guarded by five rules:

- **A window is shown only for its own day.** `shownWeightsKey` is the day key the shown window was
  loaded for. Picking another day clears the circle until that day's window arrives, and a cached window
  of another day is never drawn.
- **`canLogWeight` gates the badge.** It needs `shownWeightsKey` to equal the selected day, and then
  allows `Constants.BodyWeight.firstDayKey` (1 January 2026) up to today (`firstDayKey <= selectedKey <= todayKey`). A future day, a loading day and a day whose load failed all have no badge, so a picker is never seeded
  from the default over a real entry. The picker starts at the weight valid on the day, else
  `Constants.BodyWeight.defaultKilograms`.
- **A failed load is logged, not cached.** The next foreground, pull to refresh or day change retries.
- **A load that a write or refresh overtook is discarded** (`weightCacheGeneration`, bumped by every
  `invalidateWeightCache`). Weights also load when the meal types or the month fail at launch.
- **A failed save keeps the picker open** and shows `errorWeightSaveFailed`; nothing else changes.

`SaveBodyWeightUseCase` checks, in this order, that a user is signed in (`AuthError.notAuthenticated`),
that the value is within 30.0–300.0 kg (`BodyWeightError.outOfRange`) and that the day key is not after
today's (`BodyWeightError.futureDay`) and not before 1 January 2026 (`BodyWeightError.beforeFirstYear`); on any failure it writes nothing. The day key is built in the
device's current time zone, which `BodyWeightDayKey` shares with the fixture both clients run.

On the weight history screen, paging forward stops at the current period (`canPageForward`), paging back at 1 January 2026
(`canPageBack`, `Constants.BodyWeight.firstYear`). The screen opens on the period that contains the Dashboard's
selected day, and changing the range (Week / Month / Year) goes back to the period that contains it. A failed delete keeps the entry
and shows an alert. The Dashboard is told on `onDisappear`, and only if the screen deleted something.

`onRefresh` and `onForeground` guard against a cold-launch race with `hasCompletedInitialLoad`:
both are no-ops until `onAppear`'s initial load has completed, so the month is never fetched twice
on launch. A single-day reload (`reloadDay`) replaces that day's key in `monthCache` and falls back
to loading the whole month when the day's month is not cached. Why only one day is reloaded, and
what that leaves stale, is in
[ADR 0041](adr/0041-dashboard-reloads-only-the-affected-day-after-a-write-or-foreground.md).

### 3.7 Deleting a logged entry

A trailing swipe on a food row reveals a delete button (`RevealingSwipeToDeleteRow` on both clients;
only one row is open at a time); tapping it calls `onDeleteRequested`, which stages the entry in
`foodPendingDeletion` and raises a confirmation alert; `onDeleteConfirmed` then calls
`DeleteFoodConsumedUseCase` — a single `deleteAsync(id:from:)` against the user's `foodConsumed`
collection — invalidates the day's month cache entry and reloads it, exactly as the update path
does. There is no undo and no soft-delete flag: the document is gone, and the confirmation alert
is the only thing standing in front of that. Failure surfaces as
`L10n.Dashboard.errorDeleteFailed` and the row stays.

The same delete is also on the detail screen (§ 4.5): *Delete* in its overflow menu raises the same
confirmation, calls the same use case, triggers the Dashboard's reload and closes the screen.

This path did not exist when [design 0006](design/0006-own-daily-meals.md) was written, and its
fourth argument for Variant A — *"Variant B would therefore let one tap deposit eight permanently
unremovable rows"* — is no longer true. The design doc is frozen and stays as written; the
decision it reached still stands, since its other three arguments are untouched.

### 3.7a Moving a logged entry to another meal

**Cross-platform** ([design 0024](design/0024-move-entry-between-meals-by-drag.md)). A long press
on a food row starts a drag; releasing it over another meal's section card pins the entry to that
meal type through `AssignFoodMealTypeUseCase` — the same write the detail screen's picker does
(§ 3.2), so `date` is never touched and the entry sorts by `date` inside the target section.

- `onFoodMoved(food, to:)` does nothing when the entry already resolves to the target. Otherwise
  it replaces the entry in the month cache slot keyed by the entry's own `date`, writes, and
  after a successful write bumps `moveFeedbackTrigger` (success haptic). There is no reload on success; on failure
  the original entry is restored in the same slot and `errorMoveFailed` is shown.
- Only sections with a meal type are drop targets; *Unassigned* is not, since that would mean
  clearing the pin. Moving across days is not possible.
- iOS carries the entry id in a `DraggedFoodConsumed` item provider (`UTType`
  `antoni.Kalorie.food-consumed`, exported in `Info.plist`, `.ownProcess` visibility), received by
  `onFoodsDropped`. Android carries it as plain-text `ClipData` without `DRAG_FLAG_GLOBAL`. Both
  keep the drag inside the app.
- To make this possible the iOS dashboard is a `ScrollView` + `VStack` of section cards rather
  than a `List`, because a `List` row could not be dragged into another section.
- The list scrolls while a row is dragged near its top or bottom edge, so a section off screen can
  be reached.

### 3.8 Copying a section into another window and day

**Cross-platform.** Every section header, *Unassigned* included, has a copy icon before the
`info.circle`. It opens an anchored box (a popover on iOS, a `DropdownMenu` on Android) with a day
(today or earlier) and a meal type; *Copy* writes one new `foodConsumed` per entry of the section
through `CopyFoodsConsumedUseCase`. The rules are in [design 0016](design/0016-copy-meal-to-another-window.md);
what matters at the call sites:

- A copy is the source snapshot verbatim — `measure_unit` and `food_item_kind` included — except
  `id` (a new UUID), `date` and `meal_type_id`. The pin is always the target meal type, so the
  entry lands in the chosen section whatever its timestamp says.
- The timestamp comes from `MealKit.copyTargetMinutes`: *now* when the target day is today and the
  time falls inside the target window, the window's start otherwise. It is built from calendar
  components, and entry *i* of the section gets *i* extra seconds, which keeps the source order.
  Swift reaches the function as `doCopyTargetMinutes` (Kotlin/Native renames `copy…`).
- The write is one `batchSetAsync`, so it is atomic: a section never approaches the 500-item
  chunk (§ 1.5).
- Copy is disabled while a copy runs, during the success checkmark, and when the target is the
  source: the same calendar day as `selectedDay` and the same meal type id. An *Unassigned* source
  has no id, so every target differs from it.
- On success only the target day is reloaded, and only if its month is cached (§ 3.6).
  `selectedDay` never moves. On failure the box stays open and `alertItem` reports it.
- There is no undo. A mistaken copy is removed one swipe at a time (§ 3.7).

The box's state (`copyPopoverIndex`, `copyTargetDay`, `copyTargetMealTypeId`, `isCopying`,
`showCopyCheckmark`) lives in `DashboardViewModel` on both clients.

### 3.9 The Settings sheet

`SettingsView` is opened from the Dashboard toolbar and owns its own `NavigationStack`. It is one
list whose parts are documented where their logic lives; this is the only place that shows the
whole, top to bottom, and it is identical on both clients:

1. **Meal layout** — create, reorder, delete and retime meal types (§ 3.4). The section header
   carries the button that enters and leaves edit mode. While the list is in edit mode everything
   below is hidden and the sheet cannot be dismissed. It is a round icon button: a pencil, a
   checkmark while editing, and a cross while the add form is open, so it is not taken for the
   confirmation of the new meal, which is the bottom button. Both the checkmark and the cross leave
   edit mode and save a pending reorder; the cross also closes the form and discards the typed name.
2. **Body weight** — *Show weight on overview* (toggle) and *Weight unit* (kg / lb segmented, shown
   even while the circle is off because it also sets the unit of the history screen and the export;
   the height unit has no row here, it is set only on the goals screen, § 3.3).
   A change is written through `mergeAsync`, reverts with an alert on failure and is passed to the
   Dashboard by callback. Hidden in edit mode like everything below the meal layout. This section and
   *Daily goal* are rendered, and the view model accepts a change, only when the Dashboard has read `settings/app`
   successfully (`hasLoadedAppSettings`): every write sends all the display settings, so a change made over the
   defaults of a failed read would overwrite the stored values.
3. **Daily goal** ([design 0030](design/0030-daily-goals.md)) — a toggle (`show_daily_goal`), which hides the goal
   circle and everything that belongs to it and keeps the stored goal, and under it the toggles for the macro
   progress bars (`show_goal_bars`) and percentages (`show_goal_percent`), both disabled while it is off.
4. **Other** — a row per action, all styled alike (title, trailing chevron):
   - *Export* — pushes `ExportView` through `isExportPushed` (§ 8).
   - *Feedback* — opens a `mailto:` to the support address with the subject *Zpětná vazba* /
     *Feedback*, or an alert with a copyable address when no mail app handles it
     ([design 0018](design/0018-feedback-by-mail.md)). It needs no account, so it is
     available to anonymous users.
   - *Rate Kalorie* — opens the platform store's review page and stops the Dashboard's review card
     ([design 0035](design/0035-store-review-prompt.md)).
5. **Support** — *Support development*, a row of its own styled differently from the *Other* rows
   (icon, subtitle). It pushes `SupportView` with three consumable tips bought through the store's
   billing ([design 0023](design/0023-support-development-tips.md)); it needs no account. The row is
   rendered only while `Constants.Tips.isEnabled` is `true`, which it is not yet.
6. **Moderation** — *Pending review*, *Reports* and *Photo suggestions*, rendered only for a maintainer (§ 7.3, § 7.7).

The account screen is a separate sheet reached from the Dashboard's account icon (§ 6.3); it holds
identity only, and new general-purpose rows belong here rather than there.

---

## 4. Food entry flow

**Scope:** `Cross-platform` for the scaling rules; `iOS` for the screens and input handling.

**Read first:** [design 0004](design/0004-shared-macro-calculation-module.md) (calorie rounding —
it unified the *rule*, not the *basis*), [design 0003](design/0003-favourite-foods.md) (the detail
screen's favourite button and its catalogue lookup),
[design 0006](design/0006-own-daily-meals.md) (the quantity defaults for a created meal, and why
the favourite button is hidden rather than disabled), [design 0008](design/0008-food-portions.md)
(the portion unit options and the personal-portions sheet — including its dated `Update` paragraph,
which reversed that document's own order and default),
[ADR 0030](adr/0030-first-quantity-picker-option-is-the-preselected-unit.md) (why the picker's
order and its preselected unit are one decision, and the two ways reselecting a unit
programmatically goes wrong), [ADR 0051](adr/0051-the-default-personal-portion-never-replaces-a-typed-amount.md)
(when that preselection must not happen), [design 0011](design/0011-food-measure-grams-or-millilitres.md)
(why every amount of the food itself, but not a nutrient amount, follows the item's measure),
[ADR 0031](adr/0031-meal-type-pin-resolved-by-the-caller-not-the-save-use-case.md) (the meal-type
picker on this screen, and why resolving its default moved out of `SaveFoodConsumedUseCase`),
[ADR 0047](adr/0047-openfoodfacts-serving-quantity-sets-one-portion-and-the-measure.md) (why an OpenFoodFacts item can arrive with one portion and in
millilitres, so the picker preselects that portion and the measure),
[ADR 0016](adr/0016-logged-entries-rescale-from-their-own-stored-values.md) (why a logged entry rescales from its own stored values, § 4.4).

### 4.1 The path a food takes

```
AddFoodSheet ──select──▶ FoodQuantity ──confirm──▶ SaveFoodConsumedUseCase ──▶ foodConsumed
                                                                                    │
Dashboard ────tap────▶ FoodConsumedDetail ──save──▶ UpdateFoodConsumedUseCase ──────┤
          │            └──menu──▶ (confirm) ─────▶ DeleteFoodConsumedUseCase ───────┤
          └───swipe──▶ (confirm) ──────────────────▶ DeleteFoodConsumedUseCase ─────┘
```

`AddFoodSheet` answers *which food* (§ 2). `FoodQuantity` answers *how much*, and is the only
screen that writes a new entry from a food (the Dashboard's section copy writes new entries from
existing ones, § 3.8). `FoodConsumedDetail` is the after-the-fact editor: it changes the
weight and, since [ADR 0022](adr/0022-meal-assignment-may-be-pinned-by-the-user.md), the meal type
the entry is pinned to — its single Save button writes whichever of the two actually changed, so
`meal_type_id` is emphatically **not** written only at logging time (§ 3.2). Removing an entry is
a swipe on the Dashboard row or *Delete* in the detail screen's overflow menu (§ 3.7).

`FoodQuantity` is assembled by `AddFoodSheetConfigurator.createView(date:…)`, which
takes the Dashboard's `selectedDay` and threads it down to `FoodQuantityViewModel.selectedDate`.
That date is what the entry is stamped with — see § 3.5 for why its time-of-day matters.

### 4.2 Choosing an amount

`FoodQuantityViewModel` holds `quantity: Double` and `unit: FoodQuantityUnit` (`.grams` = 1 g,
`.hundredGrams` = 100 g, or `.portion(FoodPortionDomain)`), and derives everything from
`grams = quantity * unit.gramsPerUnit`. `unitOptions` builds the picker's list at runtime —
`personalPortions` first, then the item's own canonical `portions`, then `.grams` and
`.hundredGrams` — rather than `FoodQuantityUnit` being `CaseIterable`, since the portion set is per-item
and only known once the item is loaded. Neither group is sorted: the order within each is
Firestore array order, which is the order the portions were authored in. This order, and the rule
that the first option is always the preselected unit, is
[ADR 0030](adr/0030-first-quantity-picker-option-is-the-preselected-unit.md)'s decision.

`personalPortions` is fetched in `onAppear()`, every time it runs, and only when `item.kind == .catalogue`. For a
created meal it is instead seeded from `meal.portions` in `init`, `unitOptions` omits `item.portions`
(they are the same list), and add/delete write the meal through `UpdateMyCreatedMealUseCase`
([ADR 0033](adr/0033-created-meal-portions-editable-from-the-quantity-screen.md)). When
`isPersonalPortionsAvailable` (a catalogue item or a created meal), the unit `Menu` gains a `Divider()` and a button
(`L10n.FoodQuantity.buttonMyPortions`) that pushes `FoodPortionsManagerView` via
`navigationDestination`. Pushing rather than sheeting means it now follows the same pushed-not-sheeted pattern § 7.3 describes
instead of being the one exception to it; it shares the *same* `FoodQuantityViewModel` rather than
owning one.
See [design 0008](design/0008-food-portions.md) for the write-once/editable split
between a canonical portion (authored once, in `AddFoodSheetView`'s new-food form or the meal
editor) and a personal one. Frequency-derived quick-add amounts are the still-unbuilt other half
of the same `TODO.md` line.

Both portion editors — `FoodPortionsSection.swift`'s canonical-portion rows and
`FoodPortionsManagerView.swift`'s personal-portion drafts — show `PortionInputRow` through
`PortionDraftListView`, which draws its own full-width `Rectangle`
separator between rows instead of the system default: `.listRowSeparator(.hidden)` alone does not
reliably suppress it on this List, and the default separator's inset is asymmetric (aligned to
the row's leading content, flush on the trailing edge) rather than spanning the row evenly. The
manager's read-only rows draw the same kind of separator themselves. The edge rows'
`listRowInsets` widen for a visual separation.

`FoodPortionsManagerView` deliberately mirrors the portions editor of *Build your own meal*
(`FoodPortionsSection`). Saved personal portions are listed read-only, followed by
`FoodQuantityViewModel.portionDrafts` — a list that **always holds at least one row**: opening the
screen seeds one draft (`onPortionsManagerOpened`, blank, except that reopening the screen while a save is
running keeps the rows),
deleting the last draft re-seeds an empty one, and a successful save removes the saved and the empty rows,
keeping any row typed or changed while it ran and re-seeding an empty one if none is left. The
`+` button appends an empty draft and is disabled until *every* draft has a name and grams
(`PortionDraftAddSection`); the navigation-bar Save is enabled as soon as *at least one* draft is
complete (`canSavePortionDrafts`), so a filled row stays savable after `+` has added an empty one
below it. `onSavePersonalPortions` skips fully empty drafts but alerts on a half-filled one instead
of dropping it silently, and writes all remaining drafts in one `setAsync`.

The `+` button must live in its **own `Section`** with `.listSectionSpacing(0)`, as it does in
`FoodPortionsSection`. Placed inside the rows' `Section`, the List draws the group as continuing
through the button row and the last portion row loses its bottom corner radius.

For a created meal, `FoodQuantityView` gains two more things, attached through `mealActions(makeEditorView:onDelete:)` from `AddFoodSheetView`: a pencil in the leading toolbar and a destructive *Delete meal* button in a last section, behind an alert. The editor's `navigationDestination` is declared on `FoodQuantityView` itself, not on the sheet's root — a second `navigationDestination(isPresented:)` on the root, activated while the quantity screen is already pushed through another, replaces that screen's content instead of pushing. Saving or deleting sets `isPushedToQuantityView = false`, returning to the sheet's list, since the quantity screen would otherwise keep showing the pre-edit meal.

Two defaults are set by the configurator rather than by the view model: selecting one of the
user's own meals pre-fills `quantity: item.weight, unit: .grams` — the meal's total gram weight,
because a saved meal is normally logged whole — while everything else goes through
`FoodQuantityViewModel.defaultUnit(for:)`, which returns `item.portions.first` and falls back to
`.grams` for an item with no canonical portion — paired with `quantity: 100` from the configurator,
so a portion-less item opens at `100 × 1 g` rather than `1 × 100 g`
([ADR 0030](adr/0030-first-quantity-picker-option-is-the-preselected-unit.md)). Personal portions are deliberately not part
of this synchronous step: they resolve in `onAppear()`, after the picker's initial selection has
already been made (design 0008's `Update — 2026-09-16`). Once they resolve,
[ADR 0030](adr/0030-first-quantity-picker-option-is-the-preselected-unit.md)'s step 2 moves the
selection to `personalPortions.first`, only on the first successful load, not while the quantity is being
confirmed, and only if the user has neither
edited the quantity (`FoodQuantityView.quantityTextBinding` → `onQuantityEdited(_:)`) nor picked a unit
([ADR 0051](adr/0051-the-default-personal-portion-never-replaces-a-typed-amount.md)). A pick goes through
`FoodQuantityView.unitBinding`, which routes every user-driven pick through
`FoodQuantityViewModel.onUnitSelected(_:)` and marks the picker as touched. `onAppear`'s own write
goes straight to the `unit` property instead, so it neither rescales `quantity` nor counts as a
touch.

Saving personal portions overwrites the whole stored list. If no load has succeeded on the screen yet,
`onSavePersonalPortions` loads the list first and appends to it, and saves nothing when that load fails.
A load that overlaps a write of the list is discarded, since it may hold the list from before the write.
That includes a load already in flight when the load made for the save succeeds. If that one fails, the
earlier load is applied as usual, preselection included. Only one write runs at a time: while a save or a
delete is running (`isWritingPortions`) Save and swipe-to-delete are disabled and a call is ignored. On
Android both run in the application scope, so leaving the portions screen does not cancel them.

The macro preview shown under the input is computed by `scaledMacros` / `scaledCalories` on the
view model, which recompute on every keystroke and are never persisted. Both the preview and
`SaveFoodConsumedUseCase`'s persisted values go through the same
`FoodItemDomain.scaled(toGrams:)` helper, so the two never diverge.

Every label naming an amount of the food itself — the unit picker's rows, the personal-portions
sheet, the Dashboard row, the detail screen's weight suffix — reads `g` or `ml` off the item's own
`measure` (`Double.formattedAmount(measure:)`, a sibling of `formattedGrams`). Macro rows are the
one exception and stay `formattedGrams` unconditionally, since a nutrient amount is always grams
regardless of what the food itself is measured in. See
[design 0011](design/0011-food-measure-grams-or-millilitres.md).

Unit switching goes through `onUnitSelected`. Switching to `g`/`ml` or `100 g`/`100 ml` converts the
current gram amount into the new unit by dividing, with no rounding — a fractional quantity survives
the switch. Switching to a portion (canonical, personal or of a created meal) instead resets the
quantity to `1`, because a portion is a unit of its own — `1 × 1 balení` — not a gram amount to be
re-expressed.

A second `List` row, below the quantity row, holds a meal-type picker — `selectedMealTypeId`,
preselected from `mealTypes.mealType(at: selectedDate)?.id` at init, the same window match
`SaveFoodConsumedUseCase` used to do internally before
[ADR 0031](adr/0031-meal-type-pin-resolved-by-the-caller-not-the-save-use-case.md). Picking a row
calls `onMealTypeSelected(_:)`, which marks the pick as user-driven; `onConfirm()` then refetches
`mealTypes` (as it already did) and, for a user-driven pick, confirms the chosen id still exists in
that fresh list before saving — failing loudly with `L10n.Common.errorUnknown` if a meal type was
deleted from under the picker rather than silently falling back to the time-based default. An
untouched pick always resolves fresh against the refetched list too, so the pin still reflects
whatever `mealTypes` looks like at save time, not at sheet-open time. Like the edit screen's
picker, there is no "by time" option to select — an unresolved pin renders only as a display
placeholder, `L10n.FoodQuantity.mealTypeUnassigned`.

### 4.3 Numeric input

Two different text-field strategies coexist:

- **`FoodQuantityView`** binds a `String` (`quantityText`), sanitises it with `TextKit`'s
  `sanitizeDecimalInput` and parses it with `parseDecimalInput` (`?? 0`) into
  `viewModel.quantity`. An empty or unparseable field therefore
  clears `quantity` to `0` rather than keeping a stale value, and `onConfirm`'s existing
  `grams > 0` guard shows `errorInvalidQuantity` for it.
- **`BaseDoubleTextField`**, used by the add-a-new-food form, binds a `Double` through
  `NumberFormatter.decimal` — a shared static with `numberStyle = .decimal` and
  `zeroSymbol = ""`, so an empty field reads as zero and a zero renders as empty. Being a
  `TextField(value:formatter:)`, it commits on end-editing rather than per keystroke. Its unit
  suffix is an explicit `unit: String` parameter, so energy and calorie fields are labelled
  correctly instead of defaulting to grams.

### 4.4 Writing and rescaling

`SaveFoodConsumedUseCase` scales the catalogue item's per-100 g values by `grams / 100`. It
scales `calories` **separately** from the rest, because `caloriesPerHundredGrams` is fractional
and folding it into `Macros.scaled` would round it twice — this is one of the few places in the
codebase carrying an explanatory comment, and it is there for a reason.

`UpdateFoodConsumedUseCase` scales the *entry's own* stored values by `newWeight / food.weight`
and never consults the catalogue. Why is [ADR 0016](adr/0016-logged-entries-rescale-from-their-own-stored-values.md).

`foodConsumed` stores `calories_per_hundred_grams` alongside the absolute `calories` — the
entry's own fractional snapshot, set once at logging time and never touched by an edit. Both
paths therefore round a fractional per-100g value exactly once, via
`MacroKit.scaledCalories(caloriesPerHundredGrams:ratio:)`: logging uses `grams / 100` against the
catalogue item's value, editing uses `newWeight / 100` against the entry's own stored value. The
macro `Double` fields are unaffected and keep scaling by `newWeight / food.weight` from their
absolute stored values, since only `calories` was ever rounded to an `Int`. A document written
before this field existed decodes `calories_per_hundred_grams` as missing and
`FoodConsumedDTO.asDomain()` derives it once, from `calories / weight * 100`
(`MacroKit.caloriesPerHundredGrams(calories:weight:)`) — the same one-time approximation the
rounded value always implied, just no longer compounding on every subsequent edit.

Two rules about the fields that are *not* plain scaled `Double`s, both of which iOS gets right by
construction and a second client has to reproduce on purpose:

- **An unknown optional nutrient stays absent through scaling.** `fat_saturated` and `fiber` are
  scaled only when present (`food.fatSaturated.map { $0 * ratio }`); when `nil` they are written
  as absent, never as `0`. `ScaledMacros` does feed `fiber ?? 0` into `Macros.scaled` to satisfy
  `Macros`'s non-optional field, but throws that result away and keeps the optional one. A client
  that coalesces to `0` before scaling irreversibly destroys the "unknown" state that
  [ADR 0032](adr/0032-unknown-optional-nutrient-shown-as-dash-not-zero.md)'s dash depends on — that
  ADR governs display, this is the write path it relies on.
- **`energy_kj` is scaled, never re-derived.** It is multiplied by `grams / 100` when an entry is
  logged and by `newWeight / food.weight` when it is edited, exactly like the other macros, and
  is never recomputed from fat, carbohydrate and protein on the write path. The macro-derived value
  ([ADR 0007](adr/0007-derive-missing-energy-kj-from-macros.md)) is only a *decode-time fallback*
  for a document where `energy_kj` is absent. Re-deriving on every edit would silently change the
  stored value of any food whose label kJ disagrees with the 37/17/17 factors. One consequence to
  know: editing an entry that had no stored `energy_kj` persists the derived-then-scaled value,
  since the decoded domain value is what gets scaled.

### 4.5 The detail screen

`FoodConsumedDetailViewModel` keeps `weight` (the edited value) alongside `savedWeight` (what is
on the server), so `hasWeightChanged` can gate the Save button together with `hasMealTypeChanged`
— `hasChanges` is the union of the two, and `onSave` writes each half only if it moved. `food`
itself is replaced only after a write succeeds (`withScaledWeight`, `withMealTypeId`), never while
the user is editing, which is what keeps repeated edits correct: `scaledMacros` always scales from
the last persisted state, so typing 200 then 150 gives the same result as typing 150 outright.

`onAppear` runs two lookups concurrently: whether the entry is favourited
(`IsFavouriteFoodUseCase`) and whether its catalogue item still exists, via
`loadCatalogueItem()` — which switches on `food.foodItemKind`: `.catalogue` uses
`FetchFoodItemByBarcodeUseCase`, `.external` uses `FetchFoodByBarcodeExternallyUseCase` against
OpenFoodFacts, and `.createdMeal` has none. The catalogue item is needed because favouriting
*adds* a full snapshot and therefore needs a `FoodItemDomain` — `canShowFavouriteButton` is
`isFavourite || catalogueItem != nil`, so the button resolves correctly for OpenFoodFacts entries
too, and only stays hidden for a user's own created meals.

After a successful save the screen shows a checkmark for two seconds via `Task.sleep`, then
clears it. The toolbar button itself is the shared `SaveToolbarButton` (`Components/`): a *Save*
that is disabled until there is something to save and swaps to a green checkmark while the flag is
set. `FoodPortionsManagerView` uses the same component, driven by `showPortionCheckmark` on
`FoodQuantityViewModel`. The flag stays in the view model, not in the component.

The food's name heads both `FoodConsumedDetailView` and `FoodQuantityView`, and it is always
shown in full: it wraps onto as many lines as it needs and is never truncated. Catalogue and
OpenFoodFacts names often carry the brand, variant and pack size, and the cut-off tail is
exactly what tells two similar products apart. The favourite button stays beside the name.

### 4.6 Favourite toggling

Shared between `FoodQuantityViewModel` and `FoodConsumedDetailViewModel` through the
`FavouriteToggling` protocol extension: guard against re-entry, flip optimistically, call
`AddFavouriteFoodUseCase` or `RemoveFavouriteFoodUseCase`, roll the flag back and alert on
failure. See [ADR 0017](adr/0017-optimistic-favourite-toggle-shared-by-protocol-extension.md).

`FoodQuantityViewModel` additionally passes an `onToggled` callback so `AddFoodSheetViewModel`
can keep its in-memory favourites list in step without re-querying.

The two screens also *place* the button identically — inline in a header row alongside the food's
name, in place of the nav bar title, above the quantity/weight content — rather than the earlier
header-less `Section` centred between two `Spacer`s. That sameness is load-bearing rather than
incidental: `FavouriteButton` exists as a component precisely because the button is built twice
([design 0003](design/0003-favourite-foods.md)), so the placement moved on both screens together.

---

## 5. Cross-cutting concerns

**Scope:** `iOS`, except the display-name rule in § 5.3, the palette in § 5.6 and the version gate
in § 5.1, which are `Cross-platform`, and the configuration changes and sheet locking in § 5.1 and the release build
in § 5.2, which are `Android`.

**Read first:** [design 0026](design/0026-minimum-supported-version.md) (the version gate in § 5.1),
[ADR 0036](adr/0036-food-display-name-is-chosen-by-device-language-at-render-time.md)
(which of a food's three names is shown), [ADR 0043](adr/0043-portion-names-are-localized-and-normalized-at-render-time.md)
(how a portion's name is shown), [ADR 0048](adr/0048-portion-names-have-slovak-forms.md)
(the Slovak portion names and the language passed in), [ADR 0050](adr/0050-the-tinted-card-colour-is-opaque.md)
(the tinted card colour in § 5.6),
[ADR 0052](adr/0052-the-android-activity-is-not-recreated-on-rotation-or-theme-change.md) (which Android
configuration changes keep the activity, § 5.1),
[ADR 0053](adr/0053-the-android-release-build-is-shrunk-and-obfuscated-by-r8.md) (R8 in the Android
release build and Crashlytics mapping files, § 5.2),
[ADR 0019](adr/0019-l10n-enum-over-the-string-catalogue.md) (the `L10n` enum over the string catalogue, § 5.3),
[design 0027](design/0027-slovak-localisation.md) (Slovak as the third language, § 5.3),
[design 0007](design/0007-crash-reporting-and-logging.md) (Crashlytics and `Log`, § 5.2),
[ADR 0018](adr/0018-per-feature-error-alerts-with-no-global-handler.md) and
[ADR 0020](adr/0020-alertitem-carries-an-optional-message.md) (per-feature error alerts, § 5.2). Otherwise nothing: no design doc covers error presentation, the `L10n` layer or `Components/` —
those parts have never been designed up front, which is itself worth knowing.
[design 0004](design/0004-shared-macro-calculation-module.md) and
[design 0005](design/0005-meal-window-and-html-entity-decoding.md) cover only the KMP modules the
extensions bridge to.

### 5.1 Application root

`KalorieApp` renders one of three things off `AuthStateObserver.state`: a `LoaderIndicator` while
authentication resolves, the Dashboard once it is `.loaded`, or a full-screen error with a
**Retry** button. Google's `onOpenURL` handler and the account-merge overlay hang off the loaded
branch.

The Dashboard carries `.id(authState.userId)`. That is what guarantees a clean slate when the
signed-in user changes — every view model below is rebuilt rather than re-pointed at another
user's data. This is deliberate; the accepted cost is that any auth transition also discards the
Dashboard's transient state, including the selected day.

On Android, rotation, a window size change and a theme switch do not recreate `MainActivity`
(`android:configChanges`), and `onConfigurationChanged` applies the system bars and the window
background again ([ADR 0052](adr/0052-the-android-activity-is-not-recreated-on-rotation-or-theme-change.md)).
A change of font size, display size or language still recreates it.

The window background that shows before the first frame is resolved from the XML theme before any
composition, so it cannot follow the Compose colour scheme. `window_background` is therefore defined per
night mode (`values/colors.xml`, `values-night/colors.xml`), each equal to the Material 3 background that
Compose paints, so that a cold launch does not flash a different colour. `LaunchWindowThemeTest` compares
both values with the Material 3 defaults. It does not read `kalorieColorScheme()`, so a `background`
overridden there has to be copied into both files and into the test by hand.
`MainActivity.onConfigurationChanged` sets the same background again after a theme switch.

On Android a bottom sheet closes by dragging, by a tap on the scrim and by system back.
`LockableModalBottomSheet` blocks all three while it is locked: Settings while the meal layout is edited,
the account sheet while a sign-in, link or account deletion runs, and the moderator response while it is
sent. A close button, where one is shown, is disabled by its screen. Back needs its own `BackHandler`,
because Material3 1.4.0 calls `onDismissRequest` even when `confirmValueChange` vetoes `hide()`; check this
again after a Material3 upgrade. The account sheet is locked because its operations run in the sheet's
composition scope, so closing it would cancel them. The price is that a sign-in which never returns keeps
the sheet open until the app is closed. The add food and notifications sheets are not locked, so text typed
there is lost on close, and operations launched from their composables are not guarded against closing or
going back. What was tested on a device is in the commit message of the change that added
`LockableModalBottomSheet`.

Firebase App Check is installed before any Firebase service is used: `AppDelegate` calls
`AppCheck.setAppCheckProviderFactory` ahead of `FirebaseApp.configure()` (App Attest in Release, the
debug provider under `#if DEBUG`), and `KalorieApplication.onCreate` installs the factory returned by
`createAppCheckProviderFactory()` (Play Integrity in `src/release`, the debug provider in `src/debug`)
as its first call after `super.onCreate()`.

The root also owns the **version gate** ([design 0026](design/0026-minimum-supported-version.md)).
`AppVersionGate` (iOS `Application/AppVersionGate.swift`, Android
`application/AppVersionGate.kt`) runs `FetchMinimumVersionUseCase` at launch and every time the app
returns to the foreground (iOS `scenePhase == .active`, Android `Lifecycle.Event.ON_START`) and
publishes `isUpdateRequired`, which starts as `false`. While it is `true` the root renders
`UpdateRequiredView` instead of the whole auth switch — loading, error, Dashboard and the merge
overlay alike — so nothing behind it is reachable, and a block that arrives late replaces whatever
is on screen. The view is a title, one sentence and a store button; on Android it draws its own
`Surface` background in the Material colour scheme, which the text colours follow.

What is compared is the marketing version (iOS `CFBundleShortVersionString`, Android `versionName`),
never the build number, component by component as integers with a missing component counting as 0.
`AppVersion` is the failable value type that does it on both platforms; both read the cases in
`fixtures/app-version-comparison.json` ([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)).
Components are 64-bit on both sides: Swift `Int`, Kotlin `Long` — a 32-bit parse on Android once
disagreed with iOS about `3000000000`, which the fixture now pins.

The gate **fails open**: a missing document, a missing or mistyped field, a version string that does
not parse, or a current version that does not parse all mean "no minimum". A failed read (network,
permission) is logged and leaves `isUpdateRequired` unchanged, so a blocked client stays blocked
until a read succeeds. Raising or lowering the minimum is a console edit with a runbook in
`docs/SETUP.md`.

### 5.2 Error handling

Two conventions coexist, and the split is intentional:

| Where | Mechanism | Recovery |
|---|---|---|
| Root (auth) | `LoadingState.error(Error?)` rendered as a screen | Retry button |
| Every feature | `@Published var alertItem: AlertItem?` + `.promptAlert(item:)` (Android: `PromptAlert(item)`) | Dismiss only |
| The first load of the body weight history | `LoadingState.error` rendered as an error card | Retry button |

[ADR 0018](adr/0018-per-feature-error-alerts-with-no-global-handler.md) records why there is no
global handler. In practice a feature's `catch` does one of three things:

- **switch over a typed error enum** and pick a specific message — `CreateFoodItemError` and
  `CreateMealTypeError` are the two use cases that make this possible;
- **collapse to `L10n.Common.errorUnknown`** — the common case;
- **swallow with `try?`** — about seventy occurrences in `iOS/Kalorie`, a quarter of them lenient
  decoding in `DailyGoalsDTO`; among use-case calls it marks optional enrichment such as
  `(try? await fetchFoodItemByBarcode(...)) ?? []` in `NotificationsViewModel` and the moderation view models, or
  `try? await fetchMealTypes()` in `FoodConsumedDetailViewModel`.

`LoadingState<T>` is the shared state enum (`idle`, `loading`, `loaded(T)`, `error(Error?)`),
with a `LoadingState<Void>.loaded` convenience for the many screens whose success carries no
value. Features use `.idle` / `.loading` / `.loaded`; the error case is used only by the auth root
and by the body weight history, whose failed first load replaces the list with a retry card.

`View.loader(_:)` is the shared busy indicator — a `LoaderIndicator` overlay plus
`allowsHitTesting(!isLoading)`, so a loading screen is inert. It is only for the first load of a
screen: a pull to refresh must not toggle it, because the overlay fights the system refresh control and
the list does not spring back, so `onRefresh` reloads without touching `state`.

There is one spinner, `AccentProgressView` (`Components/`, a UIKit `UIActivityIndicatorView` in the accent
colour). `LoaderIndicator` is that spinner on a 50 pt card, and `.loader(_:)` is the card as an overlay.
A small inline spinner uses `AccentProgressView` directly, never a SwiftUI `ProgressView()`, which is grey.

`Log` (`Core/Utils/Log.swift`) wraps Crashlytics and OSLog behind `Log.error` / `Log.warning`,
categorised via `Constants.LogCategory`. Most `catch` blocks that don't present an alert still
log through it, so a caught error in a release build reaches Crashlytics even when nothing is
shown on screen.

The Android release build is shrunk and obfuscated by R8, and the Crashlytics plugin uploads the
mapping file that deobfuscates its stack traces
([ADR 0053](adr/0053-the-android-release-build-is-shrunk-and-obfuscated-by-r8.md)).

### 5.3 Localization

One `Localizable.xcstrings` catalogue, source language `cs`, with `en` and `sk` alongside — generated
(see below) and reached exclusively through the hand-written `L10n` enum, per
[ADR 0019](adr/0019-l10n-enum-over-the-string-catalogue.md). A second catalogue,
`InfoPlist.xcstrings`, covers `Info.plist` keys the OS reads directly and that `L10n` cannot
reach — today just `NSCameraUsageDescription`, matched by key name rather than by going through
`L10n`.

**Cross-platform:** the single source of truth for both clients is `localisation/strings.json` —
`{ "<key>": { "cs": "…", "en": "…", "sk": "…" } }`, edited by hand or by AI. `scripts/generate-strings.js`
writes `Localizable.xcstrings` and Android's `values-cs/strings.xml` (`cs`), `values-sk/strings.xml`
(`sk`) and `values/strings.xml` (`en`, the default for any other device language) from it; **none of the
four is edited by hand**, and Xcode's own string extraction is off
(`SWIFT_EMIT_LOC_STRINGS = NO` on the app target) so a build cannot rewrite the generated catalogue.
A key therefore has the same name on both platforms whether or not the Android screen using it exists
yet, and a string only Android needs is still added to the source. Placeholders are written iOS-style
(`%@` for a string, `%lld` for an integer) and kept verbatim in the catalogue; the Android output
converts them to positional `%1$s` / `%1$d`. Keys must match `[a-z][A-Za-z0-9_]*` (an Android resource
name), and the generator fails on a key missing `cs`, `en` or `sk`, an unknown language, an empty
text, or leading or trailing whitespace Android would drop. Plurals and per-device variations are not
supported; the first string that needs one has to extend the generator. In `scripts/`, `npm run
generate-strings` writes the files and `npm run check-strings` fails when any of them is stale — CI
runs the latter.

A literal percent sign is written `%%`; the generator rejects a lone `%`. The catalogue keeps `%%`, so iOS has to
load such a string through `String(format:)`, with or without arguments. Android gets a single `%` in a string
without placeholders; one with placeholders keeps `%%` for `stringResource` to format. Bold is written
`**text**`, and neither client renders it on its own: the generator copies the asterisks through, so every call
site of such a string renders them itself — iOS with `AttributedString(markdown:)` (`L10n.Goals.errorPercentSum`),
Android with `boldMarkedText` (`DailyGoalsView.kt`, which moves to `components/` once a second screen needs it).

**Tone of the copy:** Czech (`cs`) and Slovak (`sk`) address the user informally (*tykání* / *tykanie*) everywhere —
"Chceš smazat…?", "Zkus to znovu", "Nesnědl/a" — never formally (*vykání*). Gender-neutral forms are written
with a slash ("přihlášen/a", "zjedol/a"). English uses "you" and needs no distinction. A new or edited string
follows this in both languages. `scripts/lib/localisation.test.js`, run by CI, fails on a formal pronoun or a word
ending in *-te* in the `cs` / `sk` texts of `strings.json` and `InfoPlist.xcstrings`; a word that does not address
the user goes into its allowlist. It catches the common forms, not every one, and does not read the web pages in
`backend/hosting`.

One thing about the app is Czech-first in a way neither catalogue covers:

- `BilingualNamed.displayName` (TextKit `displayName`) returns the first non-blank name in the order
  `cs` → `czName`, `skName`, `engName`; `sk` → `skName`, `czName`, `engName`; any other language →
  `engName`, `czName`, `skName` ([design 0034](design/0034-slovak-catalogue-names.md)). A catalogue item
  has all three names, so the fallback serves only a pending submission, the user's copies of it and a
  logged created meal, which carry the name in one language. This is data-level
  localisation — the food's own names — and it is independent of both string catalogues.
  **Cross-platform**, unlike the rest of this section: the render-time choice and its language-only
  (not region) matching are recorded in
  [ADR 0036](adr/0036-food-display-name-is-chosen-by-device-language-at-render-time.md). It is
  resolved at render time and never stored.
- A portion's single free-text `name` is passed through `TextKit`'s `localizedPortionName(name, languageCode)`
  when displayed: a closed cs/sk/en vocabulary (`1 porce` / `1 porcia` / `1 serving`, `1 lžíce` / `1 lyžica` / `1 tbsp`, …)
  rendered as "count + unit", and anything else shown as typed with its first letter uppercased.
  **Cross-platform**, recorded in
  [ADR 0043](adr/0043-portion-names-are-localized-and-normalized-at-render-time.md), with the Slovak
  forms and the `languageCode` parameter added by [ADR 0048](adr/0048-portion-names-have-slovak-forms.md). Also never stored.

Numbers and units go through `Double.formattedGrams(fractionDigits:)`
(`Core/Extensions/Double+Extension.swift`), a locale-aware helper that replaced seventeen
hardcoded `String(format: "%.1f g", …)` call sites across five files — the decimal separator now
follows the device locale, including the Czech comma.

### 5.4 Components

`Components/` holds about forty-five shared view types (plus `Helpers/`). The groups below name the
original core of it, not every file; the later additions — `PrimaryButton`, `HintCard`, `PromptCard`,
`GoalRingView`, `BadgeButton`, `ButtonSectionHeader`, the food photo views, the portion draft rows, the
nutrition label scanner views and the illustrations — are described in the sections of the features they
serve:

- **`Base*`** — generic primitives with no domain knowledge: `BaseButton`, `BaseImage`
  (+ `Helpers/BaseImageName`, an enum of the SF Symbol / asset names in use),
  `BaseDoubleTextField`, `FloatingLabelTextField` (text input with a floating label and an
  optional hint / warning / error message; takes an external `FocusState` binding or owns its own).
- **Spinner** — `AccentProgressView`, the one busy spinner of the app (§ 5.2).
- **Domain views** — `FoodItemRow` (a catalogue item plus its favourite heart), `FoodConsumedView`
  (a logged entry: name over weight, calories on the trailing edge), `MacroDonutView`, `FavouriteButton`,
  `DismissToolbarItem`.

Most of them carry a `#Preview`, which is where most of the project's sample `FoodItemDomain`
values live; fourteen do not (wrappers, modifiers and UIKit bridges among them).

**Badges are exempt from the minimum hit area.** The small badges layered over a Dashboard circle (the
weight badge and the goal "i" badge, `BadgeButton` at 28 pt) are tapped at their visual size. Neither the
44 × 44 pt (iOS) nor the 48 × 48 dp (Android) minimum is applied to them, and the figures in designs
0028 and 0030 are not a requirement to satisfy. A tap that misses a badge reaches the circle beneath it,
which is acceptable. Do not report the small hit area as a defect.

`FoodConsumedView` lives in `FoodConsumedView.swift`, matching the project's own
`[Feature][Type].swift` rule.

**Section spacing on iOS is 20 on every screen.** Every `List` and `Form` applies
`appSectionSpacing()` (`Core/Extensions/View+SectionSpacing.swift`), including the gap between two
`PrimaryButton`s in their own sections. The same modifier replaces the list's default top content
margin with `Constants.Layout.topContentSpacing` (8), the gap between the navigation bar and the first
object; a screen that is not a list uses the constant directly. A header with a button is
`ButtonSectionHeader`, which draws the button as an overlay of the title, so the taller button does not
change the header's height and the section is spaced like one with a plain title. Its button is a
28 pt `BadgeButton`. A section header
keeps the system header's top inset, about 10 pt on top of the section spacing. Only a header that is
the first object of its list applies `appFirstSectionHeader()`, which drops that inset; without it the
screen starts 10 pt lower than the others. The portions header is first only on a food form with no
rejection reason above it, which the caller states with `startsList`. The section holding a
`HintCard` takes `hintCardSectionSpacing()` (16), so the gap above
the card equals the one between the add sheet's mode picker and the search field
([design 0029](design/0029-catalogue-contribution-hint.md)). The only other spacing value is `.listSectionSpacing(0)` on the
portions' `+` button section (§ 4.2); the section that follows it in `FoodItemFormSections` applies
`appSectionSpacing()` itself to restore the gap. Android keeps its own rhythm in `SectionStack`
([Android/CLAUDE.md](../Android/CLAUDE.md)); the two values are not meant to match.

### 5.5 Extensions

`Core/Extensions/` is thirteen files of small, mostly single-purpose helpers. Five carry real
behaviour and are worth knowing about before adding another:

- `Date+Extension` — `minutesSinceMidnight` (the bridge into `MealKit`, see
  [ADR 0014](adr/0014-meal-assignment-by-time-of-day-only.md)), `formatCacheKey(with:)` (the
  Dashboard's cache-key builder — locale-independent via a cached `en_US_POSIX` formatter per
  format string), and the `withAddedMinutes` arithmetic the Settings sheet uses.
- `String+Extension` — HTML entity decoding, delegating to `TextKit`.
- `Double+Extension` — `formattedGrams`, the locale-aware gram formatter every screen goes
  through (see § 5.3).
- `View+Loader` — `View.loader(_:)`, the shared busy indicator every screen overlays (see § 5.2).
- `View+SectionSpacing` — `appSectionSpacing()`, the shared section and top spacing every iOS list
  applies (see § 5.4).

The rest (`Int`, `TimeInterval`, `NumberFormatter`, `UIWindowScene`, `ProcessInfo`,
`View+BottomPinnedButtons`, `View+DynamicTypeLimit`, `View+KeyboardDone`) each serve a single narrow
purpose.

### 5.6 Colours

**Scope:** `Cross-platform` for the palette and where it lives; `iOS` / `Android` for the mechanism.

Every colour the app draws comes from one place per platform, under the same names. A view never
writes a literal hue (`.red`, `.blue`, `Color(0xFF…)`) or a hex value; it asks for the role. White,
black and `.clear` are the only literals, for content on the accent or on a filled colour: black is the content
colour on `warning` (the alcoholic drink hint, the daily goal section for a goal outside the recommended range),
in light and dark mode alike.

| Role | iOS (`Assets.xcassets` colour set) | Android (`AppColors`, backed by `res/values/colors.xml`) |
|---|---|---|
| Brand accent, `#1B7F6B` green | `AccentColor` — the app's tint | `accent` — `primary` of the Material colour scheme |
| Tinted card, `#E4F0ED` light, `#1C302D` dark | `AccentSecondaryColor` | `accentSecondary` |
| Prompt card text field | the system's `secondarySystemGroupedBackground` | `secondaryGroupedBackground`, the same values |
| Macros | `Protein`, `Carbs`, `Fat` | `protein`, `carbs`, `fat` |
| Status | `Success`, `Hint`, `Warning`, `Error` | `success`, `hint`, `warning`, `error` |
| Favourite heart, barcode collision | `Favourite`, `Collision` | none — the heart is `error`, the collision note the Material scheme's `tertiary` |

- **The tinted card colour is opaque**, so a card looks the same on a screen, on a sheet and over a dimmed
  screen. It is never a translucent accent
  ([ADR 0050](adr/0050-the-tinted-card-colour-is-opaque.md)).
- **The accent is green, not the system blue.** The app icon, the launcher icon, the FAB, the
  selected segment and every prominent button follow it. It is one value for light and dark mode.
- **iOS** reads the colour sets through Xcode's generated asset symbols
  (`ASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS`), so a call site writes
  `Color.protein`, and a missing colour set is a compile error, not a runtime fallback. Dark
  variants live in the colour set's *Dark* appearance.
- **Android** reads them through `AppColors` (`components/AppColors.kt`), a `@Composable` getter
  per role over `colorResource`. Dark variants live in `res/values-night/colors.xml`, and a role
  missing there falls back to the light value, as on iOS. `KalorieApp` follows the system setting
  (`isSystemInDarkTheme()` → `darkColorScheme` / `lightColorScheme`, both with
  `primary = AppColors.accent` and `onPrimary = Color.White`),
  and `MainActivity` calls `enableEdgeToEdge()`. Material's own roles (`surface`,
  `onSurfaceVariant`, …) still come from `MaterialTheme.colorScheme`, not from `AppColors`.

A new colour is a new role on both platforms at once, with the same name and a dark variant where
the light one does not read on a dark background.

---

## 6. Authentication

**Scope:** `Backend` for the security rules' dependence on `request.auth.uid` (see § 1.6);
`Cross-platform` for the anonymous-first identity model and the merge algorithm; `iOS` for the
provider adapters, the on-disk snapshot format and the account screen.

**Read first:** [design 0001](design/0001-user-authentication.md) (anonymous-first identity,
Apple sign-in, the merge algorithm), [design 0002](design/0002-google-sign-in.md) (Google as a
second provider, identity collisions), [design 0025](design/0025-linking-a-second-sign-in-provider.md)
(linking the second provider, Apple on Android), [ADR 0045](adr/0045-signed-in-users-may-link-the-other-provider.md),
[ADR 0001](adr/0001-anonymous-firebase-auth-as-device-identity.md),
[ADR 0002](adr/0002-merge-anonymous-data-before-switching-accounts.md),
[ADR 0003](adr/0003-separate-auth-command-provider.md),
[ADR 0004](adr/0004-migrate-usecase-exposes-two-methods.md),
[ADR 0005](adr/0005-no-shared-sign-in-provider-abstraction.md),
[ADR 0006](adr/0006-google-sign-in-identity-collisions.md), [design 0015](design/0015-account-deletion-web-page.md)
(the account-deletion web page Google Play requires, beside § 6.3). Designs 0001 and 0002 are frozen at
2026-08-07/08 and predate two things this section covers: the
re-auth guard in front of account deletion (§ 6.3) and the `Log.warning`/`Log.error` calls in `try?`
branches (§ 6.4). Design 0025 later covers only which
provider re-authenticates and the Apple token revocation.

### 6.1 Reading vs. mutating auth state

`AuthProviderProtocol` (`AuthProvider.swift`) is read-only, everything on it derived straight from
`Auth.auth().currentUser`. `AuthCommandProviderProtocol` (`AuthCommandProvider.swift`) holds every
mutation: `link`, `signIn`, `reauthenticate`, `signOut`, `updateDisplayName`,
`deleteCurrentUser`, `revokeAppleToken`. The split exists so the persistence use cases that only ever need a
`userId` keep depending on the narrow read-only protocol instead of carrying auth mutations they
never call — see [ADR 0003](adr/0003-separate-auth-command-provider.md).

`linkedProviderKinds` maps every entry of `providerData` (`"apple.com"` / `"google.com"`) to an
`AuthProviderKind`, so an account can carry both providers
([design 0025](design/0025-linking-a-second-sign-in-provider.md)). `currentSessionProviderKind()`
returns the provider the current session was signed in with, read from the ID token's
`signInProvider`.

Each provider gets its own sign-in adapter with no shared protocol above them:
`AppleSignInProvider` wraps a delegate-driven `ASAuthorizationController`, generating and hashing
its own nonce via `NonceGenerator`; `GoogleSignInProvider` wraps `GIDSignIn`, resolving the client
ID from `FirebaseApp.app()?.options.clientID` rather than duplicating it in `Info.plist`. Per
[ADR 0005](adr/0005-no-shared-sign-in-provider-abstraction.md) the only shared seam is the
`AuthCredential` both results carry. Both adapters are `@MainActor`, since
both need a live presenting window; on `GoogleSignInProvider` that inference extends to the whole
struct including its synthesized initializer, which is why the initializer is marked `nonisolated`
by hand on both it and its `Fake` — an implementation detail design 0002's Outcome section flags as
unanticipated. `GoogleSessionProvider.clearSession()` is the third small wrapper here: a one-method
protocol over `GIDSignIn.sharedInstance.signOut()`, used only by `SignOutUseCase` (§ 6.2) because
Firebase forgetting the user does not make the Google SDK forget its cached session, and design
0002 requires that signing out actually offers the account chooser again.

`ReauthenticateUseCase`, added 2026-09-01 and not covered by designs 0001 and 0002 (design 0025
describes its provider choice), also uses
the two adapters: it re-runs the provider of the current session (`currentSessionProviderKind()`,
or the only linked provider when the session provider is not linked), then feeds the resulting credential to `authCommandProvider.reauthenticate(with:)`. See
§ 6.3 for why it exists.

### 6.2 Anonymous-first identity and the merge

Every install signs in anonymously on first launch and keeps that account as its identity for as
long as the user stays signed out — `AuthStateObserver` calls `Auth.auth().signInAnonymously`
whenever the auth-state listener reports no user. This is the identity model
[ADR 0001](adr/0001-anonymous-firebase-auth-as-device-identity.md) chose over a client-generated
identifier: only a Firebase UID is verifiable by `request.auth.uid` in the security rules (§ 1.6),
so it is what makes owner-only rules possible at all.

On Android the anonymous identity does not survive an uninstall or a move to a new phone, unlike the
Keychain on iOS. Auto Backup does not bring it back either: `firebase-auth` stores the user encrypted
with an Android Keystore key, and Keystore keys are neither backed up nor transferred. After a restore
the stored user cannot be decrypted, so `AuthStateObserver` starts a new anonymous account. An
Android user's data stays reachable only if they signed in before losing the old install. The backup rules are therefore left at the platform default.

Signing in goes through `LinkOrMergeCredentialUseCase`, which is provider-agnostic — it takes a
bare `AuthCredential`, never an `ASAuthorization` or a Google type — and tries `link()` first. Three
outcomes, all from [ADR 0006](adr/0006-google-sign-in-identity-collisions.md):

- **Succeeds** — the anonymous account is upgraded in place, same UID, nothing to migrate.
- **`credentialAlreadyInUse`** — the credential already belongs to another Firebase account (the
  normal case on a second device). Handled by migrating, below. The abandoned anonymous account
  cannot be deleted from the client, so the migration writes a `mergedAnonymousAccounts/{sourceUid}`
  marker under the *target* user, the only one it can still write to after signing in.
  `scripts/cleanup-merged-anonymous-accounts.js` deletes the marked accounts (dry run by default), wiping their data the way
  an account deletion does (§ 6.3): submissions and `submissionPhotos` are deleted, `foodItemReports` and `photoSuggestions`
  are anonymised and the suggested photo files stay.
- **`emailAlreadyInUse`** — the credential's e-mail belongs to an account reached through the
  *other* provider. `LinkOrMergeCredentialUseCase` throws
  `LinkOrMergeCredentialError.accountExistsWithAnotherProvider`, which `AccountViewModel` catches
  by name to show a "sign in with Apple instead" alert rather than the generic sign-in failure.
  There is deliberately no "proceed with Google anyway" option — seeing this error at all depends
  on the Firebase project staying on *one account per email address*; the alternative setting
  removes the error and makes the next case (below) the unconditional behaviour instead.
- **Anything else that links cleanly** — an e-mail mismatch (common with Apple's private relay
  address) reaches no error path at all and silently produces a second, unrelated account. Case 3
  in ADR 0006's table; accepted as undetectable rather than mitigated.

The migrate path is `MigrateAnonymousDataUseCase`, one type with two methods rather than a single
`callAsFunction` — see [ADR 0004](adr/0004-migrate-usecase-exposes-two-methods.md) for why the
convention is deviated from here. `migrate(fromAnonymousUserId:credential:)` is the live path: it
loads `foodConsumed`, the favourites of `stats/favourites` (recommendations are left behind, the
target account has its own), `myCreatedMeals`, `foodItemPortions`, `bodyWeights` and
`settings/app` and `settings/goals` for the anonymous user concurrently via `async let`, writes the result to disk as a `PendingMergeSnapshot` *before* calling
`authCommandProvider.signIn(with:)`, then replays the snapshot under the new UID and deletes it.
The disk write has to come first: the moment `signIn` succeeds, owner-only security rules mean the
client can no longer read the anonymous account's data, so anything not already captured is
unreachable — [ADR 0002](adr/0002-merge-anonymous-data-before-switching-accounts.md) is the record
of why this ordering is the non-obvious part. The replay (`writeAndCleanup`) is idempotent because
every document keeps its original id through `batchSetAsync`, so resuming after a crash overwrites
rather than duplicates (§ 1.5 covers `batchSetAsync`'s own chunking behaviour, which this use case
is explicitly designed to tolerate). Meal types are never merged — their historical ids collided
across accounts — so the signed-in account's own layout always wins.

Body weights follow the same "the account wins" rule, but their ids are day keys, which collide, so
a blind replay would overwrite the account's own weight. `writeAndCleanup` therefore reads the target
account's `bodyWeights` first and writes only the anonymous days it does not have; `settings/app` is
written only if the account has none, and `settings/goals` follows the same rule on its own. A resumed
replay skips what already landed, so it stays idempotent without extra state. `PendingMergeSnapshot`
gained `bodyWeights`, `appSettings` and `dailyGoals` and
must decode a snapshot written before them as empty / `nil` (`decodeIfPresent`): an undecodable
snapshot stays on disk forever (below), so a strict decode would strand that user's merge for good.

`resumeIfNeeded()` is the crash-recovery path, called once per launch from
`AuthStateObserver.resumePendingMergeOnce` and guarded by `hasAttemptedPendingMergeResume`: without
that guard, the `signIn(with:)` call inside `migrate` would re-trigger the very same auth-state
listener that calls `resumeIfNeeded`, running the resume concurrently with the migrate that is
still in flight. On resume, a snapshot whose `sourceAnonymousUserId` still matches the current user
means the app crashed before `signIn` ever completed, so the snapshot is simply deleted; otherwise
`writeAndCleanup` runs exactly as it would from the live path. `SignOutUseCase` and
`DeleteAccountUseCase` delete any snapshot before signing out or deleting the account, for a
mirror-image reason: both immediately leave the app on a fresh anonymous UID, and a snapshot
destined for the *previous* account would otherwise be resumed against it on the next launch.
`DeleteAccountUseCase` does it right after the recent-login guard and before any data is wiped,
also on the `skipDataWipe` retry, so a rejected or failed attempt leaves the account intact. A
failure to delete the snapshot itself is thrown, not logged and skipped: the account is gone right
after, the next launch runs on a new anonymous UID, and `resumeIfNeeded` treats any UID other than
`sourceAnonymousUserId` as a merge to finish, so it would write the deleted user's anonymous data
into the fresh account.

A snapshot that cannot be read — `PendingMergeSnapshotStore.load()` throws on both platforms — is
deliberately left in place: `resumePendingMergeOnce` logs the error and launch continues, every
launch. Deleting it would be irreversible, and `load()` also throws on a transient I/O error (on iOS
a background launch before the first unlock, under data protection), where the file is fine. Writes
are atomic, and the snapshot decodes the same DTOs every Firestore read does. A field a release adds
to those DTOs is missing from a snapshot written by the previous release, which no backfill can reach, so
`load()` fills `sk_name` (the Slovak, then Czech, then English name) into the snapshot's documents before
decoding; a later required field needs the same treatment. The file does not linger for good: sign-out
and account deletion delete it without loading it, and the next live `migrate` overwrites it. There is no UI for it, since
the anonymous account's data is unreachable from the client and the user could do nothing about it.

`AuthStateObserver.isMerging` is a counter (`activeMergeCount`), not a plain `Bool`, because two
independent call sites raise it concurrently — this resume, and the live merge
`AccountViewModel.onSignInWithAppleTapped` / `onSignInWithGoogleTapped` start via the same
`MergeStatusReporting` protocol — and whichever finishes first must not tear down the overlay while
the other is still running. `KalorieApp` (§ 5.1) shows the merge overlay and disables hit-testing
off this flag.

### 6.3 The account screen and deleting an account

`AccountConfigurator.createView()` shares one `AuthCommandProvider` and one `PendingMergeSnapshotStore`
among the account use cases. `AccountViewModel.State` is `idle` / `linking`
/ `deletingAccount`, driving the same `View.loader(_:)` overlay every other feature uses (§ 5.2).

On a signed-in account the screen shows the display name with an info button. Its popover holds one tile per
provider: a linked one carries a check mark, a missing one a *Link* pill that links it.

Both sign-in handlers filter user cancellation before it reaches the generic alert path —
`ASAuthorizationError.canceled` for Apple, `GIDSignInError.canceled` for Google — matching design
0002's note that an unfiltered cancellation looks like a spurious failure every time the sheet is
dismissed.

On an account with Apple linked, `DeleteAccountUseCase` first re-authenticates with Apple, because
revocation needs a fresh authorization code (Android: access token); it skips the age check below, and
revokes the token after the wipe, before deleting the Auth user. A failed revocation is only logged.

On any other account, `DeleteAccountUseCase.callAsFunction(skipDataWipe:)` checks `authProvider.currentAuthenticationDate()` — the `auth_time` of a force-refreshed ID token,
the value the server judges `requiresRecentLogin` by; `metadata.lastSignInDate` is not updated by a
reauthentication, so the guard kept firing after the user signed in again — against
`Constants.Auth.recentLoginThreshold` (4 minutes) **before** touching Firestore, and throws
`DeleteAccountError.requiresRecentLogin(dataAlreadyDeleted: false)` immediately if the session is
stale — this upfront guard is finding **A1-2**, fixed: previously the same failure was discovered
only after `wipeFirestoreData` had already run, by `authCommandProvider.deleteCurrentUser()`
itself throwing `requiresRecentLogin`. That second path still exists as a fallback for the race
where the session goes stale between the check and the call, and is distinguished by
`dataAlreadyDeleted: true` so `AccountViewModel.performDelete` knows whether a retry needs to wipe
Firestore again. The wipe itself deletes `mealTypes`, `foodConsumed`,
`myCreatedMeals`, `foodItemPortions`, `bodyWeights`, the `settings/app`, `settings/goals`, `stats/foodFrequency` and `stats/favourites` documents, the user's own `foodItemSubmissions` documents (found by `submitted_by`) and the
`submissionPhotos/{uid}/` folder. The user's `foodItemReports` and `photoSuggestions` tickets are **anonymised, not deleted**
(`anonymiseAsync` per ticket found by `reported_by` / `suggested_by`): the maintainer's record of what changed in the catalogue stays, a pending photo
and its file stay and can still be approved, and only the link to the account goes. If an anonymisation fails, the Auth user is not deleted so the deletion can be retried. The `mergedAnonymousAccounts` markers are deliberately kept: they carry no personal data and let
the cleanup script still find the abandoned anonymous accounts after the target account is gone. The `users` profile document goes last — the profile delete
alone is wrapped in `Log.error` rather than rethrown, since a stray profile document left behind is
not the kind of correctness problem an orphaned collection would be.

`AccountViewModel.onReauthenticateConfirmed` is what turns the guard into a usable flow: confirmed from
the re-authentication alert, it calls `ReauthenticateUseCase` (§ 6.1) and on success calls `performDelete()` again with
`isDataAlreadyWiped` carried over from the first attempt. Designs 0001 and 0002 do not describe any of
this, and design 0025 only the provider it re-authenticates with;
it was added afterward specifically to close the gap the guard above exposes.

### 6.4 What error handling does differently here

This area's `catch` blocks join § 5.2's typed-error-switch category rather than inventing a new
convention: `LinkOrMergeCredentialError.accountExistsWithAnotherProvider` and
`DeleteAccountError.requiresRecentLogin(dataAlreadyDeleted:)` sit alongside `CreateFoodItemError`
and `CreateMealTypeError` as the enums a view model switches over by case rather than collapsing to
`L10n.Common.errorUnknown`.

What is specific to auth is where `Log.warning` / `Log.error` sit inside `try?`-shaped code —
finding **A5-2**, fixed. `FillEmptyProfileUseCase`, which both sign-in use cases and both link
use cases call, wraps `updateDisplayName` and the profile `setAsync` in their own `do/catch` that only logs: a
failed profile write must not fail the sign-in it is attached to, but before this fix the failure
was invisible even in Crashlytics. `AuthStateObserver.resumePendingMergeOnce` logs the same way
around `resumeIfNeeded()` — a failed crash-recovery merge must not block app launch, but it must
not vanish silently either.

---

## 7. Catalogue moderation

**Scope:** `Backend` for the claim and the rules it gates; `Cross-platform` for the submission
lifecycle and the log-before-approval behaviour; `iOS` for the panel.

**Read first:** [design 0009](design/0009-catalogue-moderation.md) (the whole flow, the two
identities a submission carries, and the alternatives rejected),
[ADR 0027](adr/0027-catalogue-writes-require-a-maintainer-claim.md) (the claim decision and why it
supersedes [ADR 0011](adr/0011-foodItems-writable-by-any-authenticated-client.md)),
[ADR 0028](adr/0028-foodItemSubmissions-update-rule-validates-the-maintainer-branch.md) (the
maintainer `update` branch narrowed to what the reject path actually writes),
[ADR 0029](adr/0029-submitted-at-guards-foodItemSubmissions-concurrency.md) (`submitted_at` as an
optimistic-concurrency token against a submission edited while under review),
[design 0010](design/0010-nutrition-label-photo-prefill.md) (the camera pre-fill on all three
`FoodItemFormFields` screens — § 7.5), [design 0011](design/0011-food-measure-grams-or-millilitres.md)
(the parser setting a submission's measure from the label it read),
[design 0012](design/0012-report-incorrect-catalogue-data.md) (the report flow — § 7.6 — and why it
is a signal collection, not a second write path into `foodItems`). § 1.2/1.4/1.6 cover the
collection shape and rules; § 2.6 covers where this replaces the old direct-write path.
[ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md) covers the
validation fixture the submission and approval paths share with the rules.

### 7.1 What exists

Nine submission/moderation use cases plus the ticket ones (reports, photo suggestions, notifications — § 7.6, § 7.7). Most take
`FirestoreDataProviderProtocol` and `AuthProviderProtocol`; `FetchMaintainerClaimUseCase` (§ 7.7) takes no data
provider and `FetchHasPendingNotificationsUseCase` takes no auth provider:

| Use case | Does |
|---|---|
| `SubmitFoodItemUseCase` | validates, checks the barcode isn't already in `foodItems`, writes a `pending` submission |
| `FetchMySubmissionsUseCase` | the author's own submissions, for the fourth `displayedResults` list (§ 2.2) |
| `UpdateMySubmissionUseCase` | resubmits a rejected submission under its existing id, resetting `status` to `pending` |
| `DeleteMySubmissionUseCase` | the author withdraws a pending or rejected submission |
| `FetchPendingSubmissionsUseCase` | the maintainer's queue |
| `ApproveSubmissionUseCase` | re-reads the submission to guard against a concurrent edit (ADR 0029), calls `CreateFoodItemUseCase` (§ 2.6), then deletes the submission |
| `RejectSubmissionUseCase` | overwrites the submission with `status: rejected` and a reason — `setAsync` replaces, so every other field is resent unchanged; a denied write is re-read to tell "already resolved" apart from "resubmitted since review" (ADR 0029) |
| `UpdateFoodItemUseCase` | the maintainer's correction of an existing `foodItems` entry; same `FoodItemValidation`, no existence check |
| `FetchMaintainerClaimUseCase` | reads the `maintainer` custom claim through `AuthProviderProtocol.maintainerClaim`, cached (§ 7.7) |
| `SubmitFoodItemReportUseCase` | validates the reason, writes a new pending ticket under a generated id with the app `locale` (§ 7.6) |
| `FetchMyFoodItemReportUseCase` | the caller's **pending** report for one barcode (equality query, limit 1) — the *already reported* check |
| `FetchFoodItemReportsUseCase` | the maintainer's queue: pending reports, newest first, no page limit |
| `ResolveFoodItemReportUseCase` | the maintainer resolves one report with a status and a mandatory response; replaces the old delete |
| `TicketResolutionWriter` | shared by the three resolving use cases: validates the response (trimmed, non-empty, ≤ 1000 UTF-16 units) and writes `status`, `response`, `resolved_at`, `hidden: false` |
| `SubmitPhotoSuggestionUseCase`, `FetchMyPhotoSuggestionUseCase`, `FetchPhotoSuggestionsUseCase`, `ApprovePhotoSuggestionUseCase`, `RejectPhotoSuggestionUseCase` | the photo-ticket equivalents (§ 7.7) |
| `FetchUserNotificationsUseCase`, `MarkUserNotificationSeenUseCase`, `HideUserNotificationUseCase`, `WithdrawUserNotificationUseCase` | the author's side of a ticket (§ 7.7) |

### 7.2 The submission flow (AddFoodSheet)

Nothing about *finding* or *logging* a food changes. What changes is where the *add a new food*
form writes: `AddFoodSheetViewModel.onCreateFoodItem` calls `SubmitFoodItemUseCase` for a fresh
submission, or `UpdateMySubmissionUseCase` when `editingSubmissionId` is set (a resubmit). Both
share `FoodItemFormInput.asFoodItemDomain()` and the same `FoodItemSubmissionError` switch for
alerts. On success the sheet shows a one-line confirmation
(`isSubmissionConfirmationVisible`) before dismissing.

A submission needs a product photo ([design 0022](design/0022-food-photos.md)). The form holds it as
`FoodItemFormPhoto` (`none` / `local(Data)` / `remote(URL)`); a picked or captured image is first
reduced by `FoodPhotoProcessing` (square crop, 1080 px, JPEG 0.7, EXIF dropped). Picking the source
(camera with its permission prompt, or the library), processing and the failure alerts live in one
`foodPhotoSource` modifier, which `FoodPhotoPicker` and the photo-suggestion pill (§ 7.7) share. Submit and resubmit share `FoodItemSubmissionWriter`: validate → upload → Firestore write → on
failure delete the just uploaded object, on success delete the replaced one. Approve uploads its own catalogue
copy first, then re-reads the submission, creates the item and deletes the submission with its photo; withdraw
deletes the document and then the photo. A missing photo raises `photoMissing`, a Storage
failure `photoUploadFailed`; both have their own alert instead of the generic one. Approve and the
catalogue editor write `catalogPhotos`, and `DeleteAccountUseCase` lists and deletes the user's
`submissionPhotos` and aborts before deleting the Auth user when that listing fails, so the deletion can be retried.

The user's own submissions are the fourth list folded into `displayedResults` (§ 2.2) and — with an
empty search — their own always-visible section, `mySubmissions`, fetched once in `onAppear`
alongside favourites and created meals. `FoodItemRow.submissionStatus` renders the *pending* /
*rejected* marker. Tapping a **pending** row behaves like any other result (logs it, via the
ordinary quantity screen); tapping a **rejected** row calls `onSelectRejectedSubmission`, which
pre-fills `formInput` from `FoodItemFormInput(submission:)`, shows the rejection reason as a banner, and
routes the next save through `UpdateMySubmissionUseCase` instead of `SubmitFoodItemUseCase`.

Logging a food that points at a pending or rejected submission needs no special case: `foodConsumed`
already carries denormalised nutrition (§ 1.3) and never reads `foodItems` at write time, so
`food_item_id` = the barcode resolves once — or if rejected, never — without the entry itself ever
being wrong.

### 7.3 The panel (Settings)

A `Section` in `SettingsView`, below the *Other* section and hidden while the meal layout is being
edited, rendered only when `SettingsViewModel.isMaintainer` is true —
populated in `onAppear()` from `FetchMaintainerClaimUseCase`, a plain `Bool` with no retry. This is
a **UI gate, not a defence**: the rules in § 1.6 are what actually restrict a write, exactly as
design 0009 requires.

`ModerationConfigurator` assembles the pushed (not sheeted) views, all reached through
`NavigationLink`s inside `SettingsView`'s existing `NavigationStack`, matching how
`MyCreatedMealEditorView` is pushed from a created meal's quantity screen (its pencil button) rather than sheeted. The queue,
the reports screen (§ 7.6) and the photo suggestions screen (§ 7.7) are three sibling `NavigationLink`s in
`SettingsView`'s maintainer section — none nested inside another — since a row of each means something different
and goes somewhere else:

- **`ModerationQueueView`** — `FetchPendingSubmissionsUseCase`'s list, its barcodes checked in a
  batched `FetchFoodItemByBarcodeUseCase` lookup so an already-collided barcode shows a marker
  before the maintainer opens it (an affordance; `ApproveSubmissionUseCase`'s own existence check
  in `CreateFoodItemUseCase` is the actual guard). A toolbar button pushes the catalogue editor.
- **`ModerationReviewView`** — one submission, every field editable via the same
  `FoodItemFormFields` component the *add a new food* form and the editor use (extracted by this
  work to avoid a third copy of a thirteen-field list), *Approve* and *Reject with a reason*. A
  `CreateFoodItemError.itemAlreadyExists` from approval surfaces as
  `L10n.Moderation.errorAlreadyExists` rather than a generic failure.
- **`ModerationCatalogueEditorView`** — search `foodItems` by barcode
  (`FetchFoodItemByBarcodeUseCase`), edit any field including canonical portions, save via
  `UpdateFoodItemUseCase`. This is the correction path [design 0008](design/0008-food-portions.md)
  deferred here, since canonical portions were write-once purely for lack of an `update` rule. Also
  reachable with a barcode already supplied — see § 7.6.
- **`ModerationReportsView`** (§ 7.6) — the report queue, one row per pending ticket.
- **`ModerationPhotoSuggestionsView`** (§ 7.7) — the photo suggestion queue; a row pushes
  `ModerationPhotoSuggestionView`.

### 7.4 What this does not do

Per design 0009's Non-goals: no push notification of the outcome and no `delete` on `foodItems` for
anyone including the maintainer (the packaging photo that was a third non-goal shipped with
[design 0022](design/0022-food-photos.md), § 7.2). The fourth item design
0009 listed here — a report-a-problem channel for an existing catalogue item — is no longer a gap;
see § 7.6.

### 7.5 Pre-filling the form from a photo

[Design 0010](design/0010-nutrition-label-photo-prefill.md), including its *camera-first flow*
and *live scan on both clients* revisions, drives the recognition pipeline from a live camera on all
three screens (`AddFoodSheetView`'s new-item tab, `ModerationReviewView`, `ModerationCatalogueEditorView`;
the editor offers no scan when it is opened from a report).
The pipeline lives in `Core/NutritionLabelRecognition/`: live text items become
`[RecognizedTextLine]`, `NutritionLabelParser` turns the EU-regulation nutrition declaration into a
`NutritionLabelReading` through a multilingual keyword dictionary: row/column
geometry for the table format most labels use, then two fallbacks, a pairing of labels and values in
reading order and, if that finds nothing either, a keyword-position pass (bounded to the text
after a nutrition-section cue, when one is found) for the **linear** format small packages are
legally allowed to use instead — one sentence, no table at all. The fallbacks only run when the
table pass found none of the five macro fields and the text has a nutrition-section cue or a per-100
mention, so a label with no nutrition declaration still fills nothing. `fixtures/nutrition-label-parsing-cases.json` pins `NutritionLabelParser.parse`
on both clients: an OCR line list in, the reading's eleven fields out, read by `NutritionLabelParserTests`
and by the Android port's `NutritionLabelParserTest`
([ADR 0039](adr/0039-swift-only-rules-move-into-kmp-or-share-golden-vectors.md)). The same pass also sets the reading's `measure` — from the per-100
column header if it names `ml` or `g`, else from the linear fallback's own header test, else from
the package-weight unit, else `nil` (the package weight itself is never copied into the form) — and `FoodItemFormInput.applying(_:)` fills the form's
`measure` from it only while the form is still at its `.grams` default, per the same
still-at-default rule as every other field. See
[design 0011](design/0011-food-measure-grams-or-millilitres.md). Only when `SystemLanguageModel.default.availability == .available` does
`FoundationModelExtractor` fill what the parser
left empty (including name and portions), grounded against the OCR text and never overriding a value either pass already found.

**The new-item tab is camera-first.** `AddFoodSheetMode.newItem` opens on a capture prompt, not a
form. A secondary *add manually* button, shown in every camera state, opens the same review form empty
([design 0013](design/0013-catalogue-item-without-barcode.md)). The prompt's state comes from
`CameraAuthorizationProviderProtocol.status` (`Core/Camera/`), a three-state-plus-unsupported
`CameraAccess` read from `AVCaptureDevice.authorizationStatus(for: .video)` and
`DataScannerViewController.isSupported`, refreshed on every `scenePhase` → `.active` transition the
same way § 2.5's barcode scanner already re-checks its own permission. Tapping the prompt opens
`NutritionLabelCameraView` (`Components/`): a full-screen `DataScannerViewController` configured for
`.text()` **and** `.barcode()` (`NutritionLabelScannerRepresentable`, distinct from § 2.5's
barcode-only `DataScannerRepresentable` — the two are never reused for each other's job). Its
coordinator converts each live text item's quad to a `RecognizedTextLine` (`LiveTextItemConversion`,
kept free of VisionKit so it is unit-testable against plain `CGPoint`s) and re-parses on every
update. A 3-second window starts at the first parse that holds a nutrition field and restarts
whenever one holds none; at its end `NutritionLabelReadingMerger` keeps each field only when at
least two parses agree on it, and the result goes through `NutritionLabelPrefilling`, which runs
`FoundationModelExtractor` once over the last update's OCR text before applying it. There is no
still photo and no shutter, the same as on Android (design 0010, *Revision — live scan on both
clients*, which also says why voting per field avoids *Capture*'s objection to multi-frame reads).

The merge rule is one rule for all three screens, decided in design 0010 rather than left as three
different behaviours: a recognised value is written only into a field still at its default
(`FoodItemFormInput.applying(_:)`). `NutritionLabelPrefilling` (`Core/Utils/`, the same
protocol-extension shape as `FavouriteToggling`, § 4.6) is what lets `AddFoodSheetViewModel`,
`ModerationReviewViewModel` and `ModerationCatalogueEditorViewModel` share this without three
copies, including the "nothing recognised" path: the camera stays open and a hint renders inside
`NutritionLabelCameraView` itself (an `.alert` over a `fullScreenCover` never appears), and a
capture whose `recognizedFields` is empty counts as nothing recognised even when a barcode alone
came back. `AddFoodSheetViewModel` additionally tracks whether a capture succeeded and pushes the
review screen only from the cover's own `onDismiss`, not at capture time — pushing while the cover
is still animating out is dropped by SwiftUI. The fields a photo actually changed are tracked as a
`Set<FoodItemFormField>` and passed to `FoodItemFormSections` (`Components/`, wrapping
`FoodPortionsSection`, the name fields, an optional barcode row, the photo picker, the optional scan button
and `FoodItemFormFields` in that order), which bolds those fields' values
(`FloatingLabelTextField` / `BaseDoubleTextField` both take an `isHighlighted` flag) until the user
edits them — detected by wrapping each field's `Binding` rather than `.onChange`, since `.onChange`
would also fire for the merge's own programmatic write and immediately clear the mark it had just
set.

No photo is stored and nothing new reaches Firestore — this is a client-side prefill of the same
form `SubmitFoodItemUseCase` / `UpdateMySubmissionUseCase` / `UpdateFoodItemUseCase` already wrote
before this design.

### 7.6 Reporting incorrect data

A user looking at a `.catalogue` item — on `FoodConsumedDetailView` or `FoodQuantityView`, gated by
`canReportIncorrectData` (`food.foodItemKind == .catalogue` / `item.kind == .catalogue`) — can flag
that its data looks wrong. An `.external` (OpenFoodFacts) item or a created meal offers no such
affordance: neither is a `foodItems` entry a report could point the maintainer at.

`FoodItemReporting` (`Core/Utils/`) is the third protocol-extension pair sharing state across two
view models, the same shape as `FavouriteToggling` (§ 4.6) and `NutritionLabelPrefilling` (§ 7.5):
`onAppear()` loads whether the current user already has a **pending** report for this barcode
(`FetchMyFoodItemReportUseCase`, an equality query on `reported_by`, `barcode` and `status == 'pending'` with a limit of 1),
and the toolbar menu offers *Report incorrect data* or a disabled *Already reported* accordingly. A
resolved report does not block a new one. Submitting (`SubmitFoodItemReportUseCase`) validates the reason is
non-empty and at most `Constants.Firestore.reportReasonMaxLength` (500) UTF-16 units, then writes a new ticket
under a generated id. The rules cannot enforce "one pending report per user and item" (they cannot check that
no other pending document exists), so a modified client can create a duplicate; the maintainer sees one more
ticket and rejects it ([design 0033](design/0033-user-notifications-for-own-reports-and-photos.md)).

`ModerationReportsView` / `ModerationReportsViewModel` (§ 7.3) is the maintainer's queue:
`FetchFoodItemReportsUseCase` loads the **pending** tickets, newest first, with no page limit, and the list shows
**one row per ticket** — no grouping by barcode, so two reports about different fields of one item are two rows
and are answered separately. A row shows the item name (the same batched
`FetchFoodItemByBarcodeUseCase` lookup; a barcode that resolves to nothing renders as the bare barcode) and the
reason. Tapping it pushes `ModerationCatalogueEditorView` opened with that one ticket: it shows the ticket's note
and **two** actions, *Save and resolve* and *Reject*; plain *Save* is shown only when the editor is opened from
the queue toolbar without a ticket. *Save and resolve* saves the item first and opens the response sheet only on
success, pre-filled with `moderation_response_report_accepted` **in the ticket's `locale`** (iOS: the
`<locale>.lproj` bundle; Android: `createConfigurationContext` with that locale), not the maintainer's language.
*Reject* opens the same sheet empty. *Send* is disabled while the trimmed text is empty and writes
`ResolveFoodItemReportUseCase(ticketId:status:response:)`: `status`, `response`, `resolved_at` and `hidden: false`.
If the ticket write fails the item stays saved, the ticket stays pending and the sheet stays open for a retry.

A report is **kept** after resolution, with its status and the maintainer's response, so its author can read the
outcome (§ 7.7). Account deletion anonymises it (§ 6.3). This reverses design 0012's *No status field* and its
*delete once acted on* flow.

See [design 0012](design/0012-report-incorrect-catalogue-data.md) for why this is a signal
collection rather than a second write path into `foodItems` — routing a correction through
`foodItemSubmissions` would have meant conditionally lifting `SubmitFoodItemUseCase`'s own
existence check and bypassing `CreateFoodItemUseCase`'s, the exact guard
[ADR 0027](adr/0027-catalogue-writes-require-a-maintainer-claim.md) says must not be removed.

### 7.7 Community product photos and the notification bell

**Scope:** `Backend`, `Cross-platform`, `iOS`, `Android`. See
[design 0031](design/0031-community-product-photos-and-notification-bell.md).

A `.catalogue` item without `photo_url` shows an empty photo pill in the toolbar of `FoodQuantityView` and
`FoodConsumedDetailView`. The pill state (`FoodPhotoPillState`) is decided only after the catalogue item has
been fetched (`FoodPhotoSuggesting`), never from a favourite or frequency snapshot, which keeps a stale
`photo_url`. Tapping it runs the photo pipeline (`FoodPhotoProcessing`) and `SubmitPhotoSuggestionUseCase`,
which generates the ticket id, uploads to `photoSuggestions/{uid}/{itemId}/{suggestionId}.jpg`, writes
the ticket and deletes the file again if that write fails. As with reports, only a **pending** suggestion for the item blocks a new one
(`FetchMyPhotoSuggestionUseCase`). A suggestion is a ticket (§ 1.4, design 0033): approve and reject **resolve** it
with a mandatory response instead of deleting it. The pill uses the same photo-source flow as the submission form
(`foodPhotoSource`, § 7.2).

The maintainer reviews in `ModerationPhotoSuggestionView` (Settings → *Photo suggestions*, or the bell).
*Approve* and *Reject* open the shared response sheet (`ModerationResponseSheet`, also used by the report editor).
*Approve* pre-fills `moderation_response_photo_accepted` in the ticket's `locale`; *Reject* starts empty; *Send* is
disabled while the trimmed text is empty. `ApprovePhotoSuggestionUseCase` validates the response first, then copies the
photo into `catalogPhotos` through `UpdateFoodItemUseCase`, **replacing the item's current photo if it has one**
(the catalogue never links into the private suggestion folder), writes the resolution through
`TicketResolutionWriter` and deletes the suggestion file (a failure is logged and leaves an orphaned file).
Other users' pending suggestions for the item are **left alone**. `RejectPhotoSuggestionUseCase` writes the
resolution and then deletes the file. Neither deletes the document. Files are deleted through
`StorageDataProviderProtocol.deleteIgnoringMissing` by the stored `photo_url` (`PhotoSuggestionRemover`),
because an anonymised ticket has no uid to build a path from; a file that is already gone is skipped, any other
Storage error is rethrown. A resolved photo has no preview, since its file is deleted.

`NotificationBellViewModel` is shown to **every** user; `isMaintainer` (from `FetchMaintainerClaimUseCase`, `false`
when the lookup fails) decides which sheet and which dot. For a maintainer the dot is
`FetchHasPendingNotificationsUseCase` (three `count()` aggregations, any error means no dot) and the sheet
(`NotificationsView`) lists waiting submissions, reports and photo suggestions, **one row per ticket**, oldest first,
and pushes the existing review screens; a resolved row is removed through a single `onRowResolved` callback. The
claim and the dot are refreshed together on appear and foreground, the dot alone on dismissal of the bell sheet or
of Settings, of the add-food sheet and when the Dashboard reappears after a pushed screen is popped.

**User notifications** ([design 0033](design/0033-user-notifications-for-own-reports-and-photos.md)). For a
non-maintainer the same `NotificationsView` / `NotificationsViewModel` lists the user's own tickets,
`FetchUserNotificationsUseCase`: two concurrent queries, `reported_by == uid && hidden == false` by `reported_at` and the
same for suggestions, merged and sorted by `lastEventAt = resolvedAt ?? createdAt`, newest first. A ticket is shown
until the user hides it, not only while pending. A row has a kind icon, the item name, a state label (*Pending*,
*Resolved* / *Approved*, *Rejected*) and a dot while unread; its id is `<collection>/<documentId>`, because ids of
the two collections can collide. **Unread** is `seen_at == nil || seen_at < lastEventAt`, so a resolution makes a
notification unread again. Opening the detail calls `MarkUserNotificationSeenUseCase`, which writes `seen_at` only
when the notification is unread (repeated writes are allowed). The detail shows the state, the sent photo only
while pending, the message "I will look at your…" only while pending, the sent date, the note of a report and,
once resolved, the response and the resolution date.

*Hide* is a swipe (`RevealingSwipeToDeleteRow` on both clients) followed by a confirmation, for tickets and
announcements alike. Confirming writes `hidden: true` (`HideUserNotificationUseCase`); the row disappears at once
and is restored in place with an error alert if the write fails. The maintainer's resolve writes `hidden: false`,
so a ticket hidden while pending comes back,
unread; one hidden after resolution stays hidden. *Withdraw* exists only while pending, with a confirmation
(`WithdrawUserNotificationUseCase`): a report document is deleted; for a photo the file is deleted first
(a missing file is fine, another failure keeps the document), then the document. `PERMISSION_DENIED` means the
maintainer resolved the ticket meanwhile and becomes `alreadyResolved`: the list reloads and the detail closes.

To avoid two reads on every Dashboard appearance, a device-local `UserNotificationsStore` (keyed by uid) gates
the query: it runs only after a report or photo was submitted (`mayHaveUnread`), while something may be unread,
or when the last check is over 24 hours old; pull to refresh bypasses the gate. A resolution by the maintainer is
invisible to the gate, so it reaches the user within 24 hours or at once after a pull to refresh.

**Announcements** ([design 0038](design/0038-in-app-announcements-in-the-notification-list.md)). For a non-maintainer
the same list also holds **announcements**: fixed texts about a new feature, compiled into the binary
(`Announcements.all`, one list per platform, because the platforms release on their own schedules). An
announcement is `Announcement` (`id`, `publishedAt`, title, body, an optional action, `openGoals` or `openPrivacyPolicy`), its row id is
`announcement/<id>`, and it is listed together with the tickets, newest first (`publishedAt` against
`lastEventAt`). Read and hidden ids live in the device-local `AnnouncementsStore` (`seenIds`, `hiddenIds`), keyed
by device, never by uid, and are never written to Firestore. `FetchVisibleAnnouncementsUseCase` returns an
announcement when its id is not hidden and its `publishedAt` is after the account creation date
(`AuthProviderProtocol.creationDate`, read locally from Firebase Auth); an unknown date keeps it visible. The bell
dot is *unread ticket* **or** *unread announcement*, the announcement part being a synchronous local check on every
`refreshDot`, so it survives a closed ticket gate and a failed ticket fetch, and a failed ticket fetch still lists
the announcements. `UserNotificationsStore.mayHaveUnread` stays about tickets only (`isUnreadTicket`), otherwise an
unread announcement would keep the ticket gate open on every foreground. The detail
(`AnnouncementDetailView`) marks the announcement seen on appearing; its action `openGoals` dismisses the sheet and
then pushes the daily goals screen with the *weekly activity* section expanded and a `SpotlightView` on the muscle
switch (`DashboardViewModel.onNotificationsOpenGoalsRequested` / `onNotificationsDismissed`). The action
`openPrivacyPolicy` opens the privacy policy in the browser and leaves the sheet open. `SpotlightView` is the
shared dimmed overlay with a cutout and a bubble that the sign-in spotlight of the Dashboard also uses.

`FetchMaintainerClaimUseCase` reads the `maintainer` claim through `AuthProviderProtocol.maintainerClaim`
and caches it in one `MaintainerClaimCache`. `KalorieApp` creates that cache, and the bell and Settings
share it, for 5 minutes per uid. Only Settings forces an ID-token refresh once the cache is stale
(`forcesRefresh: true`), so a newly granted claim shows up there within the cache TTL of the last
lookup, bell included. The bell runs on every foreground and reads the SDK's cached token instead, so it
makes no network round trip each time, but its lookup also stamps the shared cache, so a stale `false`
can be served to Settings for up to 5 minutes. The cost is that a revoked claim can keep the bell visible
until Firebase refreshes the token itself (about an hour); the rules still deny the reads.

---

## 8. Data export

**Scope:** `Cross-platform` for the report contract, the xlsx writer and the PDF layout (all in
ExportKit); `iOS` and `Android` for the screen, the day bucketing and the file delivery.

**Read first:** [design 0014](design/0014-data-export.md) (the report rules, why day bucketing and
meal resolution stay in the platform clients rather than in ExportKit, and the dated Updates on PdfKmp and the removed offline handling),
[ADR 0032](adr/0032-unknown-optional-nutrient-shown-as-dash-not-zero.md) (dash for one food's
unknown value, zero in a sum), [ADR 0034](adr/0034-kotlin-toolchain-pinned-at-2.4.10-across-kmp-modules.md)
(the Kotlin version PdfKmp needs), [design 0011](design/0011-food-measure-grams-or-millilitres.md)
(the `g` / `ml` amount label).

### 8.1 What it does

The user opens the Settings sheet from the Dashboard, taps the *Export* row under its *Other*
section (below the meal layout), picks a from/to date and PDF or Excel, and gets a file in the system
share sheet. Both formats show the
same hierarchy: day → meal (with its window) → foods, a subtotal after each meal and a total after
each day. When the user has logged body weights, each day label also carries the weight valid on it
(its own entry, else the last earlier one, formatted in the chosen unit), e.g. `Po 27. 10. 2026 · 78,4 kg`;
days before the first entry show none and a user with no weights gets an export identical to before.
One query up to the last day with `limit = days + 1` fetches the interval and the entry before it.
If the weights cannot be read the export fails rather than silently leaving them out; only an
unreadable unit setting degrades, to kilograms. The unit is read once, and only when at least one
weight was loaded.
`ExportKit` is unchanged. Every day of the interval appears; a day without entries shows a "no entries" row, and an
interval without any entries still yields a file.

```
SettingsView ─▶ ExportView ─▶ ExportViewModel ─▶ GenerateFoodExportUseCase
                                                        │  FetchFoodsConsumedInRangeUseCase
                                                        │  FoodExportReportFactory (Swift)
                                                        │  ExportKit: buildReport → renderXlsx / renderPdf
                                                        ▼
                                                   temp file URL ─▶ UIActivityViewController
```

On iOS the screen is pushed inside the sheet's `NavigationStack` (`isExportPushed`, `SettingsRouter`),
not presented separately. The file is written to the temporary directory as
`Kalorie_<from>_<to>.<ext>` and removed when the share sheet finishes (`ExportViewModel.onShareFinished`).
`ShareLink` is not used: it needs its item before the tap, and the file exists only after an async
generation.

Android has the same chain, with `FoodExportReportFactory.kt` in place of the Swift one:

```
SettingsView ─▶ ExportView ─▶ ExportViewModel ─▶ GenerateFoodExportUseCase
                                                        │  FetchFoodsConsumedInRangeUseCase
                                                        │  FoodExportReportFactory (Kotlin)
                                                        │  ExportKit: buildReport → renderXlsx / renderPdf
                                                        ▼
                                          cacheDir/exports file ─▶ FileProvider URI ─▶ ACTION_SEND chooser
```

The screen is a `SettingsDestination.Export` entry on the Settings back stack. The file goes to
`cacheDir/exports/` (exposed by `res/xml/file_paths.xml`) under the same name. The chooser reports
no completion, so the file cannot be removed when sharing ends; instead `GenerateFoodExportUseCase`
empties the folder before it writes the next export, and at most one file is left behind.

### 8.2 Client side

The iOS types are described below; the Android ones in `core/usecases/` mirror them with
`java.time` (`ZoneId`, `Locale`, `DateTimeFormatter`) in place of `Calendar` and the same
`resolvedMealTypeId` rule.

`FetchFoodsConsumedInRangeUseCase` is one ordinary range query over `date`,
`[startOfDay(from), startOfDay(to) + 1 day)`, through the provider's existing range method — the
same shape as `FetchFoodsConsumedForMonthUseCase`, without `DashboardViewModel.monthCache`, which is
sized for one visible dashboard and never evicts (ADR 0015).

`FoodExportReportFactory` is everything that depends on `Calendar`, `Locale` or Swift-only logic:
it buckets entries into days with `Calendar.current`, resolves each entry's meal through
`[MealTypeDomain].resolvedMealTypeId(for:)` (so a pin beats the time of day, exactly as on the
Dashboard, ADR 0022), and produces every display string — day labels, section headers
(`<name> HH:mm–HH:mm`), column headers, the amount with `g`/`ml`, and the device's decimal
separator. Entries outside the interval are ignored. Meal types are not re-fetched; the sheet
already holds the current ones, so a past day is grouped by today's meal types, as on the Dashboard.

### 8.3 ExportKit

The fourth KMP module, after MacroKit, MealKit and TextKit, with its own XCFramework, its own Gradle build phase in the Xcode project, and — unlike the other three —
an `iosMain` source set, an Android target ([ADR 0037](adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md))
and one third-party dependency, PdfKmp. It does not depend on MacroKit or
MealKit; the only arithmetic is adding already-absolute values, with no scaling and no rounding.

- **`buildReport`** takes flat primitives (days, sections, entries, labels) and returns the report
  tree: sections in `sortKey` order, empty sections omitted, entries by timestamp, an unassigned
  section last (also catching an unknown section id), subtotals and a day total. A single food keeps
  an unknown `fatSaturated` / `fiber` as `null`; sums count it as `0`.
- **`renderXlsx`** writes a minimal Office Open XML workbook by hand — six parts, inline strings,
  numeric cells with `0` / `0.0` formats, bold for structure rows — inside a ZIP with **stored**
  (uncompressed) entries and a table-based CRC32. All text is XML-escaped, since food names come
  from users and OpenFoodFacts.
- **`renderPdf`** builds one PdfKmp table on A4 landscape with the column header repeated on every
  continuation page. Cells are formatted as text in Kotlin (`formatNumber`) using
  `ExportLabels.decimalSeparator`, whereas xlsx keeps them numeric so Excel applies the viewer's
  locale. A page break may separate a section's foods from its subtotal row; rows are not kept
  together.
- **`renderXlsxData` / `renderPdfData`** in `iosMain` return `NSData`, because a `ByteArray` reaches
  Swift as a `KotlinByteArray` that can only be copied element by element.

### 8.4 Things to know before changing it

- The amount column is never summed and every nutrient is grams of nutrient, so mixed `g` / `ml`
  entries do not affect any total.
- `energyKJ` in the report is whatever the domain already holds; when the stored value was absent it
  was derived at decode time (ADR 0007), the export does not derive it again.
- Every string reaching ExportKit is already localized; ExportKit holds no `Locale` or `Calendar`
  and no `kotlinx-datetime`, which is the reason day bucketing stays in the platform clients. Android
  supplies the same inputs from its own calendar, meal resolution and strings
  (`FoodExportReportFactory.kt`) and hands the file to the system chooser through a `FileProvider`.
- The `.xlsx` container has no compression on purpose: `commonMain` has no deflate, and the file is
  small. ZIP64 is not needed.
- There is no interval limit: two years is around 11,000 entries, and the cost is one Firestore read
  per entry per export.
