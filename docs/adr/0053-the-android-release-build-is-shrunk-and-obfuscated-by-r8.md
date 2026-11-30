# 0053. The Android release build is shrunk and obfuscated by R8

- **Status:** Accepted
- **Scope:** Android
- **Date:** 2026-11-30

## Context

The Android release build was first configured without minification. [Design 0007](../design/0007-crash-reporting-and-logging.md)
records that state in its Outcome: release builds are not minified (`isMinifyEnabled = false`), so the
Crashlytics plugin uploads no mapping file. On 2026-10-16, before the first Google Play release, R8 was
turned on to shrink and obfuscate the release build. No document recorded that, so the design doc
describes a build that no longer exists. Every Google Play release, from 1.0 on, was built with R8.

R8 removes code nothing appears to call and renames what remains. Code that looks a class or a member
up by name at run time is invisible to it, so it can work in a debug build and crash in a release
build. The app avoids that for Firestore documents: they are decoded with `kotlinx.serialization`,
whose serializers are generated at compile time, not with Firestore's reflection-based `toObject()`.

## Decision

The `release` build type sets `isMinifyEnabled = true` and `isShrinkResources = true`, with
`proguard-android-optimize.txt` and the app's `proguard-rules.pro`. Those rules keep the
`kotlinx.serialization` serializers and companions of every class under `antoni.kalorie`, so the DTOs
keep decoding after obfuscation.

The Crashlytics Gradle plugin uploads the R8 mapping file with each release build, so crash reports
can be deobfuscated.

## Consequences

- The published app is smaller and harder to read when decompiled.
- A release build can fail where a debug build works. CI runs `:app:assembleRelease`, which catches
  a class R8 cannot resolve at build time, but not a lookup by name at run time. Click through a
  release build before publishing, mainly data loading, sign-in and export.
- New code or a new dependency that reads classes or members by name (Firestore `toObject()`,
  `Class.forName`, a library without its own consumer rules) needs a keep rule in
  `proguard-rules.pro`. A new `@Serializable` type under `antoni.kalorie` is covered already.
- Crash reports in Crashlytics are readable only if the mapping file of that build was uploaded. A
  release built without the plugin's upload step shows obfuscated stack traces.
- Do not turn minification off to work around a crash in the release build. Add the missing keep
  rule instead.
