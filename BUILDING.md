# Building FloatBook

## Requirements

- JDK 17
- Android SDK Platform 36 and Build-Tools 36.0.0
- Gradle 8.11+ (no wrapper is committed; any recent 8.x works)
- Internet for the first dependency resolution (optional Shizuku client libraries)

## Desktop / CI build

```bash
git clone <repo-url> floatbook
cd floatbook
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

Release build (unsigned unless you add a signing config in `app/build.gradle.kts`):

```bash
gradle :app:assembleRelease
```

## Building on the phone itself

FloatBook was developed entirely on an Android phone with a local JDK, Android SDK and
Gradle, then installed with the system package installer. The same commands work:

```bash
cd floatbook
gradle :app:assembleDebug --offline
# install app/build/outputs/apk/debug/app-debug.apk
```

## Versioning

`versionCode` and `versionName` live in `app/build.gradle.kts`. Keep them in step with
`CHANGELOG.md`.

| versionName | versionCode | Theme |
| --- | --- | --- |
| 1.3.0 | 9 | About, credits, repo docs |
| 1.2.0 | 8 | Notebook identity: wordmark, left rail, title line, fonts, colours |
| 1.1.5 | 7 | Rules on the writing line |

## Useful commands

```bash
gradle :app:tasks              # list tasks
gradle :app:lintDebug          # lint
gradle :app:installDebug       # install over adb
adb shell pm clear com.buddyapps.floatbook   # reset onboarding/prefs
```

## Common build notes

- A warning about `androidx.annotation.RestrictTo$Scope` during compilation is harmless.
- `local.properties` holds the SDK path and must not be committed.
- No AndroidX: keep new UI in platform views to preserve the small APK.
- Bundled fonts live in `app/src/main/assets/fonts/`; if you replace them, update
  `docs/FONTS.md` and the About page notices.
