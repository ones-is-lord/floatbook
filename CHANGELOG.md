# Changelog

All notable changes to FloatBook. The app version lives in `app/build.gradle.kts`.

## 1.3.0 — About, credits & repo docs (versionCode 9)
- **New About page** (SETUP → About, Credits & License): app description, credits for
  Donnie Dukes and Black Tiger Computing, build credit, MIT license with full text,
  third-party font notices, privacy statement and upcoming additions.
- Repository restructured: README, LICENSE, CONTRIBUTING, CHANGELOG and a `docs/` set
  (features, architecture, design, building, privacy, fonts, roadmap).
- Added the Gradle wrapper and GitHub Actions build/release workflow; release APKs
  use a persistent signing key stored in repository Actions secrets.
- General-purpose wording: the app is framed as a notebook for all writing, not only
  clipboard work; hint text updated.

## 1.2.0 — Notebook identity (versionCode 8)
- Tagline removed; **FloatBook** shown larger in the page's top margin in a bundled
  handwritten face (Caveat).
- Header action tile renamed to **FLOATING MODE**.
- Section tabs moved from the bottom bar into a vertical rail in the left margin.
- **Title field is now the page's first ruled line** — transparent, same ruling and
  margin as the body, no separate box.
- New fonts: Handwriting (Caveat), Script (Dancing Script), Old English
  (UnifrakturMaguntia), Gothic (UnifrakturCook).
- Four extra accent colours: green, violet, orange, mint, blue (9 total).
- General note-taking hints in the pad and overlay.

## 1.1.5 — Rules on the writing line (versionCode 7)
- Rules are drawn exactly on each text baseline and continue down the page; the title
  and body ruling use the same origin as the text, including while scrolling.
- Removed the temporary alignment diagnostic that shipped in test builds.

## 1.1.4 — Pixel-aligned ruling fix (versionCode 6)
- Rules now follow the editor's extended padding and scroll offset (diagnostic build).

## 1.1.3 — Padding/scroll diagnostics (versionCode 5)
- Internal alignment reporting for the ruled editor.

## 1.1.2 — Notebook polish (versionCode 4)
- Adaptive composition-notebook launcher icon (cover, spine stitching, label, rules,
  red margin and ribbon), monochrome layer for themed icons.
- Storage wizard auto-opens once after onboarding when no SAF folder is linked.
- Font catalog with 12 system families, custom font import, long-press delete.
- Body text size control (12–22sp); rules follow the font.

## 1.1.1 — First-run walkthrough (versionCode 3)
- `OnboardingActivity`: overlay, accessibility (+ restricted settings), keyboard,
  storage, fonts, battery and notification steps in one page; replay from SETUP.

## 1.1.0 — Storage & exports (versionCode 2)
- SAF folder linking (`FloatBook/`), internal mirror, `Download/FloatBook` via
  MediaStore, and exports as .txt / .md / .json / .pdf.
- Storage wizard with format toggles and EXPORT NOW.

## 1.0.0 — Initial notebook (versionCode 1)
- Inverted ruled notebook with persistent multi-page tabs, save-or-delete on close,
  floating overlay pad with bubble/edge trigger, optional IME and clipboard vault.
