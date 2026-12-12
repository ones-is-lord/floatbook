# Building FloatBook

## Requirements

- JDK 17
- Android SDK Platform 36 and Build-Tools 36.0.0
- Gradle 8.11.1 (downloaded by the committed Gradle wrapper)
- Internet for the first dependency resolution (optional Shizuku client libraries)

## Desktop / CI build

```bash
git clone https://github.com/ones-is-lord/floatbook.git
cd floatbook
./gradlew :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

The release variant is unsigned unless a release signing configuration is supplied.
Do not distribute that APK as an installable app. For a debug-signed APK suitable for
testing or this repository's initial GitHub release:

```bash
./gradlew :app:assembleDebug
```

The debug APK is signed with the local Android debug key. It is not a production
signature and may not be accepted as an update to an APK signed with another key.
The GitHub release workflow creates a fresh debug key on its runner, so its APK is
for testing and is not guaranteed to support updates from later workflow builds.

## GitHub build and release

Pushes to `main` and version tags build the debug APK on GitHub Actions. Each run
publishes the APK as a workflow artifact. Pushing a version tag such as `v1.3.0`
also creates a GitHub release with that APK attached. The attached APK is
debug-signed; use a configured, persistent release keystore before publishing a
production build.

## Building on the phone itself

FloatBook was developed entirely on an Android phone with a local JDK, Android SDK and
Gradle, then installed with the system package installer. The same commands work:

```bash
cd floatbook
./gradlew :app:assembleDebug --offline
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
./gradlew :app:tasks              # list tasks
./gradlew :app:lintDebug          # lint
./gradlew :app:installDebug       # install over adb
adb shell pm clear com.buddyapps.floatbook   # reset onboarding/prefs
```

## Common build notes

- A warning about `androidx.annotation.RestrictTo$Scope` during compilation is harmless.
- `local.properties` holds the SDK path and must not be committed.
- No AndroidX: keep new UI in platform views to preserve the small APK.
- Bundled fonts live in `app/src/main/assets/fonts/`; if you replace them, update
  `docs/FONTS.md` and the About page notices.
