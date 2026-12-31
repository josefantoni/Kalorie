# Design: Usage statistics

- **Status:** Implemented
- **Scope:** Backend
- **Date:** 2026-12-31

## Context and scope

The owner wants to know why the few users who find Kalorie do not come back. The apps have no analytics
([design 0021](0021-privacy-policy.md)). Google Analytics for Firebase was rejected: it stores its own identifier on
the device, which needs a consent prompt in the EU, and the owner does not want one.

Most of the answer is already in Firestore, because the app stores what the user does there. A one-off look on
2026-12-31 showed what a script has to handle:

- Of the 39 accounts with a logged food that were old enough, 3 had logged one after 7 or more days.
- Most accounts without food were not people. Each iOS CI run on a clean simulator created one, until the tests stopped
  launching the real app (`AppLauncher` in `iOS/Kalorie/Application/KalorieApp.swift`).
- The owner deleted most of those empty accounts the same day, so older account counts cannot be compared with later ones.

This document describes one local, read-only script that prints aggregate numbers. The announcement to users and the
privacy policy text are separate work (pull request 237); this script depends on both.

## Goals

- One command prints the funnel, the retention and the feature usage below for a range of account creation dates.
- The same data and arguments give the same numbers. They are computed by code, never by a language model.
- The output holds counts only: no uid, e-mail, food name or weight.
- The script cannot write, and it refuses to run on production before the policy takes effect.
- The rules are covered by unit tests that need no Firebase.

## Non-goals

- Any change in the apps, new Firestore fields, rules or indexes. The privacy policy says the app sends nothing extra.
- Screens, the step where the onboarding was left, searches without a result, taps, the time spent in the app, and the use of
  the scanner, export or meal copying. They are not stored.
- A split by platform, country or app version. No document stores them.
- Install, source and conversion numbers. App Store Connect and Play Console have them.
- The reason why someone left. The script shows where, the reason needs talking to users.
- A dashboard, a schedule or a Cloud Function.
- An opt-out switch in the app. Rejected by the owner on 2026-12-31.

## Design

### Files

| File | Content |
|---|---|
| `scripts/usage-stats.js` | Arguments, the production guard, reading, printing |
| `scripts/lib/usage-stats.js` | Pure functions: exclusion, funnel, retention, feature usage. No `firebase-admin` import |
| `scripts/lib/usage-stats.test.js` | `node:test`, like `scripts/lib/slovak-name-backfill.test.js` |
| `scripts/secrets/usage-stats-exclude.json` | `{ "emails": [], "uids": [] }`. The folder is in `.gitignore`; never commit this file |

`parseArgs` and the `--key` initialisation follow `scripts/cleanup-merged-anonymous-accounts.js`. Do not use
`scripts/lib/backfill-runner.js`, it is made for writes. No new dependency.

```
node usage-stats.js --key secrets/<service-account>.json [--since 2027-01-01] [--until <date>] [--now <date>]
```

- `--since` / `--until` select accounts by creation date, UTC, `--until` exclusive, for the funnel, *opened again without
  logging* and the feature usage. The default `--since` is `2027-01-01`, the first day without accounts created by CI.
  Retention ignores the range and uses all accounts: it counts only accounts with food, and those of CI have none.
- `--now` fixes the time of evaluation, for tests. Accounts and entries created after it are ignored. It does not bring back an
  earlier run: `lastRefreshTime` is overwritten and deleted data is gone. The default is the current time.
- A missing or malformed exclusion file ends the script with an error. An empty list must be written down as empty.

### Production guard

`const ALLOWED_FROM` must equal the effective date in `backend/hosting/privacy.html`: the release day, or a day or two after
it. Both are set when the release is prepared. When
`project_id` in the key is `kalorie-bf11c` and the **real** clock (not `--now`) is before that date, the script exits with an
error before its first read. There is no flag to skip it. On `kalorie-test` it always runs. Any other
project is refused.

If the release moves, the policy date and this constant move together.

### What is read

`admin.auth().listUsers(1000, pageToken)`, all pages: `uid`, `email`, `providerData`, `metadata.creationTime`,
`metadata.lastRefreshTime`.

From Firestore, collection groups with `select(...)`. `select()` without arguments returns only the reference, but the
snapshot still has `createTime`:

