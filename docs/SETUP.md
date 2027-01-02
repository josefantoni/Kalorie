# Setup and deployment

Configuration that lives outside the repository. None of it is reproducible from source, so it
has to be written down.

## Xcode capabilities

| Capability | Required by | Notes |
|---|---|---|
| Sign in with Apple | `SignInWithAppleUseCase` | Xcode → Signing & Capabilities → **+ Sign in with Apple**. Adds `com.apple.developer.applesignin` to `iOS/Kalorie/Resources/Kalorie.entitlements`. Without it the authorization request fails at runtime. |

`Kalorie.entitlements` also carries `com.apple.security.app-sandbox` and
`com.apple.security.files.user-selected.read-only`. Those are macOS keys with no effect on iOS —
they can be removed next time the file is touched.

## Apple Developer portal

Enable **Sign in with Apple** for the App ID. This is separate from the Xcode capability; both
are required.

Android signs in with Apple through Firebase's web OAuth flow, and account deletion revokes the
Apple token on both clients ([design 0025](design/0025-linking-a-second-sign-in-provider.md)). That
needs two more items under Certificates, Identifiers & Profiles:

| Item | Where | Value |
|---|---|---|
| Services ID | Identifiers → Services IDs | Identifier `antoni.Kalorie.signin`, Sign in with Apple enabled, primary App ID `antoni.Kalorie`, domain `kalorie-bf11c.firebaseapp.com`, return URL `https://kalorie-bf11c.firebaseapp.com/__/auth/handler`. |
| Key | Keys | A key with Sign in with Apple configured for `antoni.Kalorie`. The `.p8` file can be downloaded **once**; keep it in a password manager. Apple limits how many of these keys exist. Note the Key ID and the Team ID. |

## Firebase Console

| Setting | Where | Notes |
|---|---|---|
| Apple sign-in provider | Authentication → Sign-in method → Apple | Must be enabled before Apple credentials are accepted. Fill in the Services ID, Apple Team ID, Key ID and the private key (the `.p8` content) from § Apple Developer portal; Android sign-in and token revocation on deletion fail without them. The key lives in Firebase, so no CI secret is needed. |
| Google sign-in provider | Authentication → Sign-in method → Google | Must be enabled before Google credentials are accepted — turning it on is what adds `CLIENT_ID` and `REVERSED_CLIENT_ID` to `GoogleService-Info.plist`; without those keys the Google SDK cannot be configured at all. |
| User account linking | Authentication → Settings → User account linking | Must stay on **One account per email address** (the default). [ADR 0006](adr/0006-google-sign-in-identity-collisions.md) depends on it: switching to *multiple accounts* silently disables the collision warning in every client and makes silent account splitting unconditional. Do not change without superseding that record. |
| Anonymous provider | Authentication → Sign-in method → Anonymous | Already enabled; the app depends on it for the signed-out mode (see [ADR 0001](adr/0001-anonymous-firebase-auth-as-device-identity.md)). |

Google sign-in needs **no** new Xcode capability and no Apple Developer portal change. The client
ID is read at runtime from `FirebaseApp.app()?.options.clientID`, so `GIDClientID` is deliberately
**not** added to Info.plist — the value stays in `GoogleService-Info.plist` only. The one place it
is duplicated is the `CFBundleURLTypes` URL scheme in `iOS/Kalorie/Resources/Info.plist`, which must
match `REVERSED_CLIENT_ID` exactly; if the Firebase project is ever replaced, that scheme has to
be updated by hand along with the plist and the CI secret.

### Google Search Console

The property `https://kalorie-official.web.app/` is verified by `backend/hosting/google0ef1b9c5fae18000.html`. Never
delete that file, or the verification is lost.

### App Store Connect API key

The `/release` skill creates App Store versions and sends them for review with a **Team Key** (App Store Connect →
Users and Access → Integrations → App Store Connect API, role *App Manager*). Nothing of it is in the repository:

- `~/.appstoreconnect/private_keys/AuthKey_<Key ID>.p8` — the key. It can be downloaded only once, so back it up in a
  password manager.
- `~/.appstoreconnect/kalorie.json` — `{ "keyId": "…", "issuerId": "…" }`, both shown on the same page.

Check with `node .claude/skills/release/scripts/app-store.js --check`.

### Raising the minimum app version

The `config/app` document ([design 0026](design/0026-minimum-supported-version.md)) is written by hand
in Firestore → Data; rules forbid client writes. Fields are strings, compared as in the design:
`min_version_ios` (against `MARKETING_VERSION`) and `min_version_android` (against `versionName`).

