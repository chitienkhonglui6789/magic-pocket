# ADR-0001: 3-Module Architecture, Manual DI, and Zero Third-Party SDKs

- **Status:** Accepted
- **Date:** 2026-12-04
- **Context:** Magic Pocket is an offline-first Vietnamese personal expense tracker whose core promises are sub-500 ms cold startup, <12 MB release APK size, 100% local privacy (zero `INTERNET` permission), and strong testability of monetary/timezone/backup invariants.

## Options Considered
1. **Single `:app` module with Hilt:** Fast initial wiring, but mixes Room/Android framework types into domain rules, slows cold start/annotation processing, and requires Robolectric for pure business logic tests.
2. **Feature-per-module Gradle setup + Hilt:** Clean boundaries, but introduces unnecessary Gradle configuration overhead for a small focused app.
3. **3-module setup (`:domain` JVM, `:data` Android, `:app` Compose) + manual DI (`AppContainer`) + separate `:benchmark`:** Compiler-enforced JVM isolation for money/time/use-cases, minimal startup/APK overhead, and zero DI reflection/code-gen.

## Decision
- Use `:domain` (pure Kotlin/JVM, zero Android/AndroidX imports), `:data` (Room with `exportSchema = true` and explicit migrations, DataStore, SAF JSON/AES-GCM backup, CSV export), `:app` (Jetpack Compose, Glance widget, Quick Settings Tile, WorkManager, BiometricPrompt, manual `AppContainer` DI with non-cross-importing feature packages), and `:benchmark` (`com.android.test` Macrobenchmark).
- Include zero third-party analytics, crash-reporting, ad, or network SDKs. Strip any transitive `android.permission.INTERNET` via `tools:node="remove"` and verify the merged release manifest in CI.

## Consequences
- `:domain` unit tests run on pure JVM in seconds.
- `Application.onCreate` remains lightweight (`<500 ms` cold-start budget), and `assembleRelease` outputs an ~3.75 MB minified APK.
- All new features must respect package boundaries (no cross-feature imports in `:app`) and route transaction creation through `AddTransaction`.
