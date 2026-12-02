# Design: In-app announcements in the notification list

- **Status:** Draft
- **Scope:** Cross-platform, iOS, Android
- **Date:** 2026-12-01

## Context and scope

The app has no way to tell existing users about a new feature. The owner does not want a slide or a sheet shown
at launch. The notification bell already exists for **every** user ([design 0031](0031-community-product-photos-and-notification-bell.md),
[design 0033](0033-user-notifications-for-own-reports-and-photos.md), `ARCHITECTURE.md` § 7.7): a dot on the
Dashboard toolbar, the `NotificationsView` sheet with one row per item, a detail, unread dots and swipe to hide.
For a non-maintainer it lists the user's own tickets (reports and photo suggestions).

This document adds a third kind of row to that list, an **announcement**: a short, fixed text about a new
feature, shipped inside the app binary. The first one announces the smarter daily goal setup of
[design 0037](0037-default-macro-split-by-weight-and-activity.md).

The boundary: the user's side of the notification list and the bell dot. The maintainer's moderation sheet, the
ticket data in Firestore and the onboarding are not changed.

## Goals

- A user who updates the app sees the bell dot, and an unread announcement row in the list.
- Opening the announcement marks it read; swiping hides it for good. Neither needs the network.
- An announcement is for users who already had the app before the release that brings it, whatever their
  account: anonymous, Google or Apple. A user who creates an account after the release never sees it, neither as
  unread nor in the list.
- Who counts as an existing user is decided by the **creation date of the account**, which both platforms
  read locally from Firebase Auth (no network, no extra read). An existing account that signs in on a new phone
  therefore sees the announcement, which is harmless. Accepted: a user who signs out and continues with a new
  anonymous account has a recent account and does not see it. Signing out is rare, and the
  rule is expected to be removed within about a year, once the app has no meaningful pre-release audience.
- An announcement shows only on the platform whose build contains the feature it describes.
- No backend change: no collection, no rules, no index, no extra read.
- The bell dot for an announcement does not depend on the 24-hour ticket gate or on a ticket fetch succeeding.

## Non-goals

- Sending an announcement without a release (remote content). See *Alternatives considered*.
- Push notifications, a launch slide, a badge count.
- Images and links in the detail.
- Syncing the read state across devices or accounts. It is device-local.
- Showing announcements to the maintainer (see *Decisions taken during implementation*).
- Targeting a subset of users (by locale, by whether they have a goal).
- Offline behaviour beyond what falls out naturally. The app is online-only.

## Design

### The announcement list

- A small value type `Announcement` per platform: `id: String`, `publishedAt` (a fixed date), `titleKey`,
  `bodyKey` (or the generated `L10n` accessors directly).
- A fixed list in code, **one per platform** (`Announcements.all`), because the two platforms release on their own
  schedules (root `CLAUDE.md`, *Commit Conventions*). An announcement is added to a platform's list in the same
  release that ships the feature on that platform.
- The id is stable and never reused, e.g. `goals_2026_12`. The same id on both platforms is fine and wanted.
  It is made of lowercase letters, digits and underscores only, because it is part of the string keys and an
  Android resource name allows no hyphen.
- `publishedAt` is the release date **on that platform**, so the same announcement can carry different dates on
  iOS and Android. It is set when the release goes out, not when the code is written (see *New accounts do not
  get old announcements*).
- Copy lives in `localisation/strings.json` (CS / EN / SK, *tykání*, `ARCHITECTURE.md` § 5.3), keys
  `notifications_announcement_<id>_title` / `_body`.
- An announcement is removed from the list after it has been out for about two releases. Its read/hidden id can
  stay in the store; an unknown id is ignored.

### `AnnouncementsStore`

Device-local, keyed by device, **not** by uid (an announcement is about the app, not the account), modelled on
`ReviewPromptStore` (iOS `UserDefaults`, Android `SharedPreferences`):

- `seenIds: Set<String>`, `hiddenIds: Set<String>`.
- A protocol and a fake, as `UserNotificationsStoreProtocol` / `UserNotificationsStoreFake`.

An announcement is **visible** when its id is not in `hiddenIds` and its `publishedAt` is after the account creation date (below),
and **unread** when it is visible and its id is not in `seenIds`.

### New accounts do not get old announcements

Rule: an announcement is shown only when `publishedAt` is **after the creation date of the current account**
(`AuthProviderProtocol.creationDate`: iOS `user.metadata.creationDate`, Android
`user.metadata.creationTimestamp`). An unknown date (no signed-in user yet) keeps the announcement visible.

