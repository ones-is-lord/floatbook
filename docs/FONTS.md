# Fonts & licenses

FloatBook bundles four fonts so the handwriting and blackletter looks work on any
device, offline. All four are licensed under the **SIL Open Font License 1.1**, which
allows bundling and redistribution inside an application.

| Label in app | File | Designer / project | License |
| --- | --- | --- | --- |
| Handwriting | `app/src/main/assets/fonts/caveat_bold.ttf` | Caveat — Impallari Type (Pablo Impallari, Rodrigo Fuenzalida) | OFL 1.1 |
| Script | `app/src/main/assets/fonts/dancing_script_bold.ttf` | Dancing Script — TypeSETit (Pablo Impallari) | OFL 1.1 |
| Old English | `app/src/main/assets/fonts/oldenglish.ttf` | UnifrakturMaguntia — Unifraktur project | OFL 1.1 |
| Gothic | `app/src/main/assets/fonts/gothic_bold.ttf` | UnifrakturCook — Unifraktur project | OFL 1.1 |

The OFL permits use, study, modification and redistribution of the fonts, including
bundling with software, provided the fonts are not sold on their own and any modified
version keeps a different name. Full text: <https://openfontlicense.org>.

## System families

The rest of the catalog uses Android's built-in families (`sans-serif`, `serif`,
`monospace`, `sans-serif-condensed`, `sans-serif-light`, `sans-serif-medium`,
`sans-serif-black`, `serif-monospace`, `casual`, `cursive`, `sans-serif-smallcaps`).
These ship with the platform and are not redistributed by FloatBook.

## User fonts

You can import `.ttf`/`.otf` files from storage. Imported fonts are copied into the
app's private `files/fonts/` directory and never uploaded. You are responsible for
having the right to use a font you import. Long-press an imported font chip to delete
it.

## Other components

- **Shizuku API** — `dev.rikka.shizuku:api` / `:provider`, © Rikka, Apache License 2.0.
  Optional; used only if Shizuku is installed and the user connects it.
- **Android framework** — `PdfDocument`, `StaticLayout`, Storage Access Framework,
  MediaStore. No third-party PDF or UI libraries are used.
