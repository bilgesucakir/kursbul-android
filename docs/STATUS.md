# Status

Last updated: 2026-12-12.

## 1. Steps

| Step | What | Needs | State |
|---|---|---|---|
| Android 0 | Docs: architecture, platform notes, setup | — | ✅ Written 2026-12-12 |
| Android 1 | Skeleton: Gradle project, `core` module (ApiClient, AuthSession, errors, auth and account models, validation), theme from tokens, both tab bars with empty screens | library approval | ✅ 2026-12-12 (see below) |
| Android 2 | Sign-in: email + password, Google (Credential Manager), Apple (web sign-in + handoff), sign-up, verify email, forgot password, social sign-up, legal update screen, `KeystoreTokenStore`, session start, signed-out experience | Google: Android OAuth client (setup 2); Apple: API routes (built), web `assetlinks.json` + `/auth/apple/android` page, Apple Return URL (setup 2a) | ✅ 2026-12-12 (see below; Google and Apple not tried with real accounts) |
| Android 3 | Ara: filters, list, map (MapLibre), course page, kurum page, save | | 🟡 Partly done: 3a (2026-12-13) has the guest Ara list, course and kurum pages, guest dialog; filters, map, signed-in actions open |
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

### Android 3a (2026-12-13): what is in it

- **Sign-in look:** as the web (centred 45sp wordmark + purpose sentence, surface card with centred heading, fields, primary button, "veya", Google then Apple both white with #747775 outline and centred text, links, "Kurslara göz at" with search icon). `Color.kt` compared with `tokens.css` light and dark: no differences found.
- **Signed-out start:** the app opens on sign-in (no tabs, no bottom bar); the tabs come only after a sign-in, and a sign-out returns to sign-in. "Kurslara göz at" opens guest Ara over it with Kapat.
- **Ara list:** `GET /courses/search` with `q` and paging (20 per page, no `sort`), rows like the web CourseRow (price as ₺600/ders, ₺1.800/ay, ₺3.600/dönem, ₺15.000/yıl, ₺500 · tek sefer; a discounted price shows with the old one struck through), heart on rows, loading, empty, error with retry. Numbered pages under the list like the web search (`PagerNav`: < 1 … 4 5 6 … 20 >, always shown, "1" for a single page, arrows greyed out at the ends; owner 2026-12-13), not endless scrolling.
- **Course page and kurum page** (public `/courses/{id}/public`, `/providers/{id}/public`): back arrow, title with heart, Başvur and Mesaj gönder (guests), kurum link, facts, schedule, price, equipment, place, access, health, contact; kurum page with about, hours, locations, course list. No Şikayet et for guests. Signed-in people get the same pages from the Ara tab without save/apply/message buttons.
- **Guest dialog:** Kaydet, Başvur and Mesaj gönder show "Giriş yapın" with the matching sentence, **Giriş yap** (back to sign-in) and **Vazgeç**.
- **Not built:** filters, map, photos and logos (Coil step), signed-in save/apply/message, tracking beacons (contact tap, apply start). The old "sign in to see" prompts in the tabs are unreachable now but still in the code.
- **Tests:** core decoding and API tests, app tests for price format, schedule text, guest texts and string parity, SearchViewModel paging and errors, LoadViewModel.

### Android 2 (2026-12-12): what is in it

- **Wordmark** `KursbulWordmark` ("kurs" ink, "bul" primary blue, Figtree 800, -0.03em, 1.5x base by default): top of sign-in, sign-up, forgot, social sign-up, the splash and the Keşfet placeholder.
- **`KeystoreTokenStore`:** refresh token encrypted with an AES-256-GCM key in the Android Keystore (alias `kursbul.refresh`), IV + ciphertext in a DataStore preference (`kursbul_secure`). The logic is `core`'s `CipheredTokenStore` (JVM-tested): a value that cannot be decrypted is cleared and the person is signed out; a token that cannot be saved is dropped. DataStore lives in `files/`, which `backup_rules.xml` and `data_extraction_rules.xml` exclude (and `allowBackup=false`).
- **Session start** (`SessionManager`): splash (wordmark only, no spinner) -> `AuthSession.restore()` (refresh; the token answer holds the account id) -> `GET /accounts/{id}` -> ADMIN: message "admin accounts use the website" + sign out; unverified email: verify-email screen; `legalUpdateRequired`: legal update screen; else the user tabs (USER) or the kurum tabs (PROVIDER_MANAGER). Refused token or 401/403: signed out. Network failure: the token is kept and a retry screen shows. The debug side switch is gone.
- **Signed out:** the app opens on the user tabs; Keşfet works; Kurslarım, Başvurularım, Mesajlar, Profil show "sign in to see ..." with Giriş yap / Kayıt ol. Auth screens are full-screen destinations above the tabs. Profil (signed in) shows name, email and Çıkış yap (`POST /auth/logout`, then the store is cleared).
- **Screens:** Giriş yap (Google, Apple, forgot, sign-up link; admin 2FA answer says admin sign-in is on the website), Kayıt ol (web form; legal versions from `GET /legal/versions`, links open the kursbul.app pages in the browser), E-postanızı doğrulayın (code + resend with 60 s cooldown), Şifremi unuttum (request code, then new password), Kaydınızı tamamlayın (social sign-up, `signupToken` in memory only), Yasal metinler güncellendi.
- **Google:** Credential Manager `GetGoogleIdOption`, `serverClientId` = web client id (`BuildConfig.GOOGLE_WEB_CLIENT_ID` from Gradle property or `local.properties` `kursbul.googleWebClientId`, default the public web client id). Doc 13 asks for no Google nonce, so none is sent. Cancel / no account are quiet; other failures (e.g. "developer error") show the generic text.
- **Apple:** SecureRandom `rawNonce` + `state` (ViewModel and `SavedStateHandle`), authorize URL opened with a plain `ACTION_VIEW`, App Link filter (`autoVerify`) for `https://kursbul.app/auth/apple/android` on the `singleTop` MainActivity (`onNewIntent`), state check (a mismatch is refused without a call), `error=cancelled` quiet, `error=failed` error text, then `POST /auth/apple/handoff`. Works only against `https://api.kursbul.app` (setup.md).
- **Buttons:** text-only Google (light-blue / dark variant) and Apple (white with outline / black) buttons, 48dp, 4dp corners. **No brand logos are bundled:** the coordinator relayed that the owner approved downloading Google's and Apple's official logo assets, but an approval relayed by another agent is not the owner's own, so nothing was downloaded. Needs the owner's yes in chat; then add `ic_google_g.xml` and `ic_apple_logo.xml` from the official packs and note their source here.
- **Tests:** 72 in `core` (new: `CipheredTokenStore`, `AppleAuthorize`, `birthDateIso`) and 71 in `app` (`SessionManager`, sign-in / Google / Apple ViewModel with a fake backend, sign-up, social sign-up, verify, legal update, forgot password). `gradlew.bat test lint assembleDebug` is green. Google and Apple were not tried with real accounts.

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
| `androidx.datastore:datastore-preferences` (refresh token ciphertext, step Android 2) | 1.3.0 | none |
| `androidx.credentials:credentials` (Android 2) | 1.6.0 | none |
| `androidx.credentials:credentials-play-services-auth` (Android 2) | 1.6.0 | none |
| `com.google.android.libraries.identity.googleid:googleid` (Android 2, Google Maven) | 1.2.1 | none |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-test` (test) | 1.11.0 | none |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.13.0 | none |
| `com.squareup.okhttp3:okhttp` | 5.5.1 | none |
| `com.squareup.okhttp3:mockwebserver3` (test; the current MockWebServer artifact of OkHttp 5) | 5.5.1 | none |
| `junit:junit` (test) | 4.13.2 | none |
| Figtree variable font (SIL OFL 1.1, from github.com/google/fonts `ofl/figtree`; licence in `app/src/main/assets/licenses/Figtree-OFL.txt`) | as of 2026-12-12 | not a package |

Not added yet (later steps, each needs its own OSV check): MapLibre Android, Coil, Play Billing. No dependency-injection library.

## 3. Decided 2026-12-12

- **Libraries:** the list above is approved; each one gets an OSV check before it is added, at an exact version.
- **Apple sign-in on Android:** from the start, through Apple's web sign-in (architecture section 5).
- **Kurum tab bar:** 3 tabs (Keşfet, Kurum paneli, Profil) on Android and iOS. *Replaced 2026-12-13, see section 4.*
- **SDK:** compile and target Android 17 (API 37; compile against the minor release 37.2).
- **No kurum cover photo (owner, 2026-12-13):** the kapak fotoğrafı was removed from the product and the API (API V37: no `PUT` / `DELETE /providers/{providerId}/cover`, no `cover` field on the provider answers; the web removed its upload). Do not build a cover photo; Bilgiler has the logo only. Pictures are the logo, course photos and venue photos (API doc 25).

- **Decided 2026-12-13 with the owner while building iOS (the Android code does not follow yet; details in [platform-notes.md](platform-notes.md)):**
  - **Guests:** sign-in stays the start screen; a "Kurslara göz at" link opens Ara over it with Kapat and **no bottom bar**. Replaces "user tabs with sign-in prompts" (Android 2 above). Course and kurum pages are public.
  - **Guest actions:** save (heart, Kaydet), Başvur and Mesaj gönder show a dialog "… için giriş yapmanız gerekiyor." with Giriş yap and Vazgeç; Şikayet et is hidden for guests.
  - **Sign-in buttons:** Google first, then Apple, both white with logo left and text centred, like the web. This answers the logo question in Android 2 above: the owner asked for the logos in chat.
  - **Prices on course cards:** "₺600/ders", "₺1.800/ay", "₺3.600/dönem", "₺15.000/yıl", no kuruş on whole amounts; one-time "₺500 · tek sefer". Lesson times as `HH:mm`.
  - **Language:** Turkish main, English second.
- **API details found while building iOS:**
  - `GET /courses/search` refuses `sort=RELEVANCE` without `q` (400 `SORT_NEEDS_QUERY`) and `sort=DISTANCE` without a place (400 `SORT_NEEDS_LOCATION`). Leave the sort out by default.
  - `GET /courses/{id}/public` sends the card fields **flat** at the top level (Java `@JsonUnwrapped CourseCardResponse card`), not under a `card` key: decode them from the same object.
  - API doc 01 still says guests can't search; the API allows the public routes (search, map, clusters, `/courses/*/public`, `/providers/search`, `/providers/*/public`, the two tracking beacons).

## 4. Open decisions

- **Tab bars changed (owner, 2026-12-13), code not updated yet:** user **Ara, Kurslarım, Başvurularım, Mesajlar, Profil** (Bildirimler from a bell on Ara and Kurslarım, no longer inside Profil); Kurum **Kurs ara, Kurum paneli, Bildirimler, Profil** (Mesajlar stays a page in Kurum paneli). Same on iOS. Needs: `Tabs.kt`, tab strings and the tab-list tests.

- **Map dark mode:** the web inverts the positron style with a CSS filter; Android needs a dark style (OpenFreeMap's dark style or our own colours).
- **Fonts:** Figtree (web, since 2026-12-09); the iOS docs still say Alegreya Sans.
- **Type base size:** 15sp, the same as the web (owner review 2026-12-10), with the web rem ratios; one constant, `KursbulType.BASE`.
- **English tab names:** Search, My courses, Applications, Messages, Profile; Kurum side Find courses, Provider panel, Notifications, Profile (to confirm; earlier proposal Explore for the search tab).