Rejected: the install date. Android has `PackageInfo.firstInstallTime`, but iOS has no API and the only proxy
(the creation date of the Documents directory) could not be verified across updates and backup restores. The
account date is one mechanism for both platforms.

Why `publishedAt` is per platform: with one shared date, a platform that releases later loses its own users.
Example: iOS ships `goals_2026_12` on 1 December, Android on 20 December. A user who starts with the Android app on
10 December gets the build without the feature; after the update on 20 December the feature is there, but the
account (created 10 December) is later than a shared `publishedAt` of 1 December, so the announcement is never shown.

A smaller window of the same kind stays: during a phased release (App Store) or a staged rollout (Google Play)
a user can still start with the previous build after `publishedAt`, and then misses the announcement after the
update. Accepted, see *Risks*.

Rejected for this rule: marking everything seen when the onboarding finishes. Existing accounts are resolved by
the onboarding **silently** on their first launch of the version that introduced it (`onboardingStart` →
*resolveSilently*, design 0036), a reinstall of an existing account gets no onboarding, and an anonymous user after
sign-out gets none either (0036 *When it is decided*, 5). Hooking there would either hide the announcement from
updating users or show old ones to reinstalls.

### The bell dot (`NotificationBellViewModel`)

For a non-maintainer, `hasPendingNotifications` becomes *unread ticket* **or** *unread announcement*:

- The announcement part is a synchronous local check, evaluated on every `refreshDot`.
- It must hold even when `isCheckDue` is false (today `refreshDot` sets the dot to `false` and returns) and when
  `fetchUserNotifications` throws (today the dot becomes `false`). Both early exits must be changed so they keep an
  unread announcement lit.
- The maintainer branch is unchanged.

### The list (`NotificationsViewModel`)

- `Row.Kind` gets `.announcement(Announcement)`; the row id is `announcement/<id>`, which cannot collide with
  `<collection>/<documentId>`.
- `loadUserNotifications` merges visible announcements with the ticket rows, sorted by date (`publishedAt` for an
  announcement, `lastEventAt` for a ticket), newest first.
- **A failed ticket fetch still shows the announcements** (today the function returns before building any rows).
  The error alert stays.
- `isHideable` and `isUnread` cover the new kind.
- `onDetailShown` for an announcement writes to `AnnouncementsStore.seenIds`; `onHideTapped` writes `hiddenIds`.
  No Firestore write, so no failure path and no restore-with-alert.
- `notificationsStore.mayHaveUnread` stays about tickets only; it must not be set from announcement state, or it
  would bypass the ticket gate. Today three places recompute it from all rows with `isUnread`: after a withdraw,
  after a hide and in `markSeenLocally` (iOS `rows.contains(where: \.isUnread)`, Android
  `_rows.value.any { it.isUnread }`). Once `isUnread` covers announcements, all three must count ticket rows
  only. Example: the user hides a read ticket while an unread announcement stays in the list; counting all rows
  would store `mayHaveUnread = true`, `isCheckDue` would then be true on every foreground and the tickets would
  be fetched each time.
- The empty state (`notifications_empty`) shows only when there are neither tickets nor visible announcements.

### The row and the detail

- The row: a kind icon (e.g. a sparkle or megaphone SF Symbol / Material icon), the announcement title, the date,
  the unread dot. No state label.
- The detail: a new, simple screen (`AnnouncementDetailView` / Composable of the same name), a card stack with the
  title and the body, built from the existing section components (iOS `List` + `Section`, Android `SectionStack`).
  It reuses the presentation of `UserNotificationDetailView`; it does not fork a new layout. No *Withdraw*.
- An announcement may carry one **action**, shown as a bottom-pinned `PrimaryButton` (`Announcement.Action`).
  The first one is `openGoals`: it dismisses the notification sheet and, once the sheet is gone, pushes the
  daily goals screen from the Dashboard (`DashboardViewModel.onNotificationsOpenGoalsRequested` /
  `onNotificationsDismissed`). Opening the detail has already marked the announcement seen, so the button does not
  change the read state.
- **Spotlight on the goals screen.** Every time the button is tapped, the goals screen opens with the *weekly
  activity* section expanded (also when it is remembered and would be collapsed), scrolls to the muscle switch and
  dims the screen around it with a bubble that explains it (`goals_muscleFocusSpotlight_title` / `_message`). It
  is the same `SpotlightView` as the sign-in bubble on the Dashboard, generalised to a rounded-rectangle cutout and
  to texts passed in. Tapping anywhere, or fifteen seconds without a screen reader, dismisses it; it never flips the switch,
  because that rewrites the macros (design 0037). Opening the goals by hand shows no bubble.

