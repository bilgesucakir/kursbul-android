# Status

Last updated: 2026-12-12.

## 1. Steps

| Step | What | Needs | State |
|---|---|---|---|
| Android 0 | Docs: architecture, platform notes, setup | — | ✅ Written 2026-12-12 |
| Android 1 | Skeleton: Gradle project, `core` module (ApiClient, AuthSession, errors, auth and account models, validation), theme from tokens, both tab bars with empty screens | library approval | ✅ 2026-12-12 (see below) |
| Android 2 | Sign-in: email + password, Google (Credential Manager), Apple (web sign-in + handoff), sign-up, verify email, forgot password, legal update screen; `KeystoreTokenStore` | Android OAuth client (setup step 2); API: Apple android-callback + handoff routes (built in the API, see doc 13); web: `assetlinks.json` and the `/auth/apple/android` page; Apple Return URL (setup 2a) | ⏳ Open |
| Android 3 | Keşfet: filters, list, map (MapLibre), course page, kurum page, save | | ⏳ Open |
| Android 4 | User tabs: Kurslarım, Başvurularım (apply flow), Mesajlar, Profil (Kaydettiklerim, Kampanyalar, Bildirimler, Ayarlar) | | ⏳ Open |
| Android 5 | Kurum paneli: Genel bakış, Kurum pages, Kurslar, Başvurular, Mesajlar, İstatistikler | | ⏳ Open |
| Android 6 | Club management: Öğrenciler, Aidat (with payment reminders), Yoklama, Malzeme | | ⏳ Open |
| Android 7 | Üyelik with Play Billing | API Google Play checks (doc 27) | ⏳ Open |
| Android 8 | Play: internal testing, closed test (12 testers, 14 days), store listing, data safety form | upload key, payments profile | ⏳ Open |
| Later | Push (FCM) | Firebase project, API push sending | ⏳ Open |

### Android 1 (2026-12-12): what is in it

