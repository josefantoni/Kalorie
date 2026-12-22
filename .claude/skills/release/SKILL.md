---
name: release
description: Release Kalorie to the App Store and Google Play - bump versions, one [RELEASE] commit per platform, open the PR, and after the merge build and upload the iOS archive and the Android bundle and open a page with copy buttons for the store release notes in English, Slovak and Czech. Use when the user asks for a new release, a new build for the stores, or "what's new" texts.
---

# Release

Optional arguments: a platform (`ios`, `android`; default both) and a version (`/release ios 1.7`).

Invoking the skill is the permission to commit, push the release branch, open its PR and, after the merge, upload the
builds and prepare the versions: in App Store Connect and as a **draft** release on Google Play. It is not a permission to merge the
PR or create tags. Sending a version for review needs the user's explicit yes in part 4. Releasing an approved version
to users is **always** done by the user, by hand, in both stores.

First `git fetch origin` and find where the release stands, then continue from there:

| State | Continue with |
|---|---|
| The user asks only for the store texts | Part 3 |
| An open `[RELEASE]` PR (`gh pr list --state open --search "RELEASE in:title"`) | Waiting for the merge, end of part 1 |
| The top of `origin/main` is a `[RELEASE]` commit and the user did not ask for another build | Part 2 |
| Otherwise | Part 1 |

## 1. Version bump and PR

1. The working tree must be clean. If it is not, stop and say what is in it.
2. For each platform, list what `origin/main` has gained since that platform's last release:
   ```
   git log --oneline "$(git log origin/main --grep='^\[RELEASE\]: iOS' -1 --format=%H)"..origin/main
   ```
   (`Android` for the other one). If a platform has nothing that changes its app, say so and leave it out, unless the
   user named it.
3. Choose the version without asking and say why: any user-visible `[FEAT]` bumps the minor version (1.6 → 1.7), fixes
   only bump the patch (1.6 → 1.6.1). A version from the user wins.
   - iOS build: 1 for a new version, +1 when the same version is built again.
   - Android `versionCode`: always the current one + 1.
4. Branch from `origin/main`: `release/ios-<version>-android-<version>`, or `release/<platform>-<version>` for one
   platform. For a repeated build of a version, append `-build-<build>`.
5. One commit per platform, iOS first. Check `git diff` before each: only version lines may change.
   ```
   node .claude/skills/release/scripts/bump-version.js ios 1.7 1
   git commit -am '[RELEASE]: iOS 1.7 (1)'
   node .claude/skills/release/scripts/bump-version.js android 1.7 18
   git commit -am '[RELEASE]: Android 1.7 (18)'
   ```
   The branch holds nothing but these commits.
6. Push and open a PR to `main` titled `[RELEASE]: iOS 1.7 (1), Android 1.7 (18)`, with a one-line body.
7. Give the user the PR link, then wait for the merge in the background (`run_in_background`), so that the release
   continues on its own:
   ```
   until s=$(gh pr view <number> --json state --jq .state) && [ "$s" != OPEN ]; do sleep 60; done; echo "$s"
   ```
   `CLOSED` means it was not merged: stop and ask. If the session ends meanwhile, `/release` picks it up again.

## 2. Store builds, after the merge

`git switch main && git pull --ff-only`, and check that the version files hold the released version. Do part 3 while
the builds run. Run the builds in the background and one after the other, because both compile the same KMP modules.
Build only the released platforms.

- **Android**, from `Android/`: `./gradlew :app:bundleRelease`. Then `jarsigner -verify` on
  `app/build/outputs/bundle/release/app-release.aab` must print `jar verified`. An unsigned bundle means the
  `kalorieUpload*` Gradle properties are missing (`docs/SETUP.md`).
- **iOS**, from `iOS/`. This path makes the archive show up in the Xcode Organizer:
  ```
  xcodebuild archive -project Kalorie.xcodeproj -scheme Kalorie -destination 'generic/platform=iOS' \
    -archivePath "$HOME/Library/Developer/Xcode/Archives/$(date +%F)/Kalorie 1.7 (1).xcarchive" -quiet
  ```
  Check the version and build in the archive's `Info.plist`. Then upload it, signed in with the account from Xcode:
  ```
  xcodebuild -exportArchive -archivePath "<archive>" -exportPath <scratchpad>/export \
    -exportOptionsPlist ../.claude/skills/release/scripts/ExportOptions.plist -allowProvisioningUpdates
  ```
  Warnings about missing dSYMs of third-party frameworks are expected. If the upload fails on signing in, `open` the
  archive and let the user upload it from the Organizer.

