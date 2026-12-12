# Architecture

FloatBook is a single-module Android app written in Java, with no AndroidX or
third-party UI/PDF dependencies (only the optional Shizuku client libraries).

```
┌────────────────────────────────────────────────────────────────────┐
│ MainActivity                                                        │
│  ├─ top margin: handwritten wordmark + FLOATING MODE tile           │
│  ├─ left rail: PAD / SAVED / CLIPS / DEV / SETUP                    │
│  └─ bodyContainer (ruled paper) → one of five page renderers        │
│        PAD: page tabs, meta, RuledEditText title + body, actions    │
└───────────────┬───────────────────────────────┬────────────────────┘
                │                               │
        FloatBookDb (SQLite)              Prefs (SharedPreferences)
                │                               │
        ExportManager ──► MediaStore/legacy      Fonts (catalog/cache)
        SafStorageManager ──► SAF tree
                │
   FloatBookOverlayService (foreground, bubble/edge tab + panel)
   FloatBookImeService (optional keyboard)
   FloatBookAccessibilityService (optional paste)
   ShizukuBridge (optional)
```

## Key classes

| Class | Responsibility |
| --- | --- |
| `MainActivity` | App shell, the five sections, pad editor, title line, modals (close page, storage wizard), font import result |
| `RuledEditText` | `EditText` that overrides `onDraw` to paint rules from the layout's baselines, margin rule and punch holes |
| `RuledPaperDrawable` | Ruled page background for list/dialog surfaces (SAVED, CLIPS, DEV, SETUP, onboarding, about) |
| `NotebookTheme` | Palette, nine accents, dp helper, chip/button/box factories, body + heading typefaces |
| `Fonts` | Built-in catalog (system families + bundled assets), custom font import into `filesDir/fonts`, Typeface cache |
| `FloatBookOverlayService` | Foreground service, bubble/edge trigger, draggable panel, its own ruled editor, refresh-theme action |
| `FloatBookImeService` | Optional input method exposing the pad and clipboard row |
| `FloatBookAccessibilityService` | Optional paste-into-field helper and edge-button launcher |
| `SafStorageManager` | Persist SAF tree URI, create `FloatBook/`, write exports/backups, summaries |
| `ExportManager` | txt/md/json/pdf serialisation, MediaStore writes with de-duplication, legacy paths |
| `FloatBookDb` | SQLite schema and CRUD for notes, open pages, clips; draft persistence |
| `Prefs` | Typed preference access: accent, font, text size, onboarding flag, trigger mode, SAF flags |
| `OnboardingActivity` | First-run/replay permission walkthrough |
| `AboutActivity` | Credits, license text, third-party notices, privacy, upcoming features |
| `SafPickerActivity` | Translucent host for `ACTION_OPEN_DOCUMENT_TREE` and result handling |
| `ShizukuBridge` | Optional Shizuku lifecycle and permission request |

## Data model (SQLite)

- `notes` — saved notes (title, content, folder, pinned, timestamps).
- `open_pages` — the tab strip: draft title/content, folder, pinned, dirty flag, order.
- `clips` — clipboard history and pinned snippets.

`OpenPage.dirty` drives the save-or-discard prompt when a tab is closed. A debounced
`updateOpenPageDraft` call keeps drafts fresh without writing on every keystroke;
`flushPendingDraft()` runs on pause, tab switch and page close.

## The ruled page

`RuledEditText.onDraw` draws first, then lets `TextView` draw the text:

1. `top = getExtendedPaddingTop()` is the same origin `TextView` uses for its layout.
2. For each layout line `i`, draw a rule at `top + layout.getLineBaseline(i)`.
3. Continue rules below the last line at the layout's line pitch until the view bottom.
4. Draw the vertical margin rule and punch holes on the same origin.
5. Paint the editor background first? No — the view background is plain black and the
   rules are painted over it, then text on top, so glyphs sit *on* the rule.

The body starts directly below the one-line title editor with no gap, and both use the
same text size and line spacing, so the rule sequence is continuous from title to body.

## Overlay and services

The overlay builds its panel with the same widgets (`RuledEditText`,
`NotebookTheme.makeChipButton`, `RuledPaperDrawable`). A foreground service notification
is required by Android; the panel collapses to the bubble/edge tab and sets
`FLAG_NOT_FOCUSABLE` unless the user asks to type. Theme changes are pushed with
`ACTION_REFRESH_THEME` rather than restarting the service.

## Storage strategy

1. **Internal** — SQLite plus an internal mirror in `filesDir` (always available).
2. **SAF** — an `ACTION_OPEN_DOCUMENT_TREE` grant, persisted, with `FloatBook/` created
   on first use. User-visible and survives uninstall/reinstall of the grant.
3. **Public Downloads** — `Download/FloatBook/` via MediaStore on API 29+, legacy path
   below that. De-duplicated by display name so repeated exports update rather than
   pile up.

PDF export paginates `StaticLayout` pages into `PdfDocument` A4-ish pages with the
notebook header, no external library.
