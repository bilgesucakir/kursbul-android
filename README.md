# kursbul-android

Android app for Kursbul (Kotlin, Jetpack Compose, Material 3 with our own Grafit theme). The plan is in [docs/architecture.md](docs/architecture.md), progress in [docs/STATUS.md](docs/STATUS.md), one-time setup in [docs/setup.md](docs/setup.md).

## Build

You need Android Studio (its bundled JDK is fine) and the Android SDK with platform 37.2. Create `local.properties` in the repo root (git-ignored) with your SDK path:

```
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
```

Then, on Windows with `JAVA_HOME` set to Android Studio's `jbr` folder:

```
gradlew.bat test lint assembleDebug
gradlew.bat installDebug
```

`installDebug` installs on a running emulator or a connected phone. Signed in, the side follows the account. Apple sign-in works only against `https://api.kursbul.app` (see docs/setup.md section 7). The debug build talks to `http://10.0.2.2:8080` (the local API on this PC); see [docs/setup.md](docs/setup.md) section 3 for a real phone. On Linux or macOS use `./gradlew`.

## Modules

- `core`: pure Kotlin/JVM, no Android: API client, auth session, models, form validation.
- `app`: the Android app: theme, navigation, screens.

No secret, key or token is kept in this repository (it is public). The API address and signing keys stay outside it.
