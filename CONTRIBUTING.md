# Contributing to FloatBook

FloatBook is a small, deliberately dependency-light Android app. Contributions are
welcome; please keep the following in mind.

## Ground rules

- **No new UI or PDF dependencies.** Platform views and `PdfDocument` only. The APK is
  intentionally tiny and must build offline.
- **Keep the notebook look.** Colours, spacing and type come from `NotebookTheme`; do
  not hard-code new hex values in layouts or activities.
- **The ruled page is the product.** Any change touching `RuledEditText` must keep every
  rule glued to a text baseline at all fonts, sizes and line wraps.
- **Local first.** No analytics, no telemetry, no network code for user content.
- **Small commits** with a clear message; update `CHANGELOG.md` for user-facing changes.

## Workflow

1. Fork / branch from `main`.
2. Build: `./gradlew :app:assembleDebug`.
3. Test on a device: onboarding, pad typing, font switching, floating pad, export to
   `.txt/.md/.json/.pdf`, and the About page.
4. Open a pull request describing what changed and how you verified it.

## Style

- Java 17, 4-space indent, braces on the same line.
- One class per file, package `com.buddyapps.floatbook`.
- Prefer `NotebookTheme.dp(this, …)` over raw pixels.
- Keep activities thin; put storage/format logic in managers (`ExportManager`,
  `SafStorageManager`, `FloatBookDb`).

## Reporting bugs

Include the app version (SETUP → About shows versionName/versionCode), the Android
version and device, and the steps to reproduce. For ruling or layout issues, mention the
font and text size in use.