Upload the Android bundle once `notes.json` from part 3 exists, because the draft carries the release notes:
```
node .claude/skills/release/scripts/play-upload.js <scratchpad>/notes.json
```
Prepare the iOS version once its upload is done. In the background, because it waits until Apple has processed the build:
```
node .claude/skills/release/scripts/app-store.js <scratchpad>/notes.json <build>
```
It creates the version with a **manual** release, fills in the texts and selects the build. It sends nothing for review,
and it can be run again after a change of the texts.

Both scripts have a read-only `--check`, which lists the versions in the store. A 401 or 403 means the access to that
store is broken: `docs/SETUP.md` describes the setup. Until it is fixed, the user does that store's steps by hand from
the AAB path or the Organizer archive and the page from part 3.

An uploaded build number is used up in both stores. A new build of the same version needs a new bump and PR.

If a build fails, report the error. Never fix it on `main` or on the release branch.

## 3. Release notes

1. For each platform take the commits between the last `[RELEASE]` commit of the **previous version** and the new
   `[RELEASE]` commit. A repeated build of a version still describes everything since the previous version.
2. Keep only what a regular user of that platform notices. Leave out:
   - refactors, tests, docs, backend scripts, the website,
   - moderator and maintainer screens,
   - a fix of something that was itself added in the same range,
   - anything that exists only on the other platform. Look at the paths a commit touches when its title does not say.
3. Write 3 to 6 points, the most interesting first and fixes last. Say what the user gains, not how it was built. Name
   screens and features exactly as the app does in that language: look them up in `localisation/strings.json`.
   Czech and Slovak use *tykání*. Never mention AI. Slovak is a real translation, not Czech with changed letters.
4. App Store allows 4000 characters per language, Google Play 500, bullets included. Shorten the texts for Play.
5. Write `notes.json` to the scratchpad, without bullets (the script adds them). Leave out a store that is not released.
   ```json
   {
     "appStore": { "version": "1.7", "notes": { "en": ["…"], "sk": ["…"], "cs": ["…"] } },
     "play": { "version": "1.7", "notes": { "en": ["…"], "sk": ["…"], "cs": ["…"] } }
   }
   ```
6. Generate the page and open it in the browser:
   ```
   node .claude/skills/release/scripts/release-notes-page.js <scratchpad>/notes.json <scratchpad>/release-notes.html
   open <scratchpad>/release-notes.html
   ```
   Every Copy button matches one field in the store: App Store has one per language, Google Play takes all languages at
   once with their tags. Do not use `pbcopy` and do not offer the texts for copying from the terminal: it indents
   them, and the user would have to delete the spaces.
7. The scripts in part 2 put the texts into the stores, so the page is there to read them, and to copy them by hand when
   a script fails. When the user wants a change, edit `notes.json`, generate the page again and open it. Run
   `app-store.js` again for iOS. A Google Play draft that is already uploaded has to be edited in Play Console: the user
   pastes the new texts there.

## 4. Sending for review

When both versions are ready and the user has seen the texts, ask once: "Send iOS <version> and Android <version> for
review?" Send only after an explicit yes in reply to that question. An earlier approval does not count.
```
node .claude/skills/release/scripts/app-store.js --submit <version>
node .claude/skills/release/scripts/play-upload.js --submit <versionCode> --managed-publishing-is-on
```
- iOS: the script refuses a version that is not set to a manual release. Never change that setting.
- Android: with **Managed publishing** off (Play Console → Publishing overview), an approved version goes to users on
  its own, and the Play API cannot read the setting. The user turned it on in December 2026. Remind them in the question
  that it has to be on, and leave Android out if they say it is off.

## 5. After the user releases it

Do not raise `config/app.min_version_*` in Firestore as a part of a release. It is needed only when older versions have
to stop working, and only once the new version is live in that store: a version that is not published yet locks every
user out (`docs/SETUP.md`, *Raising the minimum app version*). When this release breaks compatibility with older ones,
say so and remind the user of this step.

## Final message

Keep it short: which builds were uploaded, what is left for the user, and anything that failed or was skipped.

After the approval the user releases both versions by hand:

- **App Store Connect:** Release this version.
- **Play Console:** Publishing overview → Publish.
