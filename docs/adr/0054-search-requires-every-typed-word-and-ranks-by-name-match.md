# 0054. Search requires every typed word and ranks by how the name matches

- **Status:** Accepted — partly outdated, current state: [ARCHITECTURE](../ARCHITECTURE.md) § 2.2; decision 1 now needs a distinct name word for each typed word
- **Scope:** Cross-platform, iOS, Android
- **Date:** 2026-12-12

## Context

[ADR 0024](0024-token-array-field-for-whole-word-search.md) matches a multi-word query by its **last word only**, on
purpose: "a false positive here just adds an extra, ignorable row". In use the false positives are the majority of the
list, not an extra row. In a Czech app:

- `Kuřecí st` lists *Choco Mini Stars Milka*, *Tuňák kousky ve vlastní šťávě* and *Strouhanka* between two *Kuřecí
  stehno* rows, because each has a word starting with `st`.
- `Sýr che` lists *Goat Cheese* above *Sýr cheddar*, and every *Cheeseburger* below it.

Three mechanisms add up:

1. `matchesSearchQuery` accepts a name when any of its words starts with the last typed word. Favourites, created
   meals, submissions and frequency candidates go through the same rule.
2. The `array-contains` query sends the last word, which is usually the unfinished one and therefore the least
   selective. Firestore returns its matches in document-id order, so `limit(10)` keeps an arbitrary ten.
3. [Design 0020](../design/0020-search-ranked-by-log-frequency.md) ranks by favourite and log count only. A loosely
   matching food that was logged once is listed above the exact match that never was.

## Decision

1. **Every typed word must match.** A name matches when it starts with the whole query, or when each word of the query
   is a prefix of some word of the name, in any order. `stehno kuř` finds *Kuřecí stehno*. This holds for the catalogue,
   favourites, created meals, submissions and frequency candidates. A single-word query behaves as before.
2. **The `array-contains` query sends the longest typed word** (the first one on a tie), not the last. Its limit is
   **50 for a query of two or more words** and stays 10 for one word. The prefix query is unchanged (whole query,
   limit 10).
3. **Results whose name starts with the query come first, all others after them.** Inside each of the two groups the
   order of design 0020 is kept: favourites first by log count, then the rest by log count and recency.
4. **Moderation's similar-items lookup keeps the last-word rule.** It searches by a complete submitted name to reveal
   duplicates, so a stricter match would hide them: the submission *Olma jogurt bílý* must still reveal *Bílý jogurt*.

No field, rule, index or backfill changes: the stored `*_search_terms` already contain every prefix of every word.

## Alternatives considered

- **Query every word and intersect.** Firestore allows one `array-contains` per query, so this is one query per word,
  and each one is still cut by its own limit before the intersection.
- **A map field (`terms.kureci == true`), which Firestore can combine with AND.** It is exact, but it needs a new field
  on every catalogue document, a backfill, a rules change and new builds. Revisit if decision 2 proves too lossy.
- **Keep favourites above everything.** A favourite that only contains the word would stay above the food whose name
  the user is typing, which is mechanism 3 again.

## Consequences

- Supersedes in part: ADR 0024 (last-word token lookup and its "loose, any-word search"), ADR 0046 (`lastWord`), design
  0020 and design 0003 (favourites above every other result).
- **A favourite can be listed below a food that is not one.** Typing `mléko` lists *Mléko kozí* above a favourited
  *Polotučné mléko*. Accepted as the price of decision 3.
- A word that is not in the name removes the food, so a typo or an extra word gives an empty list where a loose one used
  to be.
- The OpenFoodFacts fallback ([ADR 0023](0023-external-search-gate-includes-favourites-and-meals.md)) keeps its gate,
  `displayedResults.isEmpty`, but fires more often, because unrelated rows no longer suppress it.
- **Reads:** a multi-word search costs up to 60 document reads instead of 20. A one-word search is unchanged.
- A food can still be missed when more than 50 names contain the longest word and the name does not start with the query.
- Old app versions keep the old behaviour.
