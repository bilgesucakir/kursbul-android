# Setup before the first build

What the owner sets up once, outside the code. **No secret, key file or password goes into this repo** (it is public). The app itself holds no secrets: every secret stays on Render.

## 1. This PC (done, checked 2026-12-12)

- Android Studio 2026.2.3, Android SDK platform 37.2 (Android 17; also 35), emulator with a virtual device, JDK 25 inside Android Studio (the build targets 21).
- The debug signing key exists at `%USERPROFILE%\.android\debug.keystore` (Android Studio made it). Its SHA-1 is needed in step 2.
- Optional: install a newer Android Studio when it asks; the project pins its own Gradle and plugin versions.

## 2. Google Cloud: Android OAuth client (needed for Google sign-in)

Credential Manager asks for an ID token for the **web** client (its id is `BuildConfig.GOOGLE_WEB_CLIENT_ID`, public; override with the Gradle property or `local.properties` key `kursbul.googleWebClientId`), but Google checks that an **Android** client exists for the app's package and signing key.

1. console.cloud.google.com → project **Kursbul** → APIs & Services → Credentials → **Create credentials → OAuth client ID**.
2. Application type **Android**, name `Kursbul Android`, package name `com.kursbul.app`, SHA-1 of the debug key (see the values file kept outside the repo, or run the command below).
3. Later, add one Android client per other signing key: the **upload key** (step 4) and the **Play app signing key** (Play Console → Test and release → App integrity, after the first upload).
4. Nothing changes on Render: the ID token's audience is the web client ID, already in `GOOGLE_CLIENT_IDS`.

Print a key's SHA-1 (debug key passwords are the public default `android`):

```
keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android -keypass android
```

## 2a. Apple: Return URL for Android sign-in

developer.apple.com → Certificates, Identifiers & Profiles → Identifiers → the Services ID `com.kursbul.web` → Sign in with Apple → **Configure**: add the domain `api.kursbul.app` and the Return URL `https://api.kursbul.app/api/v1/auth/apple/android-callback` next to the existing website ones. Save. Do this when the API route is built (step Android 2).

The App Link file (`https://kursbul.app/.well-known/assetlinks.json`) needs the **SHA-256** of each signing key: debug (this PC), upload, and Play app signing.

## 3. Running the app

Once, in `local.properties` at the repo root (git-ignored; Android Studio writes `sdk.dir` itself): `sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk`.