| Collection group | Fields | Used for |
|---|---|---|
| `foodConsumed` | none | number and `createTime` of entries |
| `mealTypes` | `startMinutes`, `endMinutes`, `defaultKey` | the app loaded; changed windows |
| `settings` | `onboarding_state`, `show_body_weight`, `show_daily_goal`, `show_goal_percent`, `show_goal_bars` | onboarding result, hidden parts |
| `stats` | none | `foodFrequency` exists: something was logged, even if deleted since |
| `myCreatedMeals`, `foodItemPortions` | none | the feature is used |
| `mergedAnonymousAccounts` | none | the document id is the uid of a merged anonymous account |

The document `settings/goals` arrives with the same query and only its existence counts. Rules that follow from the policy:

- **Never read `bodyWeights`**, not even whether it exists.
- **Never read the content of `stats/favourites`.** Its map holds food names, and a field mask cannot leave them out. The
  usage of favourites is therefore not reported.
- Never select a food name, nutrition value, amount or goal value.

### Accounts that are left out

In this order, each group reported as one number:

1. E-mail (the account's own or any in `providerData`, compared in lower case) or uid in the exclusion file: the owner's
   accounts and everyone who objected.
2. uid found as a `mergedAnonymousAccounts` id: its data moved to another account.
3. Created outside the range (not for retention).

An anonymous account cannot be matched to an e-mail, which the policy says openly.

### Definitions

`T0` is `metadata.creationTime`. An entry's time is the `createTime` of its `foodConsumed` document, **not its date field**,
because a user can log food for another day. An interval is counted in whole 24 hours from `T0`.

**Funnel**, each step with a count and a percentage of the first and of the previous step:

1. Account created.
2. App loaded: at least one `mealTypes` document. The app creates the defaults on the first load, in parallel with the
   onboarding decision, so this does not mean that the user saw the Dashboard.
3. Onboarding finished: `onboarding_state` is `completed` or `skipped`. Report the two separately.
   Next to it, report the accounts that passed step 2 and have no `onboarding_state`. Not all of them gave up: signing out
   or deleting an account creates a new anonymous account, for which the app does not show the onboarding
   (`OnboardingSuppressionStore`). Nothing stored tells the two apart, so print this limit next to the number.
4. First food logged: an entry exists, or `stats/foodFrequency` exists.

An account counts in a step only if it passed all the previous ones. Count accounts that logged food without a finished
onboarding separately, because the hidden onboarding above, an old app version or a failed settings read allows it. A saved goal is not a step
(the onboarding can be skipped); report it as its own number, and with it **accounts with a goal but no food**:
people who set the app up and stopped before the first entry.

**Retention**, for every account that logged food (an entry exists, or `stats/foodFrequency` exists), whether or not it
finished the onboarding. Requiring the onboarding would drop people who signed out, and people who left before the onboarding
was released:

| Name | Condition | Counted for accounts aged at least |
|---|---|---|
| Day 1 | an entry in hours 24–48 | 2 days |
| Week 1 | an entry on days 7–13 | 14 days |
| Week 4 | an entry on days 28–34 | 35 days |

Lower bounds are inclusive, upper bounds exclusive: week 1 is `7 * 24 h <= t < 14 * 24 h`. An account that is too young is in
neither the numerator nor the denominator. The numbers of 2026-12-31 used a looser rule (any entry after 7 or more days), so
do not compare them.

**Opened again without logging**, among accounts that passed step 2 and are at least 2 days old: `lastRefreshTime` at least
24 hours after `T0`, and no entry with a `createTime` at least 24 hours after `T0`. Only the last refresh is
stored, so a return within the first 24 hours is not counted, and an entry deleted since cannot be seen. Print these limits next to the number.

**Feature usage**, among accounts that passed step 2: a goal (`settings/goals` exists; it stays when
the goal is turned off, so this means *ever set*), own meals (`myCreatedMeals`), own portions, a signed-in account
(`providerData` not empty), meal windows changed (fewer than five with a `defaultKey`, one without it, or times other than the
default ones in `MealKit/src/commonMain/kotlin/MealWindows.kt`), and each `show_*` switch set to `false`. A change that was
taken back cannot be seen.

### Output

Plain text tables: the arguments, the groups left out, the funnel for the whole range and per calendar month of creation
(UTC), retention, feature usage. Every percentage stands next to its count, e.g. `3 / 39 (8 %)`; with a zero denominator print `–`.
With fewer than 20 accounts in a denominator, add `small sample`.

### Tests

Fixtures are plain objects with made-up uids. Required cases, because these are the rules that would be wrong unnoticed:

- An entry exactly at 7 and at 14 days: in and out of week 1.
- An account aged 13 days is in neither side of week 1, one aged 14 days is.
- Food logged for a past day counts by `createTime`.
- An account with `foodFrequency` and no entry passed step 4.
- An account with food and no `onboarding_state` is in the retention and not in step 4.
- An account created before `--since` is in the retention and not in the funnel.
- An entry created after `--now` is ignored.
- A merged account and an excluded e-mail in different letter case are left out, each counted in one group only.
- An account opened again after 24 hours counts as *opened again without logging* only if it has no entry from that time; an
  entry from the first 24 hours does not matter.
- An account with `mealTypes` and no `onboarding_state` is reported in its own number and does not pass step 3.
- A goal without food is reported; a goal with food is not in that group.
- Default windows are not a change; one moved time, a deleted default and an own window each are.
- The guard stops production one second before `ALLOWED_FROM`, lets it run at that second, never stops `kalorie-test`,
  and refuses an unknown project.
- The printed output contains no uid or e-mail from the fixture.

### Order of work

1. Pull request 237, when the release is prepared: set the effective date in the policy (three languages, the statistics
   paragraph and the change history included) and `publishedAt` of the announcement on both platforms.
2. `scripts/lib/usage-stats.js` with its tests, run by `npm test` in `scripts/`.
3. `scripts/usage-stats.js` with `ALLOWED_FROM` equal to the policy date, run against `kalorie-test` with
   `secrets/kalorie-test-admin.json`. *Done:* the account total equals the Authentication tab of the Firebase Console.
4. `docs/SETUP.md`: how to run it, where the exclusion file is, and that an objection by e-mail is handled by adding the
   address there. `docs/ARCHITECTURE.md`: one paragraph on the statistics.
5. From the effective date: the owner creates a read-only key for production (roles *Cloud Datastore Viewer* and
   *Firebase Authentication Viewer*), saves it in `scripts/secrets/`, fills in the exclusion file and runs the script.

The release does not wait for steps 2 to 5. Retention of older accounts can be read at once.

## Alternatives considered

- **Google Analytics for Firebase.** Rejected: a consent prompt, an SDK on both platforms, new store declarations, and a gap
  for everyone who refuses.
- **Own events or fields sent by the app**, even a few (the last onboarding screen, the add-food sheet opened, a food not
  found). Rejected by the owner on 2026-12-31: the app does not need them to work, so they may require consent in the EU,
  whoever receives them. A consent screen would add a step to the onboarding and miss everyone who refuses.
- **A Cloud Function writing daily totals.** Rejected: a deployed part to maintain for numbers the owner reads now and then.
- **Letting Claude query production each time.** Rejected: the definitions would drift between runs, and personal data would pass
  through the conversation.
- **BigQuery export.** Rejected: a second copy of personal data.

## Cross-cutting concerns

- **Privacy.** The legal basis is legitimate interest (Art. 6(1)(f) GDPR), described in the privacy policy with the right to
  object. Data stays in memory; the script saves nothing to disk. A new metric that reads another field needs a check against the
  policy first.
- **Stores.** The privacy forms list the purpose of the data. The owner reviews the *Analytics* purpose for the data read here.
- **Cost.** One document read per document in the listed collections: about 1,500 at the end of 2026.

## Risks

- **Deleted accounts are missing** from Authentication and Firestore, so the clearest departures are not counted, and a sign-out or
  a deletion creates another anonymous account that looks new → better retention and a longer first step than in reality →
  accepted, printed next to the numbers.
- **The script runs before users were told** → a breach of Art. 13(3) GDPR → the guard, and the production key is created only then.
- **Simulator accounts return** through debug builds started by hand → a worse funnel → use the *Kalorie Staging* scheme, or add
  the uid to the exclusion file. The funnel does not reveal them: such a build loads the app like a real user.
- **A user signs in to an existing account** and the anonymous data is copied into it → the copies carry the time of the merge as
  `createTime` → late entries look like retention. Accepted: two merges were known at the end of 2026.
- **Small numbers are read as trends** → wrong product decisions → counts next to percentages and the `small sample` note.

## Outcome

The script follows the design. `ALLOWED_FROM` is 15 January 2027, the date pull request 237 put in the policy; it changes with the
policy when the release is prepared. One group was added to the accounts left out: those created after `--now`, so that the
groups add up to the total.
