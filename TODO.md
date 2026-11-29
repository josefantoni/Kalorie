# Kalorie — TODO

## Android platform pitfalls

Found 2026-11-29 while looking for behaviour an iOS developer does not expect on Android. Handle **one item at
a time**: first explain the problem, then the proposed solution, wait for the owner's decision, and afterwards
explain how it was solved — the owner wants to learn from each one. Ask before using the emulator
(`Android/CLAUDE.md` forbids it otherwise) and before writing anything to the account or the catalogue.
Reference: the configuration change fix of the add food sheet (PR #207).

### Process death and configuration changes

- **The new food form is lost when the process is killed** — the agreed next step, scoped to the new food form
  only. Reproduced: open the form, type a name, *Take photo*, run `adb shell am kill antoni.kalorie` while the
  camera app is in front, confirm the photo. The app returns to an empty Dashboard without any message, name and
  photo are gone and the JPEG stays in `cacheDir/photos`. Without the kill the same flow works. How often real
  devices kill the process is unknown. Cause: `TakePicture` runs in another app; the result is delivered only
  when `rememberLauncherForActivityResult` in `FoodPhotoSource` is composed again, and nothing reopens the path
  to it, because `showAddFoodSheet` and the form live only in view models (no `SavedStateHandle` anywhere).
  Rejected for now: capturing in-app with CameraX (it would change the system camera decision of
  [design 0022](docs/design/0022-food-photos.md) and not cover the gallery or app switching). Check how
  `SavedStateHandle` reaches a view model owned by `rememberViewModelStoreOwner()`. To save:
  - `DashboardViewModel.showAddFoodSheet`;
  - `DashboardViewModel.selectedDay` — a cold start sets it to today, so a restored sheet could log to the
    wrong day;
  - `AddFoodSheetViewModel`: `mode`, `isReviewPushed`, `recognizedFields`, `rejectionReasonBeingEdited` and
    `editingSubmissionId` (without it an edit of a rejected submission would be sent as a new one);
  - all of `formInput`, including the name language, portions and measure. A local photo is too large for the
    `Bundle`: keep it in a file and save the path. A remote photo needs only its URL;
  - `pendingCameraFile` is already `rememberSaveable`.

  Not saved: search text and results, favourites, loading state, alerts, confirmation dialogs, scanners and the
  quantity screen. Verify by hand: kill during the camera, then also the next item.
- **A lost photo can turn up on another food** — after the kill above, a *new* food opened later already had a
  photo nobody added to it, and the orphaned file was gone. The likely reason (not confirmed in a log) is that
  the undelivered camera result goes to the next launcher registered under the same key. A user could submit a
  food with another product's photo. Must be covered by the fix above and tested on its own.
- **Other camera and gallery entry points after a process death** — the photo suggestion from the thumbnail and
  the moderation catalogue editor use the same `FoodPhotoSource`. They probably lose the photo too; not tested.
  Less typed work is at stake there. The gallery picker was not tested either.
- **Sheet view models lost on configuration change** — `rememberDialogViewModelStoreOwner()` keeps its store in
  `remember`, so rotating, switching dark mode or changing the language recreates the view model and drops what
  the user typed. The add food sheet now uses the library's `rememberViewModelStoreOwner()`; settings, account,
  notifications, export, support, the meal editor (also when embedded in the add food sheet) and the moderation
  screens still use the old one. Move them one at a time, each only after checking that its view model holds no
  callback capturing a composable's scope, that its `onAppear` does not overwrite edits when it runs again, and
  that the flag presenting it survives recreation (a flag in `remember` would also leave the old view model
  behind for the next opening). Delete `DialogViewModelStoreOwner` with the last one.
- **Pushed screens may already hold stale callbacks** — suspicion, not checked. View models in a `NavDisplay`
  with `rememberViewModelStoreNavEntryDecorator()` already survive a configuration change. Any of them that
  keeps a lambda capturing `rememberCoroutineScope()` would launch into a cancelled scope afterwards and
  silently do nothing. Start with the Dashboard destinations and `FoodQuantityViewModel`.
- **A rotation can cancel work in flight** — from the code, not reproduced. Saves and uploads launched from a
  composable's scope are cancelled when the activity is recreated, which for a food submission could stop the
  photo upload or the write half way. Check every write started from a view. Adding food has a second effect:
  if the rotation lands between sending the write and its confirmation, the sheet stays on the quantity screen
  with *Add* enabled again, and a second tap logs the food twice (every save gets a new id). The add food sheet
  keeps its state since PR #207, so the retry is one tap away. Submitting a new food can create two pending
  submissions the same way.
- **Configuration change sweep** — landscape is allowed on both platforms, so a rotation is a normal case. With a sheet, an alert and typed text open, rotate, switch the theme, the
  language and the font size; whatever lives only in `remember` is lost. *Don't keep activities* in the
  developer options is the cheapest check, but it does not replace `am kill`: objects held in memory survive it.
  Restoring navigation, onboarding or open sheets after a process death is deliberately not planned (iOS does
  not do it either); the onboarding does restart at the welcome screen.

### Other areas, not investigated yet

- **Back gesture and closing sheets** — iOS has `interactiveDismissDisabled`; an Android sheet can be closed by
  dragging, by tapping outside and by system back, and each path needs its own guard. Only some sheets guard
  against it (Settings while editing). In every sheet with a form: type something and try all three, also back
  from nested screens and while a save is running.
- **Keyboard** — it differs per vendor and keyboard app, the decimal separator may be a dot or a comma and some
  offer no comma. On a small screen with Czech or Slovak, enter `1,5` and `1.5` in every numeric field, and
  check that the last field and the save button are reachable.
- **Auto backup** — the manifest sets neither `allowBackup` nor backup rules, so auto backup is on. A reinstall
  or a new phone may restore `SharedPreferences` (hidden hints, suppressed onboarding). Check what it does to
  the Firebase sign-in.
- **Release build** — R8 (`isMinifyEnabled`) removes and renames code, so something can work in debug and crash
  for users. Click through a release build before publishing: data loading, sign-in, export.
- **Devices** — three-button and gesture navigation, display cutouts, an old emulator (`minSdk` 26), Samsung's
  keyboard and permission behaviour.
- **Launch window leftovers** — the dark mode splash fix (PR #206) was checked only in dark mode; the light mode
  launch and a device below Android 12 were not.

### Still unverified from PR #207

- Submitting a new food to the catalogue (the sheet must close after the confirmation) was not tried on a
  device; it sends a real submission to moderation.
- The manual checks ran before the rebase onto `main` with the onboarding, which also changed
  `AddFoodSheetView`. Repeat at least: rotate, save a food, the Dashboard updates.

## Planned features

- **Support development (tips)** — designed in [design 0023](docs/design/0023-support-development-tips.md) and
  implemented on both platforms and switched off by `Constants.Tips.isEnabled`, so the apps ship without
  tips. Blocked on the owner's trade licence being suspended: income from the stores
  likely counts as business income, so decide with an accountant before enabling. To enable: renew the
  licence, create the Play payments profile and the three consumable products (`tip_small`, `tip_medium`,
  `tip_large`), accept the App Store Connect *Paid Apps* agreement and create the same products (neutral
  names, Czech + English descriptions), switch the App Store Connect DSA status from *not a trader* to *trader* (an address, phone and email are then published on the product page) and make the Play listing consistent, then set `Constants.Tips.isEnabled` / `IS_ENABLED` to `true` on both platforms and restore the tips paragraph in
  `backend/hosting/privacy.html` (Apple / Google process the payment, the app receives no card or purchase
  data) and test a real purchase from Internal testing with a license tester.
- **Dashboard read cost** — not urgent. Firestore bills per document read, and the dominant cost is the
  whole-month `foodConsumed` load on cold launch and pull to refresh
  ([ADR 0015](docs/adr/0015-dashboard-caches-a-month-and-derives-the-day.md)): ~300 documents per load at
  ~10 entries a day. Foreground returns, saves, deletes and copies already reload one day only
  ([ADR 0041](docs/adr/0041-dashboard-reloads-only-the-affected-day-after-a-write-or-foreground.md)). A rough
  estimate for 300 active users (2 cold launches a day) is ~180,000 month-load reads a day, i.e. about
  1.5–2 USD a month above the free tier. Revisit if the user count grows by orders of magnitude. The
  cheapest cut then is loading only the selected day on cold launch and the month lazily (about −75 % of
  reads, but the calendar dots arrive late); a per-month `activeDays` document would give the dots for
  1 read but must be kept in sync on every write. A snapshot listener does not help (resume tokens last
  ~30 minutes).
- **Google Search Console follow-up (from 2026-11-27)** — the property `https://kalorie-official.web.app/` is
  verified by `backend/hosting/google0ef1b9c5fae18000.html` (never delete it, or verification is lost).
  `/` and `/sk/` are indexed, each with its own canonical, so `/sk/` is not a duplicate of `/`. Still open:
  - `sitemap.xml` showed *Couldn't fetch* until 2026-11-26, when it was resubmitted. Check that *Sitemaps*
    shows *Success* with 6 discovered pages; if it still fails, remove and resubmit it.
  - `/en/` is unknown to Google. *Request indexing* for it in *URL inspection* (the daily quota ran out on
    2026-11-26), then check that its Google-selected canonical is the inspected URL.
  - *Pages* was still processing on 2026-11-26; check which URLs are indexed.
- **Merging the daily goal changes with the onboarding (`fix/daily-goal-kcal-consistency` + `feat/onboarding`)** —
  not urgent until the second of the two branches is merged, but required then. A trial merge on 2026-11-27 conflicts
  in `iOS/Kalorie/Features/DailyGoals/DailyGoalsView.swift` and
  `Android/app/src/main/java/antoni/kalorie/features/dailygoals/DailyGoalsView.kt`. While resolving, on both platforms:
  - The onboarding goal step MUST show the out-of-range section (`kcalOutsideRangeSection` /
    `KcalOutsideRangeSection`) with its checkbox. The step shows only the goal card and a pinned Save, so without the
    section a goal outside the −10 % to +10 % variants leaves Save disabled with nothing to tick.
  - Decide whether the onboarding Save asks for the confirmation too. Its button calls `onSaveTapped` directly, while
    the pushed screen opens the dialog (`isSaveConfirmationVisible`). Recommendation, not yet confirmed by the owner:
    no dialog in the onboarding. If it gets one, the iOS alert has to be attached to the list the onboarding shows.
  - Keep the calls of `onKcalEditingEnded` in both views: on focus loss of the kcal field and on the Save button before
    the dialog opens. The onboarding goal step needs the focus one too, or a typed goal rescales the grams only on a
    macro step, the mode control or Save. No unit test covers the views.
  - Afterwards run the tests on both platforms and check the onboarding goal step by hand with a goal outside the range.