1. Wait until the new version is **live** on that platform's store, not just approved.
2. Set `config/app.min_version_<platform>` to that version string, exactly as in `MARKETING_VERSION` /
   `versionName`. Every gated build below it shows the update screen on its next launch or foreground.
3. Lowering the value or deleting the field undoes it on the next launch or foreground, with no release.

A value for a version that is not published yet locks every user out of the app.
A field that is not a string (for example a number) or does not parse as `1.2.3` is ignored, so the
gate is off for that platform until the value is corrected.

## Firestore security rules

Rules are versioned in `backend/firestore.rules` and field-index overrides in
`backend/firestore.indexes.json`, but **the repository is not the source of truth for what is
live** — they have to be deployed explicitly:

```sh
cd backend
firebase deploy --only firestore:rules,firestore:indexes
```

Test before deploying. The rules have an automated suite in `firestore-rules-tests/` that runs
against the Firestore emulator (needs JDK 21 and Node); CI runs it on every pull request:

```sh
cd firestore-rules-tests
npm ci
npm test
```

When you change `firestore.rules`, change the suite in the same commit. The Rules Playground in the
console is still fine for one-off experiments.

`rules_version = '2'` is default-deny: a collection with no matching rule block is inaccessible,
and the failure only shows up at runtime. When adding a collection to `Constants.Firestore`, add
a matching rule block in the same change.

### Maintainer claim (catalogue moderation)

The moderation panel ([design 0009](design/0009-catalogue-moderation.md)) is gated by a Firebase
custom claim, `maintainer: true`, checked both client-side (renders the panel) and in
`firestore.rules` (the only real enforcement — the client-side check is a UI gate, not a defence).
Setting it:

1. Find your own UID: Firebase Console → Authentication → Users, or sign in on-device and check
   the account screen. Use the UID linked to your Apple/Google sign-in, not
   a bare anonymous session — every install starts anonymous (§ 6.2 in `ARCHITECTURE.md`), and
   that UID is throwaway. Signing in with the same Apple/Google account always converges back to
   the same linked UID (via `credentialAlreadyInUse` → migrate), so the claim survives reinstalls
   as long as you sign in again after each one.
2. Run the script with a service account key (the same one the backfill scripts under `scripts/`
   already use):
   ```sh
   node scripts/set-maintainer-claim.js --key <path-to-service-account.json> --uid <your-uid>
   ```
   Pass `--remove` to unset the claim instead.
3. **Sign out and back in on the device**, or force a token refresh
   (`getIDTokenResult(forcingRefresh: true)`). Custom claims only propagate to a fresh ID token
   (roughly hourly otherwise), so without this step the panel stays invisible and looks broken.

## Cloud Functions

`backend/functions` holds the function that propagates catalogue names and photos
([design 0032](design/0032-propagating-catalogue-changes.md)). Deploy the indexes first and wait until
they are built, then:

```sh
cd backend
firebase deploy --only functions
```

Tests run against the Firestore emulator: `cd backend/functions && npm ci && npm test`.

## Firebase Storage (food photos)

Product photos ([design 0022](design/0022-food-photos.md)) need a Storage bucket, which none of the
repository can create:

1. Upgrade the Firebase project to the **Blaze** plan (a new default bucket cannot be created on
   Spark) and set a budget alert in Google Cloud Billing.
2. Create the default bucket in Firebase Console → Storage. The no-cost tier applies only to
   `us-central1`, `us-east1` and `us-west1`; an EU bucket is billed from the first byte.
3. The bucket name (`<project>.firebasestorage.app`) is written into the regexes in
   `backend/firestore.rules` and into `GoogleService-Info.plist` / `google-services.json`. If the
   bucket ever changes, change all of them together.

Rules are versioned in `backend/storage.rules` and deployed together with the Firestore rules, before
any client that writes `photo_url` ships:

```sh
cd backend
firebase deploy --only firestore:rules,storage
```

The suite in `firestore-rules-tests/` covers both rule files (Firestore and Storage emulators).
Deploying the rules makes submissions without a photo fail, so builds that predate photos can no
longer submit.

## Android client

This is what has to be configured outside the repository before the Android app in `Android/` can
build and sign in. Every Gradle row below is applied in that app. The console registration was done
for real (package `antoni.kalorie`, debug SHA-1 added, `google-services.json` downloaded and
inspected: an Android OAuth client whose hash matches the debug keystore, plus a Web client).
Verified end to end: the app starts, signs in **anonymously** and reads Firestore with the
downloaded `google-services.json`. Anonymous auth does not check the signing certificate, so that
alone did not prove the SHA-1 path; a real Google sign-in and sign-out on a debug build installed from
the machine whose `~/.android/debug.keystore` is registered later did. A CI-built APK is signed with
the runner's own throwaway debug keystore and fails Google sign-in with `DEVELOPER_ERROR` / code 10
by design.