### First announcement

Id `goals_2026_12`, shipped with the release of `feat/macro-split-by-weight` on each platform. Proposed copy:

| | Title | Body |
|---|---|---|
| cs | Chytřejší nastavení cílů | Při nastavení denního cíle ti teď navrhneme bílkoviny podle tvé váhy, aktivity a toho, jestli chceš budovat svaly. Hodnoty, které můžeš upravit, jsou nově zvýrazněné. |
| en | Smarter goal setup | When you set your daily goal, we now suggest protein based on your weight, activity and whether you want to build muscle. The values you can edit are now highlighted. |
| sk | Šikovnejšie nastavenie cieľov | Pri nastavení denného cieľa ti teraz navrhneme bielkoviny podľa tvojej váhy, aktivity a toho, či chceš budovať svaly. Hodnoty, ktoré môžeš upraviť, sú novo zvýraznené. |

The button label, key `notifications_announcement_goals_2026_12_action`: cs *Zkontrolovat nový denní cíl*, en
*Check your new daily goal*, sk *Skontrolovať nový denný cieľ*.

The SK copy should be proofread by a native speaker. The same text can serve as the store's *What's New*.

### Tests (both platforms, same cases)

- The dot is on for an unread announcement while the ticket gate is not due, and while the ticket fetch throws.
- The dot is off once the announcement is seen, with no unread ticket.
- An announcement published before the account was created is neither listed nor counted.
- A failed ticket fetch still lists announcements.
- Opening the detail marks it seen; hiding removes the row and it does not return after reload.
- Seeing an announcement does not touch `UserNotificationsStore.mayHaveUnread`.
- Hiding or withdrawing the last unread ticket, and seeing it, sets `mayHaveUnread` to `false` while an unread
  announcement stays in the list.

### Order of work

1. Copy in `strings.json`, regenerate the platform string files.
2. iOS: `Announcement`, `AnnouncementsStore`, account creation date, bell, list, row, detail, tests.
3. Android: the port, same names and tests.
4. `ARCHITECTURE.md` § 7.7: a paragraph on announcements.

## Decisions taken during implementation

The questions that were open in the draft, with what the code does:

1. **Existing-user rule.** The account creation date from Firebase Auth on both platforms (see *New accounts do not
   get old announcements*). An unknown date keeps the announcement visible.
2. **Maintainer.** Announcements are not shown to the maintainer, whose bell is the moderation sheet (a test
   pins it).
3. **Gate interaction.** `mayHaveUnread` is ticket-only (`isUnreadTicket`), the dot is recomputed from the local
   announcement state on every `refreshDot`, including both early exits. Covered by the tests above.
4. **Sort order.** Plain date order, newest first, no pinning of unread announcements.
5. **Expiry.** Removal from the code after about two releases, no hard end date.
6. **`publishedAt`.** Set to the release day on the platform when the release is prepared (`goals_2026_12`:
   4 December 2026 on both platforms). It is edited in the release branch if the day moves.

## Alternatives considered

- **A launch slide / sheet.** Rejected by the owner: it interrupts the user.
- **A Firestore `announcements` collection.** Allows sending without a release, but needs rules, a platform and
  minimum-version filter (the platforms release separately), a read on foreground or another gate, and an
  authoring path. Roughly double the work, for a need the app does not have: an announcement always comes with
  a release.
- **Read state in Firestore per user.** Syncs across devices, but costs writes and reads for a low-value state.
- **Marking all announcements seen after the onboarding.** Rejected, see *New accounts do not get old
  announcements*.

## Cross-cutting concerns

- **Privacy:** nothing leaves the device.
- **Stores:** no review guideline concern; in-app news is ordinary content.
- **Migration:** none. An empty store means "nothing seen", which is the intended state for updating users.
- **Localisation:** CS / EN / SK, *tykání*.

## Risks

- **The dot is missed** → the announcement reaches fewer users than a slide would → accepted by the owner; the
  same text also goes to the store's *What's New*.
- **The dot does not light up** because of a ticket-gate early exit → the feature silently does nothing → the
  two dot tests above.
- **A platform announces a feature it does not have yet** → confusing copy → per-platform lists, added with the
  feature's release.
- **A user starts with the previous build during a phased release or staged rollout** → the account is created after
  `publishedAt`, so the announcement is not shown after the update → accepted: the window is days, and the same
  text is in the store's *What's New*.
- **An announcement silently keeps the ticket gate open** because a recompute of `mayHaveUnread` counts it as
  unread → a ticket fetch on every foreground → ticket-only recompute and its test above.

## Outcome

To be filled in once implemented.
