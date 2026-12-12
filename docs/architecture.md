# Architecture

Planned 2026-12-12, before any code. This is the structure the skeleton will follow. Nothing here is built yet; libraries marked **(needs approval)** are proposals until the owner approves them after an OSV check.

The product is the same as the web and iOS apps: the screens and words come from the web spec (`kursbul-vue-ui/docs/sides/*.md`, `docs/tabs/*.md`), the colours, type and spacing from `kursbul-vue-ui/DESIGN.md` and `src/styles/tokens.css`, the API contract from `kursbul-api/docs/` (13 auth, 15–34 endpoints). Android differences go in [platform-notes.md](platform-notes.md).

## 1. Stack

| Part | Choice | Why |
|---|---|---|
| Language | Kotlin 2.x | Android standard |
| UI | Jetpack Compose with Material 3, themed with our tokens (no Material default colours or shapes) | one UI toolkit, matches the web parts |
| Min / target SDK | min **26** (Android 8.0), target and compile **35** (Android 15) | 26 covers almost every phone in Türkiye and gives Android Keystore and java.time |
| Build | Gradle Kotlin DSL, version catalog `gradle/libs.versions.toml`, every version pinned exactly | same rule as the web (exact versions) |
| Package / application id | `com.kursbul.app` | fixed in Play Console (2026-12-09), permanent; same as the iOS bundle id |
| JDK | 21 (installed) | |

## 2. Modules and folders

```
kursbul-android/
  settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
  core/                      pure Kotlin/JVM module, no Android imports: builds and tests fast
    api/                     ApiClient, Endpoint, ApiError (codes from the API docs), JSON setup
    auth/                    TokenStore interface, AuthSession (one shared refresh with rotation)
    model/                   request / response types, one file per API area (doc 13–34)
    validation/              the same form rules as the web (names, phone, email, password)
  app/                       the Android app
    ui/theme/                KursbulColors (light / dark from tokens.css), KursbulType (Figtree), spacing, shapes
    ui/components/           shared parts: rows, EmptyState, ErrorState, ConfirmDialog, buttons, chips
    platform/                KeystoreTokenStore, GoogleSignIn (Credential Manager), Billing, Share, Photos
    feature/
      auth/                  sign in, sign up, verify email, forgot password, social sign-up
      search/                Keşfet: filters, list, map, course page, kurum page
      mycourses/ applications/ messages/ profile/ saved/ promotions/ notifications/
      panel/                 Kurum paneli: Genel bakış, Kurslar, Başvurular, Mesajlar, Öğrenciler, Aidat, Yoklama,
                             Malzeme, İstatistikler, Kurum (Bilgiler, Konumlar, Ekip, Üyelik, Ayarlar)
    res/values/strings.xml   Turkish (main); res/values-en/strings.xml English
    res/font/                Figtree (+ OFL.txt)
  docs/
```

One feature folder holds its screens and their ViewModels. Features talk to the API only through `core`.

## 3. Layers

| Layer | Knows about | Does |
|---|---|---|
| Screen (Compose) | its ViewModel | layout, text from string resources, no API calls |
| ViewModel (`androidx.lifecycle`) | `ApiClient`, session state | loading / error / empty states, form state, calls, survives rotation |
| `ApiClient` (`core`) | `AuthSession`, base URL | builds requests, adds `Authorization`, decodes, maps errors |
| `AuthSession` (`core`) | `TokenStore` | access token in memory, one refresh shared by many waiting calls |
| `TokenStore` | Android Keystore + DataStore (app) or memory (tests) | stores only the refresh token, encrypted |

No dependency-injection library at first: one small `AppContainer` created in `Application` hands out `ApiClient` and friends.

## 4. Networking