| Step | Where | Notes |
|---|---|---|
| Register the Android app | Firebase Console → Project settings → Your apps → Add app → Android | Same Firebase project as the iOS app, so both clients share `firestore.rules` and every user's data. The package name chosen here is permanent. |
| Add the signing SHA-1 (and SHA-256) | Same screen, *SHA certificate fingerprints* | Google sign-in on Android is bound to the signing certificate's fingerprint. Add the **debug** keystore's, the **release** keystore's and, if Play App Signing is on, the **app-signing key** shown in Play Console → App integrity (it differs from the upload key). A missing fingerprint fails as `DEVELOPER_ERROR` / code 10 with no further hint. Print the debug one with `./gradlew signingReport`. |
| Download `google-services.json` | Same screen, after the fingerprints are added | Download it *after* adding them; an older copy lacks the OAuth client entries. Not committed, same as `GoogleService-Info.plist` (§ Local build); CI needs its own secret. |
| Google provider | Authentication → Sign-in method → Google | Already enabled for iOS; the same project-wide switch covers Android. |
| Sign in through Credential Manager | Android app's Google sign-in code | Firebase's current guide uses `androidx.credentials` with `GetGoogleIdOption`, not the legacy `GoogleSignIn` client. `setServerClientId()` takes the **Web** client ID (the `client_type` 3 entry in `google-services.json`, also listed under Google Cloud Console → Credentials), not the Android one; the wrong one fails as `DEVELOPER_ERROR`. |
| Apply the Google services plugin | Android app's root and module `build.gradle.kts` | `com.google.gms.google-services` plus the Firebase BoM. Check the current versions in Firebase's setup guide when the app is created; they move. |
| Force Kotlin 2.4.10 | Android app's root `build.gradle.kts` | AGP 9.4.1 ships Kotlin 2.2.0, which cannot read the shared modules. Add `kotlin-gradle-plugin:2.4.10` to `buildscript` classpath — the snippet is in [ADR 0037](adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md) item 7. |
| Give Gradle more memory | Android app's `gradle.properties` | `org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g`; the default Metaspace runs out with the four composite builds. |
| Sign release builds with the upload key | `~/.android/kalorie-upload.jks` and `~/.gradle/gradle.properties` | Neither is in the repository. The properties file holds `kalorieUploadStoreFile`, `kalorieUploadStorePassword`, `kalorieUploadKeyAlias` (`kalorie-upload`) and `kalorieUploadKeyPassword`; `app/build.gradle.kts` signs `release` with them when `kalorieUploadStoreFile` is set and leaves it unsigned otherwise, which is what CI builds. **Back the keystore and its password up** (a password manager): Play can reset a lost upload key, but only through a support request. |
| Let the `/release` skill upload to Google Play | Service account `play-publisher@kalorie-bf11c.iam.gserviceaccount.com`; Play Console → Users and permissions | The *Google Play Android Developer API* is enabled in the project. The account has no IAM role and no key file: the script impersonates it through `gcloud`, which needs `roles/iam.serviceAccountTokenCreator` on the account for the signed-in user. Invite its e-mail in Play Console with access to Kalorie only and the permission to release to production. Check with `node .claude/skills/release/scripts/play-upload.js --check`. |
| Compile against API 37 | Android app's `compileSdk` | [ADR 0037](adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md): ExportKit's PDF dependency refuses anything lower. |
| Consume the shared modules | Android app's `settings.gradle.kts` | Composite build, per [ADR 0037](adr/0037-shared-modules-target-ios-and-jvm-and-are-consumed-by-composite-build.md); the app lives in this repository, so the paths are relative to it. |

Apple sign-in on Android needs no Gradle or `google-services.json` change: it runs through Firebase's
web OAuth flow, using the Services ID and key from § Apple Developer portal and § Firebase Console.

Not covered because it is undecided: how the maintainer claim (§ Maintainer claim) is set for an
Android session — it is per-UID, so an account already claimed on iOS carries over once the same
Apple/Google account signs in.

## Crashlytics

