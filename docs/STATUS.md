# Status

Last updated: 2026-12-12.

## 1. Steps

| Step | What | Needs | State |
|---|---|---|---|
| Android 0 | Docs: architecture, platform notes, setup | — | ✅ Written 2026-12-12 (not committed) |
| Android 1 | Skeleton: Gradle project, `core` module (ApiClient, AuthSession, errors, auth and account models, validation), theme from tokens, both tab bars with empty screens | library approval | ⏳ Open |
| Android 2 | Sign-in: email + password, Google (Credential Manager), Apple (web sign-in + handoff), sign-up, verify email, forgot password, legal update screen | Android OAuth client (setup step 2); API: Apple android-callback + handoff routes; web: `assetlinks.json` and the `/auth/apple/android` page; Apple Return URL (setup 2a) | ⏳ Open |
| Android 3 | Keşfet: filters, list, map (MapLibre), course page, kurum page, save | | ⏳ Open |
| Android 4 | User tabs: Kurslarım, Başvurularım (apply flow), Mesajlar, Profil (Kaydettiklerim, Kampanyalar, Bildirimler, Ayarlar) | | ⏳ Open |
| Android 5 | Kurum paneli: Genel bakış, Kurum pages, Kurslar, Başvurular, Mesajlar, İstatistikler | | ⏳ Open |
| Android 6 | Club management: Öğrenciler, Aidat (with payment reminders), Yoklama, Malzeme | | ⏳ Open |
| Android 7 | Üyelik with Play Billing | API Google Play checks (doc 27) | ⏳ Open |
| Android 8 | Play: internal testing, closed test (12 testers, 14 days), store listing, data safety form | upload key, payments profile | ⏳ Open |
| Later | Push (FCM) | Firebase project, API push sending | ⏳ Open |

## 2. Libraries (approved 2026-12-12; OSV check before adding each, exact versions)

Compose BOM + Material 3, Activity Compose, Lifecycle ViewModel Compose, Navigation Compose, kotlinx-coroutines, kotlinx-serialization, OkHttp, DataStore, Credential Manager + `googleid`, MapLibre Android, Coil, Play Billing; test: JUnit, kotlinx-coroutines-test, MockWebServer.

## 3. Decided 2026-12-12

- **Libraries:** the list above is approved; each one gets an OSV check before it is added, at an exact version.
- **Apple sign-in on Android:** from the start, through Apple's web sign-in (architecture section 5).
- **Kurum tab bar:** 3 tabs (Keşfet, Kurum paneli, Profil) on Android and iOS.

## 4. Open decisions

- **Map dark mode:** the web inverts the positron style with a CSS filter; Android needs a dark style (OpenFreeMap's dark style or our own colours).
- **Fonts:** Figtree (web, since 2026-12-09); the iOS docs still say Alegreya Sans.
