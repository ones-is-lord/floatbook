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

The release variant is signed when `FLOATBOOK_KEYSTORE_FILE`,
`FLOATBOOK_KEYSTORE_PASSWORD`, and `FLOATBOOK_KEY_PASSWORD` are set in the environment.
The keystore must contain the `floatbook` alias. Without those values, the release APK
is unsigned and must not be distributed.

```bash
./gradlew :app:assembleRelease
```

For local signing, point `FLOATBOOK_KEYSTORE_FILE` at the private keystore file and
provide both passwords through environment variables. Keep the keystore and its
passwords backed up securely; do not commit them.

## GitHub build and release

Pushes to `main` build a debug APK for CI testing. Version tags build a signed release
APK and attach it to the GitHub release. Configure these repository Actions secrets
before publishing a tag:

- `FLOATBOOK_KEYSTORE_BASE64`: base64-encoded keystore containing alias `floatbook`
- `FLOATBOOK_KEYSTORE_PASSWORD`: keystore password
- `FLOATBOOK_KEY_PASSWORD`: password for the `floatbook` key

Use the same keystore and passwords for every release. Keep an offline backup: losing
the signing key prevents future APKs from updating installations signed with it. The
current debug-signed APK cannot be updated in place by this new signing key, so anyone
who already installed that earlier build must uninstall it before installing the
replacement.

To create a new key, use a secure workstation and keep the generated file private:

```bash
keytool -genkeypair -v -keystore floatbook-release.jks -alias floatbook \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 floatbook-release.jks
```

Add the base64 output and passwords directly in the repository's **Settings →
Secrets and variables → Actions**. Never paste them into issues, pull requests, or
chat.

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
