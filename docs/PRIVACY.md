# Privacy & data

**FloatBook keeps your writing on your phone.**

- No accounts, no sign-in, no analytics, no telemetry.
- No network permission is requested for notes. Nothing you write is uploaded.
- Notes, open pages, drafts, clips and settings live in the app's private storage
  (SQLite database and SharedPreferences).
- Files leave the app only when **you** export: to a folder you pick through the system
  storage picker, or to `Download/FloatBook/`, or when you use the system share sheet.

## Permissions, and why

| Permission | Needed for | Optional? |
| --- | --- | --- |
| `SYSTEM_ALERT_WINDOW` (overlay) | Floating pad over other apps | Yes |
| `FOREGROUND_SERVICE` + special use | Keeping the floating pad alive | Only with floating mode |
| `POST_NOTIFICATIONS` | The service's status notification | Yes |
| `RECEIVE_BOOT_COMPLETED` | Restoring the floating trigger after reboot | Yes |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Keeping the overlay alive in the background | Yes |
| `WRITE_EXTERNAL_STORAGE` (≤ Android 9) | Legacy `Download/FloatBook/` exports | Yes |
| Accessibility service | One-tap paste into fields, optional edge button | Yes |
| Input method (IME) | FloatBook keyboard | Yes |
| Shizuku `API_V23` | Optional privileged system paste | Yes |

The app is fully usable as a notebook with none of the optional services enabled.

## Clipboard

If you enable the clipboard features, the app reads the clipboard only to store history
or paste when you ask. The accessibility service interacts with the focused text field
you choose, for the paste action you triggered.

## Removing your data

- Delete notes in the app, or clear app storage in Android settings to remove the
  database, drafts and imported fonts.
- Exported files in `Download/FloatBook/` or a SAF folder remain until you delete them;
  they are normal files owned by you.

## Backups

Android backup may include app-private data if your device backup is enabled. The
in-app `.json` export is an explicit, human-readable backup you control.
