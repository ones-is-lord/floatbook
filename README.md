# FloatBook

**An inverted ruled notebook for Android — write anything, anywhere.**

FloatBook is a dark, high-contrast notebook that puts a real ruled page on your phone.
Every line of writing sits exactly on a ruled baseline, so the page behaves like paper
instead of a text box. Notes save as you type, every page is a tab you can come back to,
and a floating pad can be pulled over any app without leaving what you were doing.

- **Package:** `com.buddyapps.floatbook`
- **Version:** 1.3.0 (versionCode 9)
- **Min Android:** 8.0 (API 26) · **Target:** Android 16 (API 36)
- **License:** MIT — © 2026 Donnie Dukes, Black Tiger Computing

---

## Features

### The page
- **True ruled paper:** rules are drawn from the text layout's own baselines, so text
  always sits on the line at any font, size or wrap. No background image tricks.
- **Inverted notebook look:** white ink on an OLED-black page, a coloured margin rule,
  binder punch holes, and paper that keeps ruling empty space below the last line.
- **Title on the first line:** the title field is the page's first ruled line, not a box.
- **Multi-page tabs:** open pages stay open across restarts; closing a dirty page asks
  to save or discard.
- **Auto-save drafts:** notes persist while you type, quietly, without a save button.

### Writing tools
- **Full font catalog:** system families plus bundled handwriting (Caveat), script
  (Dancing Script), Old English (UnifrakturMaguntia) and Gothic/blackletter
  (UnifrakturCook). Import your own `.ttf`/`.otf` from storage.
- **Text size** from 12sp to 22sp; the rules follow the font automatically.
- **Accent colours:** cyan, crimson, amber, mono white, green, violet, orange, mint, blue.

### Floating mode
- Bubble or edge-tab trigger over any app; a compact inverted pad appears on top.
- Ultra-light panel: the pad collapses to a single bubble/edge strip when not in use.
- Optional Shizuku bridge for privileged paste/system actions.

### Clipboard (optional companion)
- Clipboard vault, history, and one-tap paste through the accessibility service or the
  FloatBook keyboard (IME). The notebook works fully without any of it.

### Storage & export
- Internal SQLite database for notes, drafts and open tabs.
- **Storage wizard** creates an accessible `FloatBook/` folder via the Storage Access
  Framework (SAF) and exports to it.
- Export formats: **.txt**, **.md**, **.json** (backup) and **.pdf** (paginated).
- Also writes to `Download/FloatBook/` through MediaStore on Android 10+.

---

## Screens

| Tab | What it is |
| --- | --- |
| **PAD** | The ruled page: title line, body, page tabs, folder/pin, save/copy/clip |
| **SAVED** | All saved notes, searchable, re-open into a tab |
| **CLIPS** | Clipboard history and pinned snippets |
| **DEV** | Diagnostics: Shizuku status, storage paths, export logs |
| **SETUP** | Fonts, colours, storage, permissions, About & license |

---

## Build from source

Requirements: JDK 17 and Android SDK Platform 36 (Build-Tools 36.0.0). The Gradle
wrapper downloads the required Gradle version.

```bash
# from the repository root
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Dependencies are the optional Shizuku client libraries
(`dev.rikka.shizuku:api` and `:provider`). Everything else is Android framework only —
no AndroidX, no third-party UI libraries, no PDF library (PDF export uses the platform
`PdfDocument` + `StaticLayout`).

See [docs/BUILDING.md](docs/BUILDING.md) for the on-phone build used during development.

---

## Project layout

```
app/src/main/java/com/buddyapps/floatbook/
  MainActivity.java              shell, PAD / SAVED / CLIPS / DEV / SETUP pages
  RuledEditText.java             baseline-aligned ruled editor (the core of the look)
  RuledPaperDrawable.java        ruled paper backdrop for list pages
  NotebookTheme.java             colours, accents, chips, typefaces
  Fonts.java                     built-in catalog + bundled/imported fonts
  FloatBookOverlayService.java   floating pad, bubble/edge trigger
  FloatBookImeService.java       optional keyboard
  FloatBookAccessibilityService.java  optional direct paste
  SafStorageManager.java         SAF tree, exports, backups
  ExportManager.java             txt / md / json / pdf writers
  FloatBookDb.java               SQLite: notes, pages, clips
  Prefs.java                     settings
  OnboardingActivity.java        first-run permission walkthrough
  AboutActivity.java             credits, license, privacy, roadmap
app/src/main/assets/fonts/       bundled OFL fonts
docs/                            documentation
```

Full details in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Documentation

- [Features](docs/FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Notebook design](docs/DESIGN.md)
- [Building](docs/BUILDING.md)
- [Privacy & data](docs/PRIVACY.md)
- [Fonts & licenses](docs/FONTS.md)
- [Roadmap](docs/ROADMAP.md)
- [Changelog](CHANGELOG.md)

---

## License

MIT License. See [LICENSE](LICENSE).

Bundled fonts are licensed under the SIL Open Font License 1.1; see
[docs/FONTS.md](docs/FONTS.md). The optional Shizuku API is © Rikka and distributed
under its own license.

---

## Credits

- **Created for:** Donnie Dukes
- **Company:** Black Tiger Computing
- **Design & code:** Buddy — on-device AI coding agent (OpenCode, Big Pickle model)
