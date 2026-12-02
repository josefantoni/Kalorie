# Design: A test Firebase project

- **Status:** Draft
- **Scope:** Backend, iOS, Android
- **Date:** 2026-12-02

## Context and scope

Both clients and the backend run against one Firebase project, `kalorie-bf11c`, which is production.
The only other environment is the local emulator, used by the backend's tests and the rules suite
(`backend/functions/test`, `firestore-rules-tests/`). Neither client can connect to the emulator, so a
change to the data model can be tried end to end only in production.

The next change of that kind moves favourites from one document per food to one document per user,
with a backend migration, new triggers and a transition period in which released and new app versions
run side by side. That is not something to rehearse in production. This document adds a second
Firebase project, `kalorie-test`, that the backend can be deployed to and that a client build can be
pointed at. It covers the project, the repository changes that let the backend and both clients target
it, and how its data is filled. The favourites change itself is a separate design.

## Goals

- `kalorie-test` mirrors production's configuration: Firestore in `eur3`, Functions in `europe-west1`,
  Storage in `us-central1`, the anonymous, Google and Apple sign-in providers.
- The backend (Firestore rules, indexes, Storage rules, Functions) deploys to `kalorie-test` with one
  command, with the same sources as production.
- An iOS build and an Android build can target `kalorie-test`, chosen at build time, with Google and
  Apple sign-in working.
- A released app version can be rebuilt against `kalorie-test`, so the old and the new client can run
  side by side in a rehearsal.
- `kalorie-test` can be filled with a 1:1 copy of production's Firestore data.
- Production builds and production deploys do not change behaviour.

## Non-goals

- Building or distributing test builds in CI, TestFlight or a Play testing track. Test builds are made
  locally. CI keeps building the production configuration only, so no new CI secret is needed.
- Hosting (the privacy policy and the account-deletion page). The clients keep linking to the
  production site.
- Copying Authentication accounts. Firestore export carries no accounts, so production users cannot
  sign in to `kalorie-test`; their data is there for scripts to work on.
- Copying Storage objects. Copied documents keep their production photo URLs, which stay readable.
- Telling a test build apart visually (another icon or name).

## Design

### The project

`kalorie-test` (project number `285134572754`) is on the Blaze plan, on production's billing account,
with a budget alert of 100 CZK a month at 50, 90 and 100 %. It has the iOS app `antoni.Kalorie` and the
Android app `antoni.kalorie.staging` registered, the latter with the debug keystore's SHA-1 and SHA-256.
The console steps are in `docs/SETUP.md`.

### Backend

- `backend/.firebaserc` gains the alias `staging` for `kalorie-test`. `default` stays production.
- `firestore.rules` names production's bucket in `photoUrlPrefix()`, and rules cannot read the project
  they run in. `backend/deploy-staging.sh` therefore copies the rules into `backend/.staging/`, replaces the
  bucket name, and deploys Firestore rules and indexes, Storage rules and Functions with
  `firebase deploy --project staging --config firebase.staging.json`. `firebase.staging.json` is
  `firebase.json` without hosting, pointing at the generated rules. The script refuses to run against
  any project but `kalorie-test`.
- Production rules stay exactly as they are; only the deployed copy differs.

### iOS

- A third build configuration, **Staging**, is a copy of Debug in the project and in all three
  targets, so `DEBUG` code (the App Check debug provider, fakes) behaves as in Debug.
- `Info.plist`'s Google URL scheme becomes `$(GOOGLE_REVERSED_CLIENT_ID)`, a build setting that holds
  production's value in Debug and Release and `kalorie-test`'s in Staging.
- A build phase after *Resources* copies `iOS/Firebase/Staging/GoogleService-Info.plist` over the bundled
  production file when the configuration is Staging, and fails the build if the file is missing.
  The file is outside the synchronised `Kalorie/` folder, so no other configuration bundles it, and
  `.gitignore` already ignores it.