- **Gradle project:** `:core` (pure Kotlin/JVM) and `:app` (`com.kursbul.app`, versionCode 1, versionName 0.1.0, minSdk 26, compile and target **37**, compile SDK **37.2**). Wrapper Gradle 9.9.4 with `distributionSha256Sum` (checked against the official `.sha256`). Version catalog with exact versions. `.gitattributes` (CRLF everywhere except `gradlew`), standard Android `.gitignore`.
- **`core`:** `api` (`ApiClient` on OkHttp with suspend calls and the injected base URL, path segments encoded one by one, `ApiError {status, code, retryAfterSeconds}` without the server message, `Retry-After` as seconds or HTTP date, unknown enum values decode to `UNKNOWN`, `BaseUrl.require`, `AccountApi`, `LegalApi`), `auth` (`TokenStore`, `InMemoryTokenStore`, `AuthSession` with one shared refresh through a mutex that survives the cancellation of the caller, refresh 30 s before expiry, 401 → one refresh and one retry, a refused refresh 400/401/403 ends the session, a network failure / 429 / 5xx keeps the refresh token, `AuthApi` for every public call of doc 13 incl. Google, Apple, Apple handoff, social complete and 2FA verify, `DeviceLabel`), `model` (login, refresh, logout, register, verify email, forgot/reset, social answers `SESSION` / `SIGNUP_REQUIRED` / `TWO_FACTOR_REQUIRED` as `SignInOutcome`, `Account` with `accountType` and `legalUpdateRequired`, `LegalVersions`), `validation` (the web rules: names, email, password, birth date).
- **`app`:** `KursbulApp` + `AppContainer` (ApiClient and AuthSession with an in-memory token store; the Keystore store is step Android 2), theme from `tokens.css` (light and dark colours, Figtree variable font, type scale, shapes, spacing; every Material colour role set, so no default purple), Navigation Compose with the bottom bar (user 5 tabs, kurum 3 tabs, one back stack per tab), empty tab screens, the Kurum paneli page list as non-clickable rows, a debug-only "Kullanıcı / Kurum" switch on Profil, edge-to-edge, tr + en strings (incl. the web's error-code texts), `locales_config.xml`, `allowBackup=false` + data extraction rules, debug-only cleartext network config for `10.0.2.2` and `localhost`, placeholder launcher icon (a plain "K" on the Kursbul blue; replace before the store listing).
- **Tests:** 59 in `core` (decoding fixtures, error mapping incl. 429, path encoding, one refresh for 20 concurrent 401s, refused refresh ends the session, network failure keeps the token, proactive refresh, cancellation, validation cases mirroring the web tests) and 11 in `app` (tab lists, panel page order, error texts, `ShellViewModel`). `gradlew.bat test lint assembleDebug` is green; lint runs with warnings as errors on both modules, debug and release.
- **CI:** `.github/workflows/android.yml` (test, lint, assembleDebug; actions pinned to commit SHAs).

## 2. Libraries (approved 2026-12-12; OSV check before adding each, exact versions)

OSV query (`api.osv.dev`, ecosystem Maven) for each artifact at the exact version, 2026-12-12: **no known vulnerabilities for any of them.** Versions are the newest stable ones on 2026-12-12 (no alpha, beta or rc).

| Library | Version | OSV |
|---|---|---|
| Android Gradle Plugin `com.android.tools.build:gradle` (also plugin `com.android.lint`) | 9.5.3 | none |
| Gradle (wrapper, `distributionSha256Sum` pinned) | 9.9.4 | none |
| Kotlin `kotlin-gradle-plugin`, `kotlin-stdlib`, compose compiler plugin, serialization plugin | 2.5.0 | none |
| Compose BOM `androidx.compose:compose-bom` | 2026.12.00 | none |
| ↳ `androidx.compose.ui:ui`, `ui-tooling-preview`, `ui-tooling` (debug), `ui-test-manifest` (debug) | 1.13.1 (from the BOM) | none |
| ↳ `androidx.compose.material3:material3` | 1.5.0 (from the BOM) | none |
| `androidx.activity:activity-compose` | 1.13.0 | none |
| `androidx.lifecycle:lifecycle-viewmodel-compose`, `lifecycle-runtime-compose` | 2.11.1 | none |
| `androidx.navigation:navigation-compose` | 2.10.2 | none |
| `androidx.datastore:datastore-preferences` (in the catalog, first used in step Android 2) | 1.3.0 | none |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-test` (test) | 1.11.0 | none |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.13.0 | none |
| `com.squareup.okhttp3:okhttp` | 5.5.1 | none |
| `com.squareup.okhttp3:mockwebserver3` (test; the current MockWebServer artifact of OkHttp 5) | 5.5.1 | none |
| `junit:junit` (test) | 4.13.2 | none |
| Figtree variable font (SIL OFL 1.1, from github.com/google/fonts `ofl/figtree`; licence in `app/src/main/assets/licenses/Figtree-OFL.txt`) | as of 2026-12-12 | not a package |

Not added yet (later steps, each needs its own OSV check): Credential Manager + `googleid`, MapLibre Android, Coil, Play Billing. No dependency-injection library.

## 3. Decided 2026-12-12

- **Libraries:** the list above is approved; each one gets an OSV check before it is added, at an exact version.
- **Apple sign-in on Android:** from the start, through Apple's web sign-in (architecture section 5).
- **Kurum tab bar:** 3 tabs (Keşfet, Kurum paneli, Profil) on Android and iOS.
- **SDK:** compile and target Android 17 (API 37; compile against the minor release 37.2).

## 4. Open decisions

- **Map dark mode:** the web inverts the positron style with a CSS filter; Android needs a dark style (OpenFreeMap's dark style or our own colours).
- **Fonts:** Figtree (web, since 2026-12-09); the iOS docs still say Alegreya Sans.
- **Type base size:** 15sp, the same as the web (owner review 2026-12-10), with the web rem ratios; one constant, `KursbulType.BASE`.
- **English tab names:** Explore, My courses, Applications, Messages, Profile, Provider panel (short, so five tabs fit); the web header says "Find courses" and "My applications".