No Firebase Console toggle is needed — unlike the Auth providers above, Crashlytics activates
itself on the first symbol/crash upload. Confirm it shows up in the console after the first
Release build that ships with the `FirebaseCrashlytics` product and the dSYM-upload Run Script
phase (see [design doc 0007](design/0007-crash-reporting-and-logging.md)). Collection is enabled
in Release and disabled in `DEBUG` (`AppDelegate.application(_:didFinishLaunchingWithOptions:)`).

On Android the app module applies the `com.google.firebase.crashlytics` Gradle plugin and depends on
`firebase-crashlytics`; collection is set in `KalorieApplication.onCreate` (on in release, off in debug).
Confirm a non-fatal error shows up in the console after the first release build. If R8 minification is
turned on later, the plugin uploads the mapping file on its own, but check that stack traces deobfuscate.

## Handling an account deletion request

Requests arrive by email from the page in [design doc 0015](design/0015-account-deletion-web-page.md).
Act only on mail sent **from** the account's sign-in address; never delete on a request that only
names an address.

1. Firebase Console → Authentication → Users → search the sender's email → copy the **User UID**.
   If there is no match, reply that no account exists for that address, and stop.
2. Delete the user subtree (covers `mealTypes`, `foodConsumed`, `favouriteFoods`, `myCreatedMeals`,
   `foodItemPortions`, `bodyWeights`, `settings`, `stats` and the `users/{uid}` document):
   `firebase firestore:delete users/<UID> --recursive --project kalorie-bf11c`
3. Firestore console → `foodItemSubmissions` → filter `submitted_by == <UID>` → delete each document.
4. Firestore console → `foodItemReports` → filter `reported_by == <UID>` → delete each document
   (ids have the form `<barcode>_<UID>`).
5. Authentication → the user → *Delete account*.
6. Reply to the requester that it is done.
7. Move the e-mail thread to Gmail's Trash, which Gmail empties after 30 days. The privacy policy promises
   deletion of e-mails no later than 30 days after handling; do the same for handled feedback mail.

The collection list must match `wipeFirestoreData` in both `DeleteAccountUseCase` files (iOS and
Android). Whoever adds a new per-user collection updates both places and this list.

Keeping the privacy policy true ([design 0021](design/0021-privacy-policy.md)): the policy
(`backend/hosting/privacy.html`), the deletion page, `wipeFirestoreData` and this list all describe the
same per-user data. A new per-user collection, a new SDK, analytics, or a Crashlytics user id changes
all of them and the Play Data safety / App Store App Privacy answers.

Deploy the page from `backend/` with `firebase deploy --only hosting`. Never run a bare
`firebase deploy`: it would redeploy the Firestore rules and indexes as well.

## Usage statistics

`scripts/usage-stats.js` prints aggregate usage numbers and writes nothing
([design 0041](design/0041-usage-statistics.md)). Run it from `scripts/`:

```sh
node usage-stats.js --key secrets/<service-account>.json [--since 2027-01-01] [--until <date>] [--now <date>]
```

- **Key:** for production, a service account with only the roles *Cloud Datastore Viewer* and *Firebase Authentication
  Viewer*, created once the privacy policy is in effect. For the test project, `secrets/kalorie-test-admin.json`.
- **Exclusion file:** `scripts/secrets/usage-stats-exclude.json`, ignored by git, in the form
  `{ "emails": [], "uids": [] }`. The script does not run without it. It holds the owner's own accounts and everyone who
  objected.
- **An objection by e-mail:** add the sender's address to `emails` and reply that it is done. An anonymous account cannot be
  found by e-mail.
- **Effective date:** production is refused before `ALLOWED_FROM` in the script. When the date in
  `backend/hosting/privacy.html` moves, change both.

## Test project (`kalorie-test`)

A second Firebase project for rehearsing backend and data-model changes before production
([design 0039](design/0039-test-firebase-project.md)). Alias `staging` in `backend/.firebaserc`;
`default` is still production.

### Console state

Keep it in step with production. Anything changed in one project's console is changed in the other.

| Setting | Value |
|---|---|
| Plan | Blaze, production's billing account; budget alert *Firebase Project kalorie-test*, 100 CZK a month at 50, 90 and 100 % |
| Firestore | `(default)`, `eur3` |
| Storage | `kalorie-test.firebasestorage.app`, `us-central1` |
| Authentication | Anonymous, Google, Apple |
| Apps | iOS `antoni.Kalorie`; Android `antoni.kalorie.staging` with the debug keystore's SHA-1 and SHA-256 |
| Functions | `europe-west1`, artifact cleanup policy of 1 day |
| App Check | Not enforced; register the debug token of every test build here, not in production |

### Local config files

Both are ignored by git, like the production ones. Download them with the Firebase CLI:

```sh
firebase apps:sdkconfig IOS 1:285134572754:ios:91012858191d973788710b --project kalorie-test \
  -o iOS/Firebase/Staging/GoogleService-Info.plist
firebase apps:sdkconfig ANDROID 1:285134572754:android:200e4882c3a4b03f88710b --project kalorie-test \
  -o Android/app/src/staging/google-services.json
```

### Building against it

- **iOS:** the *Kalorie Staging* scheme (build configuration `Staging`, a copy of Debug). The build
  fails if `iOS/Firebase/Staging/GoogleService-Info.plist` is missing. It has the App Store bundle id,
  so on a phone it replaces the installed store build.
- **Android:** the `staging` build type, `./gradlew :app:installStaging`. Package
  `antoni.kalorie.staging`, installed next to the store build.
- **A released version:** cherry-pick the commits that added the Staging configuration onto the
  release tag in a local branch, and build that. Never push the branch.

### Deploying

```sh
backend/deploy-staging.sh                 # Firestore rules and indexes, Storage rules, Functions
backend/deploy-staging.sh firestore:rules # any --only target
```

The script writes the rules to `backend/.staging/` with the bucket name replaced (rules cannot read the
project they run in) and refuses to run unless the `staging` alias is `kalorie-test`.

### Copying production's data

A managed export and import, 1:1 for Firestore, without Authentication accounts or Storage objects.
The export holds users' personal data: delete it as soon as the import is done.

```sh
gcloud firestore export gs://kalorie-test-firestore-transfer/<date> --project kalorie-bf11c
gcloud firestore import gs://kalorie-test-firestore-transfer/<date> --project kalorie-test
gcloud storage rm -r gs://kalorie-test-firestore-transfer/<date>
```

The bucket (EU, in `kalorie-test`) grants `roles/storage.admin` to both projects' Firestore service
agents. An import overwrites documents with the same path and keeps the rest; for a clean copy, delete
the data in `kalorie-test` first. An export costs one read per document. After the rehearsal the copy
was made for, delete the users' data:

```sh
firebase firestore:delete users --recursive --project kalorie-test
```

A maintainer claim in `kalorie-test` is set with `scripts/set-maintainer-claim.js` and a service
account key of `kalorie-test`.

## CI

`.github/workflows/ci.yml` runs on pull requests against `main`. A `changes` job
(`dorny/paths-filter`) decides which of the jobs below run:

| Job | Runner | Runs when a PR touches | What it does |
|---|---|---|---|
| `rules` | `ubuntu-latest` | `backend/`, `firestore-rules-tests/`, `fixtures/` | Firestore rules tests against the emulator |
| `kmp` | `ubuntu-latest` | `ExportKit/`, `MacroKit/`, `MealKit/`, `TextKit/` | `jvmTest` for every module, ExportKit Android AAR |
| `ios` | `macos-26` | `iOS/`, `scripts/build-kmp-framework.sh`, `fixtures/`, any KMP module | Builds the XCFrameworks, `xcodebuild test` |
| `android` | `ubuntu-latest` | `Android/`, `fixtures/`, any KMP module | `:app:ktlintCheck`, `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:assembleRelease` |
| `l10n` | `ubuntu-latest` | `localisation/`, the generated `Localizable.xcstrings` and Android `strings.xml`, the generator in `scripts/` | Fails when a generated string file differs from `localisation/strings.json` (ARCHITECTURE § 5.3); runs the generator's tests |

Any change under `.github/workflows/` runs every job. `docs/`, `TODO.md`, `README.md`, `CLAUDE.md`
and the Markdown files under `iOS/` and `Android/` run none.

The `main protection` ruleset requires a status check with context `test`. The final `test` job is
that gate: it depends on all the others, always runs, and fails unless every job the `changes` job
asked for succeeded (a skipped job passes only when no change required it). GitHub can cancel a job it
found no runner for without the gate seeing a failed or cancelled result, so the gate checks for
success. A new job needs an output of the same name in `changes`. Do not rename the gate, give it a
`name:`, or filter the workflow itself with `on.pull_request.paths` — the required check would stay
pending forever and block every merge.

Secrets (both base64 of the file):

- `GOOGLE_SERVICE_INFO_PLIST` → `iOS/Kalorie/Resources/GoogleService-Info.plist`
- `GOOGLE_SERVICES_JSON` → `Android/app/google-services.json`

A new Firebase project means updating both.

## Local build

`iOS/Kalorie/Resources/GoogleService-Info.plist` is required and is not in the repository.
Download it from the Firebase Console (Project settings → iOS app) and place it there.