- **Base URL per build type:** debug `http://10.0.2.2:8080` (the emulator's address for this PC); for a real phone, `kursbul.apiBaseUrl=http://<PC's LAN IP>:8080` in `local.properties` (never committed). Release `https://api.kursbul.app`. Exposed as `BuildConfig.API_BASE_URL`; release refuses a non-HTTPS URL at start.
- **Cleartext HTTP only in debug**, through a debug-only network security config; release has none.
- HTTP: OkHttp **(needs approval)**, no cookie jar, no disk cache of answers. JSON: kotlinx.serialization **(needs approval)**, ISO-8601 instants, `LocalDate` as its own type, unknown enum values decode to `UNKNOWN` so a new API value never crashes the app.
- Path segments are encoded one by one (an id can never add a `/`).
- **Errors:** the API answers `{code, message}`; the app keeps status, `code` and `Retry-After`, never shows the server `message`, and shows our own text per code (same keys as the web `src/i18n` error map).
- **401:** `AuthSession` refreshes once (`POST /auth/refresh`, `deviceLabel` = "Android app (<device model>)", never the user's device name) and retries; concurrent calls share that one refresh (rotation treats a second use as theft). The access token is refreshed 30 s before it expires. A refused refresh (400 / 401 / 403) ends the session; a network failure keeps the refresh token.
- 429 shows "Çok fazla deneme" with the `Retry-After` time.

## 5. Sign-in

- **One sign-in screen:** email + password, a **Google** button and an **Apple** button (owner decision 2026-12-12: Apple from the start).
- **Google:** Credential Manager with the Google ID option **(needs approval: `androidx.credentials`, `googleid`)**. The request uses the **web client ID as `serverClientId`**, so the ID token's audience is the web client, which the API already accepts (`GOOGLE_CLIENT_IDS`); no API change. Google still requires an **Android OAuth client** in the same Cloud project with package `com.kursbul.app` and the SHA-1 of each signing key (debug, upload, Play app signing), or sign-in fails with "developer error". Then `POST /auth/google`.
- **Apple:** Apple has no Android SDK, so Android uses Apple's web sign-in with the web Services ID `com.kursbul.web`:
  1. The app makes a random `rawNonce` and `state`, and opens `https://appleid.apple.com/auth/authorize` in a Custom Tab with `client_id=com.kursbul.web`, `response_type=code id_token`, `response_mode=form_post`, `scope=name email`, `nonce=SHA-256(rawNonce)` (lowercase hex) and `redirect_uri=https://api.kursbul.app/api/v1/auth/apple/android-callback`.
  2. Apple posts the result to that API route **(new, to build)**. The API keeps `id_token`, `code` and the first-time `user` name under a random one-time **handoff** code (single use, about 2 minutes) and redirects to `https://kursbul.app/auth/apple/android?handoff=<code>&state=<state>`. No token is ever put in a URL.
  3. That address is an **Android App Link**: the website serves `/.well-known/assetlinks.json` **(new, to build)** with `com.kursbul.app` and the SHA-256 of each signing key, so Android opens the app straight away. In a browser without the app, the page just says to go back to the app.
  4. The app checks `state`, then calls `POST /api/v1/auth/apple/handoff {handoff, rawNonce}` **(new, to build)**, which answers exactly like `POST /auth/apple` (`SESSION` or `SIGNUP_REQUIRED`). A stolen handoff code is useless without the `rawNonce`, which never leaves the app.
  Setup: add the API route as a **Return URL** of the Services ID `com.kursbul.web` at developer.apple.com (setup.md section 2a).
- `SESSION` signs in; `SIGNUP_REQUIRED` shows the sign-up form prefilled, then `POST /auth/social/complete` with both consents from `GET /legal/versions`. The `signupToken` stays in memory.
- After sign-in: `GET /accounts/{accountId}`; `legalUpdateRequired` shows the accept screen first; the account type picks the user side or the kurum side.

## 6. The two sides (owner decision 2026-12-12)

Bottom navigation bar, one back stack per tab (Navigation Compose **(needs approval)**).

| Side | Tabs |
|---|---|
| User | **Keşfet** (search), **Kurslarım**, **Başvurularım**, **Mesajlar**, **Profil** (Kaydettiklerim, Kampanyalar, Bildirimler, Ayarlar inside Profil) |
| Kurum | **Keşfet** (search), **Kurum paneli**, **Profil** |

**Kurum paneli** opens on Genel bakış with a list of the panel pages in the web panel menu order (Kurum, Kurslar, Öğrenciler, Aidat, Malzeme, Başvurular, Mesajlar, İstatistikler, Bildirimler). Each opens inside the Kurum paneli tab's back stack. iOS uses the same 3 kurum tabs (owner decision 2026-12-12).

## 7. Platform pieces

| Need | Android piece | Notes |
|---|---|---|
| Map | MapLibre Android **(needs approval)** with OpenFreeMap positron, dark mode by our own style colours | same tiles as the web, no API key, no cost; pins and clusters from `GET /courses/map` and `/map/clusters`; transit stops read from the tiles like the web; MapLibre attribution kept visible |
| Images | Coil **(needs approval)** | photos and logos from our R2 URLs |
| Photo upload | system Photo Picker (`PickVisualMedia`) | no storage permission; upload flow of API doc 25 |
| Membership | Google Play Billing **(needs approval)** | API Google Play check is still TODO (doc 27); subscriptions can only be created after the first upload to internal testing |
| Push | Firebase Cloud Messaging, later | needs a Firebase project and the API's push sending (not built); the in-app notification list works without push |
| Exports (xlsx) | download to cache, share sheet (`FileProvider`) | delete the file after |
| Clipboard (promotion codes) | `ClipboardManager` | only on the button tap |
| Language | per-app language (tr / en), system default | `res/xml/locales_config.xml` |
| Backup | `allowBackup=false` for tokens (data extraction rules) | a restored phone starts signed out |

## 8. Tests

- `core`: JUnit on the JVM: decoding of every response type from made-up fixtures, error mapping, refresh with concurrent calls, form validation (same cases as the web `src/validation.test.ts`).
- App: ViewModels with a fake `ApiClient`; Compose UI tests for the main flows later. No test touches the network or real accounts.
- Runs: the emulator on this PC, and the owner's Android phone (USB debugging).
- CI: a GitHub Actions job running `./gradlew test lint assembleDebug` on each pull request, once the skeleton exists.
