# Tassel

An Android bookmark manager: save links from any app through the share sheet, file them in
folders, and sync them through your Google account. Built with Jetpack Compose, Room and
Firestore.

## Build

- JDK 17 or newer (CI uses 21). The app compiles against SDK 37.1 and runs on Android 7.0
  (API 24) and up.
- `app/google-services.json` holds the Firebase configuration.
- `./gradlew :app:assembleDebug` builds a debug APK; `./gradlew :app:testDebugUnitTest` runs the
  unit tests, which also draw the screenshot tests.

## Checks

| Command | What it checks |
|---|---|
| `./gradlew :app:verifyRoborazziDebug` | The light and dark screenshots against the goldens in `app/src/test/screenshots`. Record new goldens with `./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true` and review every changed image. |
| `./gradlew :app:checkDependencyGate` | That no retired library (Material 2 and the others the app has left) is back on the runtime classpath. |
| `./gradlew ktlintCheck` | Kotlin formatting. |
| `./gradlew detekt` | Code smells, with `config/detekt/detekt.yml`. This is a plain task that runs the detekt command-line release, not the detekt Gradle plugin, which cannot configure a module that uses the Android Gradle Plugin's built-in Kotlin support. |

## Release signing

Nothing secret lives in the repository. A release build reads four values, each from
`~/.gradle/gradle.properties` or from an environment variable with a `TASSEL_` prefix:

| Gradle property | Environment variable |
|---|---|
| `KEYSTORE_FILE` | `TASSEL_KEYSTORE_FILE` |
| `KEYSTORE_PASSWORD` | `TASSEL_KEYSTORE_PASSWORD` |
| `SIGNING_KEY_ALIAS` | `TASSEL_SIGNING_KEY_ALIAS` |
| `SIGNING_KEY_PASSWORD` | `TASSEL_SIGNING_KEY_PASSWORD` |

With none of them set, a release builds unsigned. With only some set, the build stops and names
the missing ones.

Earlier versions of `gradle.properties` held the keystore passwords, and they remain in the
history of the repository. Treat them as known: rotate the keystore passwords if that keystore
was ever shared, and never reuse them.
