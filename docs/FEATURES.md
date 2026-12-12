# Features

## The page (PAD)
- **Baseline-aligned ruling.** `RuledEditText` draws one rule per text baseline plus the
  empty lines below, so paper and ink never drift apart, whatever the font, size, or
  line wrap. Rules scroll with the text.
- **Title on line one.** The title is a one-line ruled editor with no box: the first
  rule of the page *is* the title line, and the body starts on the next rule.
- **Page tabs.** Every open page has a tab with its label and a close ×. Tabs, order,
  active page and drafts survive app restarts and reboots.
- **Save or discard.** Closing a page with unsaved content asks whether to save it as a
  note or delete it.
- **Folders and pinning.** Pages can be filed under Notes, Snippets, Debug or Scratch,
  and pinned for quick access.
- **Draft auto-save** while typing (350 ms debounce), plus SAVE PAGE to store a note.

## Writing
- **Fonts:** 16 options — system families plus bundled Handwriting (Caveat), Script
  (Dancing Script), Old English (UnifrakturMaguntia) and Gothic (UnifrakturCook).
  Import any `.ttf`/`.otf` from storage; long-press a custom chip to delete it.
- **Size:** 12–22sp body text, with the ruling following automatically.
- **Accents:** cyan, crimson, amber, white, green, violet, orange, mint, blue.
- **Copy all / append clipboard** from the pad.

## Floating mode
- Started from the header tile **FLOATING MODE**.
- Two triggers: a draggable bubble or an edge tab; switchable from the panel.
- The overlay panel is a compact version of the pad (title/body/fonts/size respected).
- A foreground service with a low-priority notification keeps it alive; the panel is
  removed and the bubble collapses when unused to stay out of the host app's way.

## Clipboard companion
- Clipboard history and pinned clips (CLIPS tab).
- Optional FloatBook keyboard (IME) with a paste row.
- Optional accessibility service for one-tap paste into any focused field.
- Optional Shizuku connection for privileged system paste; never required.

## Storage and export
- Internal SQLite database: notes, open pages, drafts, clips and settings.
- **Storage wizard:** links a SAF folder, creates `FloatBook/` inside it, and offers
  per-format toggles plus EXPORT NOW.
- Export targets:
  - the linked SAF tree,
  - `Download/FloatBook/` via MediaStore (Android 10+) or legacy storage (< 10),
  - an internal mirror in app storage.
- Formats: `.txt`, `.md`, `.json` (full backup) and `.pdf` (paginated, platform
  `PdfDocument`).
- Auto-sync to the SAF folder on save (optional), and IMPORT BACKUP from SETUP.

## First-run and settings
- One-page permission walkthrough: overlay, accessibility (with restricted-setting
  hand-off), keyboard, storage, fonts, battery optimisation and notifications.
- Replay it any time from SETUP.
- Diagnostics in DEV: service status, Shizuku state, storage summary, export paths.
- About page with credits, license, third-party notices, privacy and roadmap.