- A shared scheme, *Kalorie Staging*, runs and archives Staging. Tests stay on Debug.
- The bundle id stays `antoni.Kalorie`: a different one needs a new App ID in the Apple Developer
  portal for Sign in with Apple and App Attest. A Staging build on a phone replaces the App Store
  build; on a simulator this does not matter.

### Android

- A build type `staging`, initialised from `debug`, with `applicationIdSuffix = ".staging"`, so it
  installs next to the store app.
- It compiles `src/debug/java` as well (the debug App Check provider and fakes) and gets the debug-only
  dependencies (`firebase-appcheck-debug`, `ui-tooling`) through `stagingImplementation`.
- The `google-services` plugin reads `src/staging/google-services.json` for it, ignored by `.gitignore`
  like the production file. CI does not run any staging task, so CI needs no new file.

### A released version against `kalorie-test`

The configuration commits are cherry-picked onto the release tag (`ios-…`, `android-…`) in a local
branch that is never pushed. That build is the store's code connected to `kalorie-test`.

### Data

`kalorie-test` is filled by Firestore's managed export and import: production is exported to the
`kalorie-test-firestore-transfer` bucket (EU, in `kalorie-test`) and imported into `kalorie-test`. The
export is deleted from the bucket right after the import, because it holds users' personal data. An
import overwrites documents with the same path and leaves others alone; a clean copy deletes
`kalorie-test`'s data first. The steps are in `docs/SETUP.md`.

## Alternatives considered

- **Clients connected to the local emulator.** Free and needs no second project, but no deployed
  Functions, no real Google or Apple sign-in and no real App Check. A rehearsal of a migration with
  triggers would miss exactly the parts most likely to fail. Rejected by the owner in favour of a real
  project.
- **Android product flavors (`prod` / `staging`) instead of a build type.** Doubles every variant and
  renames every Gradle task CI runs (`assembleDebug` becomes `assembleProdDebug`). A build type adds one
  variant and changes nothing that exists.
- **Choosing the project at runtime (a scheme environment variable, both plists bundled).** A build
  launched from the home screen instead of from Xcode silently connects to production. The choice has
  to be made at build time.
- **Rules that accept both buckets.** Production would then accept a `photo_url` pointing at a bucket
  any anonymous user of `kalorie-test` can write to, outside moderation.
- **Copying only part of the catalogue with a script.** Export filters by whole collections, so a
  subset needs a custom script, and it saves nothing: an export costs one read per document, about
  2 700 for the whole database, inside the daily free tier.

## Cross-cutting concerns

- **Privacy.** `kalorie-test` holds a copy of users' personal data (food diary, body weight, goals).
  It has the same owner and billing account as production, and only the owner has access. The copy
  is deleted after the rehearsal it was made for (`firebase firestore:delete users --recursive
  --project kalorie-test`), and a new copy is made for the next one.
- **Cost.** Covered by the budget alert. The Functions in `kalorie-test` run only on writes made in it.
- **App Check.** Not enforced in either project. Debug tokens of test builds are registered in
  `kalorie-test`'s console, not production's.
- **Crashlytics.** Debug and Staging builds do not collect; a Staging archive uploads its dSYMs to
  `kalorie-test`.

## Risks

- **A test build talks to production by mistake** → test data in production. Mitigated by choosing the
  project at build time and by the Staging build phase failing without the test plist.
- **A deploy meant for `kalorie-test` hits production** → untested rules or Functions live. Mitigated by
  `deploy-staging.sh` refusing any project but `kalorie-test`; `firebase deploy` without `--project` still
  means production, as today.
- **The two projects drift apart** (a console setting changed in one only) → a rehearsal that passes
  in `kalorie-test` fails in production. Mitigated by keeping every console step in `docs/SETUP.md` and
  deploying both from the same sources.
- **Personal data left in `kalorie-test`.** Mitigated by deleting `users` after each rehearsal.

## Outcome