**Build and test from a terminal** (Windows, in the repo root; JAVA_HOME is Android Studio's bundled JDK):

```
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
gradlew.bat test lint assembleDebug
```

This runs the `core` and `app` unit tests, lint (warnings count as errors) and builds `app\build\outputs\apk\debug\app-debug.apk`. On Linux or macOS: `./gradlew test lint assembleDebug`.

**Install on the emulator** (start a virtual device from Android Studio's Device Manager first; check it with `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb devices`):

```
gradlew.bat installDebug
```

then open "Kursbul" on the emulator. The side (user tabs or kurum tabs) follows the signed-in account; use test accounts only.

**API address:**

- **Emulator:** the debug build calls `http://10.0.2.2:8080`, which is this PC's local API (start `kursbul-api` with the local profile).
- **Real phone:** turn on Developer options → USB debugging and connect it. The debug network config allows cleartext HTTP only for `10.0.2.2` and `localhost`, so do not use the LAN address; instead put `kursbul.apiBaseUrl=http://localhost:8080` in `local.properties` (never committed) and run `adb reverse tcp:8080 tcp:8080` after connecting the phone.
- **Release** always uses `https://api.kursbul.app` and refuses a non-https address at start.

**If the unit tests fail with `Could not find or load main class Files\Cloudflare\Cloudflare`:** the Windows `PATH` of this PC has a stray `"` after `C:\Program Files\Tailscale` (the entry reads `C:\Program Files\Tailscale";`). Android's unit-test task copies `PATH` into the test JVM's command line, and the quote breaks it. Remove the quote in Windows "Edit environment variables" and restart Android Studio / the terminal (or run `set PATH=%PATH:"=%` before `gradlew.bat`).

## 4. Release signing (before the first Play upload)

1. Android Studio → Build → Generate Signed App Bundle → create a new **upload key** (keystore file + passwords).
2. Keep the keystore file **outside the repo**, with a backup (a password manager or an encrypted drive). Losing it means asking Google to reset the upload key.
3. Passwords go in `~/.gradle/gradle.properties` on this PC (`KURSBUL_UPLOAD_STORE_PASSWORD` and so on), never in the repo.
4. In Play Console, use **Play App Signing** (default): Google keeps the app signing key, we only hold the upload key.

## 5. Play Console (account and app entry already done, 2026-12-09)

- Payments profile and tax forms (Türkiye, W-8BEN) accepted and the 15% service fee program joined, 2026-12-25. **Still open:** the bank account check (enter the amount of Google's small deposit).
- First upload went to **Internal testing** on 2026-12-25: version 1 (0.1.0), active. Testers join with the link on Internal testing › Testers. Every later upload needs a higher `versionCode`. Until Google reviews the app, testers see the name "com.kursbul.app (unreviewed)".
- A new personal developer account must run a **closed test with at least 12 testers for 14 days** before applying for production.

### Selling and testing the membership

1. ✅ 2026-12-25: a signed build in **Internal testing**, with a tester list.
2. ✅ 2026-12-25: both subscriptions exist and are active (Monetize with Play › Products › Subscriptions):

   | | Başlangıç | Profesyonel |
   |---|---|---|
   | Product id (fixed for good) | `kursbul_starter` | `kursbul_pro` |
   | Price a month, KDV included | 349,99 TL | 699,99 TL |
   | Base plan | `monthly`: auto-renewing, 7 days of grace, account hold set by Google | the same |
   | Offer | `free-trial`: 1 month free, new customers who **never had any subscription in the app** (not "this subscription"), no end date | the same |
   | Countries | Türkiye only | Türkiye only |
   | Benefits (Google allows 4, 40 characters each) | Yayında en çok 10 kurs, 2 konum · Tek yönetici hesabı · Excel'e aktarma · Başvuranlarla mesajlaşma | Başlangıç planındaki her şey · Sınırsız kurs ve konum, 10 ekip üyesi · Öğrenci, yoklama, aidat, malzeme takibi · Görüntülenme, aylık rapor, etkinlikler |

   Changing a price: "Set prices" takes the amount **without** KDV (291,66 and 583,33) and Google adds 20%; a price typed in the country's own row includes KDV. Every country without a price must be made unavailable, or the plan does not save. English names (Starter, Pro) and benefits are not added yet.
3. ✅ 2026-12-25 (test notification still to send, once the API is live): Google Cloud project `kursbul`, Pub/Sub topic `projects/kursbul/topics/play-membership` (`google-play-developer-notifications@system.gserviceaccount.com` as Pub/Sub Publisher) with the **push** subscription `play-membership-push` to `https://api.kursbul.app/api/v1/store/google/notifications`. In Play Console › Kursbul › Monetize with Play › Monetization setup: real-time notifications on, this topic, only subscriptions and voided purchases, no separate topic for license testers. **Pause is off** there: the API treats a paused subscription as not active and the app has no text for it.
4. ✅ 2026-12-25: **License testing** (Play Console home › Hesabı yönetme › Google Play uygulama ayarları › Lisans testi) uses the `TestUsers` email list, response `RESPOND_NORMALLY`. They get Google's test cards; no money moves and test subscriptions renew every few minutes.
5. Render: `GOOGLE_PLAY_ALLOW_TEST_PURCHASES=true` while testing, then back to `false`.
6. Install the app from the internal testing link on a phone (or an emulator image with the Play Store) signed in with a tester account, and buy with a **test kurum**, not a live one.

## 6. Later

- **Firebase** (push), set up 2026-12-23: project `kursbul-25686` (Analytics off), Android app `com.kursbul.app` registered, Cloud Messaging API (V1) enabled. `app/google-services.json` is on the owner's machine and **git-ignored**; on a new clone download it again (Firebase console › Project settings › Your apps › Kursbul Android › google-services.json). The API sends with `FIREBASE_SERVICE_ACCOUNT_JSON` on Render (API repo `docs/setup/firebase.md`, doc 35).
- **Google Play purchase checks** on the API (doc 27): `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` on Render, the `kursbul-play` service account.

## 7. Apple sign-in on Android: only against production

Apple posts its answer to `https://api.kursbul.app/api/v1/auth/apple/android-callback`, so the one-time handoff code exists **only on the production API**. Apple sign-in therefore works only when the app's base URL is `https://api.kursbul.app` (put `kursbul.apiBaseUrl=https://api.kursbul.app` in `local.properties` to test it in a debug build; use test accounts only). Against the local API the handoff call answers `INVALID_APPLE_HANDOFF`. The App Link also needs `https://kursbul.app/.well-known/assetlinks.json` with `com.kursbul.app` and the signing key's SHA-256 (debug key for debug builds), and the `/auth/apple/android` web page.
