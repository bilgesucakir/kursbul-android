# Status

Last updated: 2026-12-20.

## 1. Steps

| Step | What | Needs | State |
|---|---|---|---|
| Android 0 | Docs: architecture, platform notes, setup | — | ✅ Written 2026-12-12 |
| Android 1 | Skeleton: Gradle project, `core` module (ApiClient, AuthSession, errors, auth and account models, validation), theme from tokens, both tab bars with empty screens | library approval | ✅ 2026-12-12 (see below) |
| Android 2 | Sign-in: email + password, Google (Credential Manager), Apple (web sign-in + handoff), sign-up, verify email, forgot password, social sign-up, legal update screen, `KeystoreTokenStore`, session start, signed-out experience | Google: Android OAuth client (setup 2); Apple: API routes (built), web `assetlinks.json` + `/auth/apple/android` page, Apple Return URL (setup 2a) | ✅ 2026-12-12 (see below; Google and Apple not tried with real accounts) |
| Android 3 | Ara: filters, list, map (MapLibre), course page, kurum page, save | | 🟡 Partly done: 3c (2026-12-20) maps (Ara Liste / Harita, course page place map + nearby stops, kurum locations map); 3a (2026-12-13) guest list and pages; 3b (2026-12-18) filters, course finder, save, Şikayet et, logos and photos, tab bars, Görünüm; Başvur built in Android 4; Mesaj gönder open |
| Android 4 | User tabs: Kurslarım, Başvurularım (apply flow), Mesajlar, Profil (Kaydettiklerim, Ayarlar), Bildirimler | | 🟡 Partly done: Başvurularım and Başvur built (see "Android 4: Başvur and Başvurularım"), Profil with Kaydettiklerim and Oturumlar; Mesajlar (user side), Mesaj gönder and Engellenen kurumlar built (see "Android 4: Mesajlar"); Profil settings built: Şifre ve e-posta, Bildirim ayarları, İlgi alanları, Verilerimi indir (see "Android 4: Profil settings"); Kurslarım, kurs alanı and Davet kodu ile katıl built (see "Android 4: Kurslarım"); Bildirimler built (see "Android 4: Bildirimler"). Kampanyalar dropped: the web has no user page for it (promotions are admin only) |
| Android 5 | Kurum paneli: Genel bakış, Kurum pages, Kurslar, Başvurular, Mesajlar, İstatistikler | 5a done 2026-12-23 (home, Bildirimler tab); 5b Kurslar + course form done 2026-12-23; İstatistikler done 2026-12-24 (ahead of 5d); next 5c Başvurular + Mesajlar, 5d Kurum pages | 🔨 In progress |
| Android 6 | Club management: Öğrenciler, Aidat (with payment reminders), Yoklama, Malzeme | Course tabs Üyeler, Yoklama, Aidat done 2026-12-24 (see "Kurslar" above) | 🟡 Partly done: the kurum-wide Öğrenciler, Aidat and Malzeme pages are open |
| Android 7 | Üyelik with Play Billing | API Google Play checks (doc 27) | ⏳ Open |
| Android 8 | Play: internal testing, closed test (12 testers, 14 days), store listing, data safety form | upload key, payments profile | ⏳ Open |
| 2026-12-23 | Push (FCM) | Firebase Installation IDs: the phone registers after sign-in (`POST /accounts/{id}/devices`), is removed at sign-out; 5 channels; tap opens the page; permission asked after the first application or message | ✅ Built (`push/`); end-to-end checked 2026-12-23 on the Pixel_9 emulator: the phone registered (FID) and a kurum action on the web arrived as a push |

### Android 4: Başvur and Başvurularım (2026-12-20)

- **Başvur** (course page, USER only; guests keep the sign-in prompt): `ApplyScreen` + `ApplyViewModel`. Arrows on the band (`ChevronSteps`, shared with the course finder): Kim için, Kursiyer, Veli (only under 18), Sağlık, Onay. The same fields and checks as the web (`core/applications/ApplyForm.kt`: names, birth date and age, grade for Eğitim, gender, phone length, guardian block, Spor height/weight, support needs, health warnings and consent, Aydınlatma Metni, Veli Beyanı). "Kendim" fills from the account and locks the fields. Every API error code of doc 19 has its own words at its field (`ApiErrorText.kt`). `GET /legal/versions` is read when the form opens; the consent links open the texts in the browser. `apply-start` is sent once when the form opens for a course that takes applications. After sending, the app goes to Başvurularım and shows the new application with the green "Başvurunuz gönderildi" card. Nothing typed is saved anywhere; it lives in the ViewModel until sent.
- **Başvurularım**: `ApplicationsScreen` (band with the count, status filter chips, a card per application with the status pill in the web colours: green accepted, amber tryout pending, red negative ends, grey sent/in review; "Seçme: when, where" for rows that wait for a tryout; numbered pages; pull to refresh; empty state with "Kurs ara"). `ApplicationDetailScreen`: course, kurum, status, tryout, the kurum's answer, every answer as sent (health block only while it exists), dates, and the actions: "Başvuruyu geri çek" (coral, with a confirmation), "Kurstan ayrıl" (accepted only) and "Sağlık bilgisi onayını geri çek". Each asks first.
- **Still "Yakında"**: "Mesaj gönder" (Mesajlar is not built). The application page has no message button for the same reason.
- **Not done on a live API**: no application was sent or withdrawn; everything is tested with fakes and MockWebServer.
- **Tests**: `ApplyFormTest`, `ApplicationApiTest` (core); `ApplyViewModelTest`, `ApplicationsViewModelTest`, `ApplicationDetailViewModelTest`, `ApiErrorTextTest` (app).

### Android 1 (2026-12-12): what is in it

- **Gradle project:** `:core` (pure Kotlin/JVM) and `:app` (`com.kursbul.app`, versionCode 1, versionName 0.1.0, minSdk 26, compile and target **37**, compile SDK **37.2**). Wrapper Gradle 9.9.4 with `distributionSha256Sum` (checked against the official `.sha256`). Version catalog with exact versions. `.gitattributes` (CRLF everywhere except `gradlew`), standard Android `.gitignore`.
- **`core`:** `api` (`ApiClient` on OkHttp with suspend calls and the injected base URL, path segments encoded one by one, `ApiError {status, code, retryAfterSeconds}` without the server message, `Retry-After` as seconds or HTTP date, unknown enum values decode to `UNKNOWN`, `BaseUrl.require`, `AccountApi`, `LegalApi`), `auth` (`TokenStore`, `InMemoryTokenStore`, `AuthSession` with one shared refresh through a mutex that survives the cancellation of the caller, refresh 30 s before expiry, 401 → one refresh and one retry, a refused refresh 400/401/403 ends the session, a network failure / 429 / 5xx keeps the refresh token, `AuthApi` for every public call of doc 13 incl. Google, Apple, Apple handoff, social complete and 2FA verify, `DeviceLabel`), `model` (login, refresh, logout, register, verify email, forgot/reset, social answers `SESSION` / `SIGNUP_REQUIRED` / `TWO_FACTOR_REQUIRED` as `SignInOutcome`, `Account` with `accountType` and `legalUpdateRequired`, `LegalVersions`), `validation` (the web rules: names, email, password, birth date).
- **`app`:** `KursbulApp` + `AppContainer` (ApiClient and AuthSession with an in-memory token store; the Keystore store is step Android 2), theme from `tokens.css` (light and dark colours, Figtree variable font, type scale, shapes, spacing; every Material colour role set, so no default purple), Navigation Compose with the bottom bar (user 5 tabs, kurum 3 tabs, one back stack per tab), empty tab screens, the Kurum paneli page list as non-clickable rows, a debug-only "Kullanıcı / Kurum" switch on Profil, edge-to-edge, tr + en strings (incl. the web's error-code texts), `locales_config.xml`, `allowBackup=false` + data extraction rules, debug-only cleartext network config for `10.0.2.2` and `localhost`, placeholder launcher icon (a plain "K" on the Kursbul blue; replace before the store listing).
- **Tests:** 59 in `core` (decoding fixtures, error mapping incl. 429, path encoding, one refresh for 20 concurrent 401s, refused refresh ends the session, network failure keeps the token, proactive refresh, cancellation, validation cases mirroring the web tests) and 11 in `app` (tab lists, panel page order, error texts, `ShellViewModel`). `gradlew.bat test lint assembleDebug` is green; lint runs with warnings as errors on both modules, debug and release.
- **CI:** `.github/workflows/android.yml` (test, lint, assembleDebug; actions pinned to commit SHAs).

### Android 3a (2026-12-13): what is in it

- **Sign-in look:** as the web (centred 45sp wordmark + purpose sentence, surface card with centred heading, fields, primary button, "veya", Google then Apple both white with #747775 outline and centred text, links, "Kurslara göz at" with search icon). `Color.kt` compared with `tokens.css` light and dark: no differences found.
- **Signed-out start:** the app opens on sign-in (no tabs, no bottom bar); the tabs come only after a sign-in, and a sign-out returns to sign-in. "Kurslara göz at" opens guest Ara over it with Kapat.
- **Ara list:** `GET /courses/search` with `q` and paging (10 per page, no `sort`), rows like the web CourseRow (price as ₺600/ders, ₺1.800/ay, ₺3.600/dönem, ₺15.000/yıl, ₺500 · tek sefer; a discounted price shows with the old one struck through), heart on rows, loading, empty, error with retry. Numbered pages under the list like the web search (`PagerNav`: < 1 … 4 5 6 … 20 >, always shown, "1" for a single page, arrows greyed out at the ends; owner 2026-12-13), not endless scrolling.
- **Course page and kurum page** (public `/courses/{id}/public`, `/providers/{id}/public`): back arrow, title with heart, Başvur and Mesaj gönder (guests), kurum link, facts, schedule, price, equipment, place, access, health, contact; kurum page with about, hours, locations, course list (10 a page with the Kurs ara pager when there are more, like the web; a new page scrolls back to the "Kurslar" heading; owner 2026-12-20). No Şikayet et for guests. Signed-in people get the same pages from the Ara tab without save/apply/message buttons.
- **Guest dialog:** Kaydet, Başvur and Mesaj gönder show "Giriş yapın" with the matching sentence, **Giriş yap** (back to sign-in) and **Vazgeç**.
- **Not built:** filters, map, photos and logos (Coil step), signed-in save/apply/message, tracking beacons (contact tap, apply start). The old "sign in to see" prompts in the tabs are unreachable now but still in the code.
- **Tests:** core decoding and API tests, app tests for price format, schedule text, guest texts and string parity, SearchViewModel paging and errors, LoadViewModel.

### Android 3b (2026-12-18): what is in it

- **Tab bars (owner 2026-12-13):** user Ara, Kurslarım, Başvurularım, Mesajlar, Profil; kurum Kurs ara, Kurum paneli, Bildirimler, Profil (`Tab.FIND`, `Tab.NOTIFICATIONS`). The bell on every user tab (Ara, Kurslarım, Başvurularım, Mesajlar, Profil; owner 2026-12-23) opens Bildirimler (built 2026-12-23) with a back arrow. English: Search, Find courses, Notifications.
- **Theme to design v2:** radii 8 / 12 (were 7 / 11), `small` text 14.5sp (0.9667 of 15), `tag` 12.75sp; colours light and dark were already equal to `tokens.css`. Buttons and fields stay 44dp (the web value on touch screens), chips 36dp, touch targets 48dp (`KursbulSpacing.touch`). No borders or dividers. PagerNav arrows have no background box (48dp, ink when usable, faint when not).
- **Filters:** funnel button next to the search field (outline with no filter, filled blue with any; description says how many), bottom sheet "Filtreler" with close, sort chips, type, branch (search, featured first, "+ N branş"), age or grade, lesson format, in person / online, city and district, days, earliest start / latest end, free / paid, min and max price, discounted, no extra fees, period, sports (who, para, tryout), kurum type, equipment, free trial, accepting applications, accessibility (open to disabilities, types, approach, wheelchair, venue features). Active filters are removable chips under the search; "Temizle"; empty result offers "Tüm aramayı temizle". Results reload on every change, paging kept. Logic in `core` `SearchFilters` (normalising like the web: a district needs its city, max below min dropped, sort RELEVANCE only with a text, DISTANCE only with a point, sports-only filters need the sports type, age wins over grade). **Not in the sheet:** weekly sessions / hours, date range, neighbourhood, sort DISTANCE and "Konumumu kullan" (need the location permission step).
- **Kurs bulmama yardım et:** full-screen dialog from a button on Ara: 5 skippable steps, "n / 5", "Hangi spor branşı?" lower-cased with Turkish rules, up to 5 rows, "Tüm sonuçları gör" (applies the filters to Ara), "Baştan başla", zero results offers removing the branch, lesson type, place or age. Logic in `core` `Finder` (tests mirror `finder.test.ts`). Device location is not offered (no permission flow yet): city and district only.
- **Save, Şikayet et, beacons:** signed-in USER accounts get a working heart (filled when saved; ids from `GET .../saved-courses/ids`, `PUT` / `DELETE` per course) on rows, the course page and the kurum page. Şikayet et (COURSE or PROVIDER, 1 to 500 characters, 409 `ALREADY_REPORTED` has its own text) for signed-in people only: a red flag button with its word at the top right of the band, across from Geri (`BackRow`, owner 2026-12-20; it was a link at the foot of the page). The `contact-tap` beacon is sent when the phone or email of a course is tapped. Kurum accounts see no hearts.
- **Pictures (Coil 3.7.0):** kurum logo on the kurum page header (initials in a tinted square when there is none or it fails), course photos on the course page (first large, others medium). Rows show no photo, like the web. Mesajlar logos wait for Mesajlar.
- **Görünüm (Profil):** Dil (Türkçe / English) and Tema (Cihaz / Koyu / Açık) as segmented tiles, saved in DataStore (`kursbul_appearance`), read once before the first frame (window colour painted first). Language: `LocaleManager` on Android 13+, below that `attachBaseContext` wrapper + recreate (no appcompat). Not on the sign-in screen (it is not quiet there): guests follow the device, or what was saved earlier.
- **Not built, open (needs its own step):** Başvur (apply flow and the `apply-start` beacon) and Mesaj gönder show a "Yakında" dialog; Başvurularım and Mesajlar tabs are still empty; Bildirimler is empty.
- **Tests:** core 70+ (filters, finder, saved ids, appearance), app tests for ReferenceViewModel, FinderViewModel, report errors, initials, tab lists, existing ones kept.

### Android 4, Profil part (2026-12-20, branch `feat/profile-saved`)
- **Profil**: "Çıkış yap" is coral (`DangerButton`). Cards in the web order: signed-in person, Hesap bilgileri (name and phone editable, `PUT /accounts/{id}/profile` as the web: home location sent back, language left out; email with verified state and birth date shown read-only), Görünüm, then rows to **Kaydettiklerim** (USER only) and **Oturumlar**, and **Hesabı sil** (coral bar, dialog with the password, or the emailed code for Google/Apple-only accounts; signs out after the 204).
- **Kaydettiklerim** (`GET /accounts/{id}/saved-courses`): navy band with back arrow, "N kurs kaydettiniz", the same `CourseRow` as Ara with a filled heart that removes the row ("Geri al" offered), numbered pages, pull to refresh, refresh when coming back from a course, empty state with "Kurs ara". Opens the course page inside the Profil tab.
- **Oturumlar**: devices list, "Bu cihaz" pill, "Oturumu kapat", "Tüm cihazlardan çıkış yap" (revoke-all, then signs out here).
- **Yakında rows** (all built since, see "Android 4: Profil settings" and "Android 4: Mesajlar"). Gender is not on the Account in the API or the web profile, so it is not shown.
- Not run on a device yet (hand testing: save/unsave from Profil, edit name/phone, end another session).

### Design 3.0 (2026-12-20)

- **Theme:** the app now has the web's Design 3.0 "Arena" look: navy band `#002A5E` with faint court lines and the five-colour stripe, action blue `#0067E6`, the five type colours, page / surface / field / ink in light and dark, 16 dp cards, 24 dp pill buttons and fields, Figtree up to weight 900. Tokens, shapes, sizes and the Compose-to-web name map are saved in `docs/design-3.0.md`; the code is in `ui/theme/` and `ui/components/D3Components.kt`.
- **Screens redone:** sign-in, sign-up and the other auth screens (`AuthFrame`: band with the big wordmark and "Spordan müziğe, size en uygun kursu bulun.", then the card), Ara (band with title, round white search field, funnel, type pills, filter chips, result count; rows with a type-colour logo square; pager), filter sheet and course finder (navy header, finder with a step strip), course page and kurum page (band with back chip, name, kurum; cards with a coloured section bar), Kurslarım, Bildirimler, Profil (Görünüm as segmented switches), Kurum paneli (quiet band), bottom bar, "Yakında" and sign-in dialogs. Behaviour, strings (one changed: the sign-in sentence), tests and accessibility are unchanged.
- **Fixed 2026-12-20:** the finder test now accepts the place step with "Devam" (skipping it forgets the position); `activity-compose` is 1.13.1 (OSV: none). `test`, `lint` and `assembleDebug` pass.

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

### Android 4: Mesajlar (2026-12-20, branch `feat/messages`)

User side only (the kurum side comes with the panel). Built like the web (`chat/*`, `MessagesView`, `NewMessageView`, `AccountBlockedView`):

- **Core:** `model/Chat.kt`, `api/ChatApi.kt` (`Chat` interface: list, get, messages with `before`/`after` cursors, send, start, read, block, unblock, blocks), `chat/ChatLogic.kt` (merge pages, day lines by Istanbul day, body check 1 to 2000, characters left in the last 200, kurum accent hash as the web `hueClass`). No `/me`: the account id is in every path.
- **Mesajlar tab:** `MessagesScreen` (band, one card per conversation: logo or initials in the kurum's accent, name, course, last line with "Siz: ", short time, unread count; "Daha fazla göster"; pull to refresh; empty state with "Kurs ara"). The list is read again every 30 s while the screen is in front (`PollWhileResumed`, nothing runs while hidden, one run when it comes back).
- **Conversation:** `ConversationScreen`: short navy head (back, logo, kurum name and course both with a chevron and clickable, "Engelle" icon), messages oldest first with date pills, own on the right in blue, the kurum's with its colour bar, application steps as quiet lines that open the application, "Daha eski mesajlar", composer with a send icon button, characters left, errors by code. Opened = marked read; polled every 10 s; a refused send re-reads the conversation so the composer follows `canSend`. Block asks first; blocked shows "Engeli kaldır". Şikayet et is the flag on a message of the kurum (ReportDialog, target `MESSAGE`).
- **Mesaj gönder** (course page, kurum page, application detail): opens `NewMessageScreen` (kurum, course, one box, Gönder) and then the conversation, inside the tab the person came from, so back returns to the page. The application detail opens the existing conversation when `conversationId` is set. Guests keep the sign-in prompt. `ComingSoon` is removed.
- **Engellenen kurumlar** (Profil): rows with date and an icon-only unblock (asks first).
- The kurum name on the application band is now clickable with a chevron (opens the kurum page).
- **Left out:** an unread badge on the Mesajlar tab icon (the web nav has none, only the bell); sorting (kurum side only); `courseId` on a single message.

### Android 4: Profil settings (2026-12-20, branch `feat/account-settings`)

The Profil rows that said "Yakında", built like the web account pages (`src/views/account/`). Profil now lists: Kaydettiklerim and **İlgi alanları** (USER only), Oturumlar, **Şifre ve e-posta**, **Bildirim ayarları**, Engellenen kurumlar (USER only), **Verilerimi indir**; Hesabı sil stays on Profil. Each row is a link with a short line under it; `SoonRow` and its strings are gone.

- **Core:** `model/AccountSettings.kt` (requests that never print a secret, preferences, branch interests), new `AccountApi` calls (password, the three email-change steps, notification preferences, branch interests, data export as text), `account/Interests.kt` (limit 20, toggle, same-set check, Turkish-aware search and sort, the web "first 10 plus chosen" rule). `Branch` and `BranchInterest` share the `Named` interface.
- **Şifre ve e-posta** (`SecurityScreen`, `SecurityViewModel`): Şifre card (current and new password, the rule under the field, "all sessions close" note). After the 204 the app signs out and the sign-in screen says "Şifreniz değiştirildi…" (new one-time `SessionManager.notice`). A Google- or Apple-only account gets the "no password, none can be added" sentence (the web's pointer to "Giriş yöntemleri" is left out: Android has no such page yet). E-posta card: only the new address and "Kod gönder"; the proof is asked in a dialog (password, or a code mailed to the current address first, with "Kodu tekrar gönder"); then the code from the new address, "Kodu tekrar gönder" with the 60 s countdown, "Baştan başla". A wrong password or code stays in the dialog; `CODE_COOLDOWN` starts the countdown from `Retry-After`. After the change the account is read again.
- **Bildirim ayarları** (`NotificationPrefsScreen`): the EMAIL switches only (user: Başvuru durum değişiklikleri, Seçmeler, Yeni mesaj, Aidat hatırlatmaları; kurum manager: Yeni başvuru, Başvuru durum güncellemeleri, Yeni mesaj), a missing one counts as on, Kaydet only when something changed and it sends only these switches; the two notes under it. Rows are switches (platform habit), the words are the web's.
- **İlgi alanları** (`InterestsScreen`, USER only): the chosen branches as one sorted line, "İlgi alanları ekle" opens the picker in the card (Branş ara, "N / 20 seçildi", one group per course type with its colour dot, chips, "+ Daha fazla" after 10, "Bitti"); a 21st tick is refused with the web sentence; Kaydet appears only while the choice differs and sends the whole set. Branches come from the public reference lists.
- **Verilerimi indir** (`DataExportScreen`): the web text and button. The system save dialog opens first with `kursbul-verilerim-YYYY-MM-DD.json` (Istanbul date); the JSON is read only after a place is chosen and written straight there. A refused or failed download removes the empty file. No share sheet (see platform-notes).
- **Errors:** `UNKNOWN_BRANCH` and `INTERESTS_FOR_USERS_ONLY` have their words; the others were already mapped.
- **Left out (as before):** "Giriş yöntemleri" (link and unlink Google / Apple) is not on Android yet; the web has it under Profilim.
- **Tests:** `AccountSettingsApiTest`, `InterestsTest` (core); `SecurityViewModelTest`, `AccountSettingsViewModelsTest` (app).
- **Seen on the emulator** (dark, live API, 2026-12-20): the Profil rows, Şifre ve e-posta with its field errors, Bildirim ayarları with the account's real switches (one flipped and back, not saved), İlgi alanları with the picker and "+ Daha fazla", Verilerimi indir up to the save dialog (cancelled). **Not done on a live account:** no password or email was changed, no setting or interest was saved, no file was downloaded.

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
| `androidx.activity:activity-compose` | 1.13.1 (from 1.13.0, OSV checked 2026-12-20) | none |
| `androidx.lifecycle:lifecycle-viewmodel-compose`, `lifecycle-runtime-compose` | 2.11.1 | none |
| `androidx.navigation:navigation-compose` | 2.10.2 | none |
| `androidx.datastore:datastore-preferences` (refresh token ciphertext, step Android 2) | 1.3.0 | none |
| `androidx.credentials:credentials` (Android 2) | 1.6.0 | none |
| `androidx.credentials:credentials-play-services-auth` (Android 2) | 1.6.0 | none |
| `com.google.android.libraries.identity.googleid:googleid` (Android 2, Google Maven) | 1.2.1 | none |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-test` (test) | 1.11.0 | none |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.13.0 | none |
| `io.coil-kt.coil3:coil-compose`, `coil-network-okhttp` (Android 3b, newest stable 2026-12-18) | 3.7.0 | none |
| `org.maplibre.gl:android-sdk` (Android 3c maps; its GeoJSON helper comes along as a transitive part) | 13.8.1 (from 13.8.0 on 2026-12-23; first 11.11.0) | OSV checked 2026-12-23, none |
| `com.squareup.okhttp3:okhttp` | 5.5.1 | none |
| `com.squareup.okhttp3:mockwebserver3` (test; the current MockWebServer artifact of OkHttp 5) | 5.5.1 | none |
| `junit:junit` (test) | 4.13.2 | none |
| Figtree variable font (SIL OFL 1.1, from github.com/google/fonts `ofl/figtree`; licence in `app/src/main/assets/licenses/Figtree-OFL.txt`) | as of 2026-12-12 | not a package |

Not added yet (later steps, each needs its own OSV check): Play Billing. No dependency-injection library.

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

- **Built 2026-12-24 (web and Android, see "İstatistikler" below). Was: a visual İstatistikler (owner 2026-12-23), web and Android.** Redo the page as clear, plain charts: bar charts, circle (donut) charts and similar, good-looking and simple, few words, no clutter. Show the views of each course (görüntülenme sayısı; the API already counts views, doc 22 overview / funnel) next to its applications. Same design on the web panel and the Android İstatistikler page. Not started; do it after the Android panel steps. **Design chosen (owner 2026-12-23):** build it like docs/mocks/istatistikler-mock.html (kursbul-vue-ui): top tiles with change against the previous period, Görüntülenme ve başvuru steps, weekly bars, Kurslara göre (views, applications, rate, accepted), status and gender rings, age and demand bars; type colours with every number written next to its colour. (web note: kursbul-vue-ui docs/tabs/panel-stats.md section 3)

- **Tab bars changed (owner, 2026-12-13), done in Android 3b:** user **Ara, Kurslarım, Başvurularım, Mesajlar, Profil** (Bildirimler from a bell on Ara and Kurslarım, no longer inside Profil); Kurum **Kurs ara, Kurum paneli, Bildirimler, Profil** (Mesajlar stays a page in Kurum paneli). Same on iOS. Needs: `Tabs.kt`, tab strings and the tab-list tests.

- **Map dark mode (done 2026-12-20):** the web inverts the positron style with a CSS filter; Android uses OpenFreeMap's own dark style (`https://tiles.openfreemap.org/styles/dark`) when the theme is dark and positron in light (`ui/map/MapLibreView.kt`). Looked fine on the emulator; the light path was not screenshotted (the app was set to dark).
- **Fonts:** Figtree (web, since 2026-12-09); the iOS docs still say Alegreya Sans.
- **Type base size:** 15sp, the same as the web (owner review 2026-12-10), with the web rem ratios; one constant, `KursbulType.BASE`.
- **English tab names:** Search, My courses, Applications, Messages, Profile; Kurum side Find courses, Provider panel, Notifications, Profile (to confirm; earlier proposal Explore for the search tab).

## Maps (Android 3c, 2026-12-20)
- **Ara Liste / Harita:** a `SegmentedSwitch` in the band; Harita shows the map with the list's filters (`SearchMapViewModel`, `SearchMapPane`). Same endpoints and rules as the web: a view up to 1.5 x 2.0 degrees asks `/courses/map` (pins), a wider one `/courses/map/clusters`; with no place chosen the map opens on the clusters of everywhere and fits to them; the request waits 450 ms after the camera stops. Pins are blue teardrops with the count and wide-view bubbles are blue circles (as the web), venue maps use MapLibre's default marker; a tap opens a card with up to 2 courses (+ "N more"), a tap on a course opens the course page. Online-only filter: a note, no request. No location permission asked.
- **Course page, Yer:** a small map (no gestures, 200 dp) with the venue point, a tap opens it big in a dialog (move and zoom); the nearby stops are the API list (`transitStops`), as on the web, not map points. Only for venue courses that show their exact address.
- **Kurum page, Konumlar:** the same small map with every exact venue.
- Code: `core/search/MapArea.kt` (pure rules, tested), `ui/map/MapLibreView.kt` (AndroidView wrapper, lifecycle through a `LifecycleEventObserver`, released on dispose), `feature/search/{SearchMapPane,SearchMapViewModel,VenueMap}.kt`. Attribution button stays (bottom right).
- Open: no list under the Harita for screen readers (the Liste view is the accessible equivalent; the map has a "Harita: N kurs" description); light basemap not screenshotted.

## Android 4: Kurslarım (2026-12-23)

Client calls to the endpoints the web already uses (no API change): `core/api/MyCoursesApi.kt`, models in `core/model/MyCourses.kt`, join form logic in `core/applications/JoinForm.kt`.

- **Kurslarım** (`feature/mycourses/MyCoursesScreen.kt`): band with the bell and "Davet kodu ile katıl"; one card per accepted course (type dot, name, kurum, "X için" when it is someone else); the card and its arrow open the kurs alanı. Yaklaşan etkinlikler (next 5), onay bekleyen katılımlar with Geri çek (dialog), "Kurs alanında neler var?". Pull to refresh.
- **Kurs alanı** (`CourseSpaceScreen.kt`), laid out as the web: band with "Kurs alanı" as the main title (owner 2026-12-23, web too), then the course name (opens the course page), the kurum (opens its page; the id falls back to the public course's kurum like the web); then "X için", the type pill and the ages / format / level line (web `audience`); tabs Program (default), Yoklama, Aidat, Duyurular, Etkinlikler (Yaklaşan / Geçmiş). Program is the web's week in its phone layout (`ProgramWeek.kt`, logic in `core/space/Week.kt`): week switcher with Bu hafta, the colour key, then the seven days with lessons (type colour, only between the course dates, with Katıldınız / Katılmadınız on past days) and events (blue), in Istanbul time. Each part loads when opened; announcements and events page 20 at a time with "Daha fazla göster" like the web. Read marks are sent once per item. İşlemler as the web side card: Mesaj gönder (green, full width), Kurstan ayrıl (coral-tinted; asks who when several people take the course; not for a row the kurum entered itself), and the "contact the kurum" note when the kurum entered the row.
- **Davet kodu ile katıl** (`JoinCourseScreen.kt`): the code is checked for shape (8 characters, no 0/O/1/I/L) before any lookup; then the course, Öğrenci (name, birth date, gender only when the course asks, grade only for Eğitim), Veli under 18 (filled from the account) and the consents with the legal versions. Sending goes back to Kurslarım, where the request waits for the kurum.
- **Checked on the emulator** with the demo veli account: list, kurs alanı (Duyurular, Program, Yoklama), join code page, bell on all five tabs. Not tried: sending a real join (needs a live code) and leaving a course (changes live data).

## Android 4: Bildirimler (2026-12-23)

The user's inbox, as the web NotificationsView (Design 3.0). Client calls only: `core/api/NotificationsApi.kt` (list with unreadOnly and paging, one read, all read), model `core/model/Notifications.kt`, the rules in `core/notifications/Inbox.kt` (kind, sentence, where a tap goes, Istanbul days; tests in `InboxTest`).

- **Page** (`feature/notifications/NotificationsScreen.kt`, `NotificationsPage`): opened from the bell on every user tab. Band with back, title, Tümü / Okunmamış and the double-tick "Tümünü okundu işaretle" while something is unread. Rows grouped by day (Bugün, Dün, the date), each with the unread dot, a round badge coloured by kind (başvuru blue, mesaj green, kurs alanı yellow, aidat orange, ended coral, new course match purple), the sentence (bold when unread), "Kurs: ..." and the time ("2 saat önce", "19 Ara 10:42"). A page of 10 at a time with the pager, as the web on a phone. Pull to refresh; read again when the page comes back.
- **Opening a row** marks it read and goes to its page: kurs alanı (Etkinlikler for a new event), Kurslarım (join notices), the conversation or Mesajlar, the course page, or the application in Başvurularım.
- **Course names** come from the account's courses, applications and conversations (100 each, best effort; an unknown one leaves the line out).
- **The bell's number** (web SiteHeader badge): a coral badge on every bell with the unread count ("99+" past 99), read out as "Bildirimler, N okunmamış". One counter for the app (`feature/notifications/UnreadNotifications.kt`, `GET .../notifications/unread-count`), read at sign-in, on every page change and every 60 s while the app is in front, only for a verified account, cleared at sign-out; the page takes one off for a row read and sets 0 after Tümünü okundu işaretle.
- **Kurum side** (the Bildirimler tab) is still a placeholder: it comes with the Android kurum steps.
- **Kurum initials** (`initialsOf`): only words that start with a letter count, as the web ProviderLogo ("Demo · Çankaya ..." showed "D·", now "DÇ").
- **Checked on the emulator** with the demo veli account: list, day groups, Okunmamış, the pager, and opening a "Yeni duyuru" into its kurs alanı. Not tried: Tümünü okundu işaretle (it would mark everything read on the live account).

## Paging check (2026-12-23)

Every list the web pages is paged on Android too, with the same control, and every page now holds 10 lines, as the web on a phone (web `pageSize.ts`, `LIST_SIZE_PHONE`). Android asked for 20 before. One constant: `SearchApi.PAGE_SIZE` = 10; kurs alanı Duyurular / Etkinlikler use `MyCoursesApi.SPACE_SIZE` = 10.

| List | Web | Android |
|---|---|---|
| Ara (course search) | pager | pager |
| Kurum page courses | pager, 10 | pager, 10 |
| Kaydettiklerim | pager | pager |
| Başvurularım | pager | pager |
| Bildirimler | pager | pager |
| Mesajlar list | "Daha fazla" | "Daha fazla" |
| A conversation | older messages, 30 | older messages, 30 |
| Kurs alanı Duyurular / Etkinlikler | "Daha fazla" | "Daha fazla" |
| Kurslarım (courses, pending joins, upcoming events) | one read of 100 / 100 / 5, no pager | the same |

## Android 5a: Kurum paneli home (2026-12-23)

- **Store:** `PanelStore` (AppContainer) loads the kurum (`GET /accounts/{id}/provider`, 404 NO_PROVIDER means no kurum) and its membership when a kurum manager signs in; reset on sign-out. A failed membership call leaves it null (then nothing is hidden).
- **Plan gating** (`core/panel/PlanAccess`, as web planAccess.ts): Başlangıç (STARTER) hides Öğrenciler, Aidat, Malzeme and Ekip; Profesyonel and unknown show everything. Ayarlar is hidden from staff. Membership `planCode` and `purchaseHint` may be null.
- **Genel bakış** (`core/panel/Overview`, as web panel/overview.ts): Bekleyenler (new applications, tryouts, unread threads), Kurslar (drafts, not accepting), Kurum (unpinned locations, membership notices). Six sources load in parallel, each fails on its own; pull to refresh.
- **Look = web quiet panel:** `PanelGroupCard` with a round dot and a count in the group colour (Bekleyenler music, Kurslar education, Kurum crafts), text left and a soft button right (`SecondaryButton(fill = false)`); menu rows with the web icons and tones (`PanelTone`). Kurum card: logo, name, role, plan pill.
- **Pages:** the menu (Kurslar, Öğrenciler, Aidat, Malzeme, Başvurular, Mesajlar, İstatistikler, Üyelik; Kurum: Bilgiler, Konumlar, Ekip, Ayarlar) opens a "soon" page until 5b–5d (Kurslar and İstatistikler are built).
- **Kurum Bildirimler tab:** the user Bildirimler page reused (`NotificationsPage(userSide = false)`, no back chip); Profil on the kurum side has no bell (owner).
- **Tests:** PanelLogicTest (core: gating, overview lines), TabsTest (menu order, Başlangıç vs Profesyonel pages).

## Android 5b: Kurum paneli Kurslar (2026-12-23)

- **List** (`PanelCoursesScreen`, as web CoursesView, docs/tabs/panel-courses.md section 1): "Kurs ekle", the Başlangıç "3/10 kurs" (published courses against `PlanAccess.limit(m, "MAX_COURSES")`, as web `planLimit`), the status chips Tümü / Yayında / Taslak / Arşivde with counts (`GET /providers/{id}/courses/counts`), newest update first (the web has no sort control), 10 a page with numbered pages, pull to refresh and a quiet reload on resume. A failed counts call keeps the list.
- **Row:** name, status pill (Yayında green, Taslak and Arşivde grey, as web StatusText), "Kursbul tarafından durduruldu" (red) with the Kursbul note, taking applications open or closed (published only), "N yeni başvuru", "N katılım isteği", "Güncellendi: 2 gün önce".
- **Course page** (`PanelCourseScreen`, as web CourseShellView): status pill, type › branch · format, the one main action (Yayınla for a draft; Başvuruya kapat in red or Başvuruya aç for a published course), the ⋯ menu (Kopyala opens the copy; Taslağa al; Arşivle and Sil ask first), the API error codes in words (PROVIDER_INCOMPLETE, COURSE_ON_ADMIN_HOLD, STALE_VERSION, PLAN_LIMIT_REACHED with the Başlangıç number, …), the hold banner, and a note on archived courses.
- **Tabs:** Bilgiler, Program ve ücret, Başvurular, Üyeler, Yoklama, Aidat, Kurs alanı, Takvim; Başlangıç leaves out Üyeler, Yoklama and Aidat (`CourseTab.shownFor`, the same 8 Başlangıç features as web planFeatures.ts). Bilgiler and Program ve ücret show the saved values in the web form's sections. Every tab is built (2026-12-24); no tab says "coming" any more. An archived course opens every tab read only.
- **Üyeler** (`feature/panel/members/`, `core/.../api/CourseMembersApi.kt`, `core/.../panel/JoinCodeRules.kt`; web CourseMembersTab): Bekleyen katılımlar (accept as a new student or matched to a suggested, matchable one; reject with an optional reason), Bu kursun öğrencileri (first 100), Katılım kodu (create with an end date at most 179 days ahead, ending 23:59 Turkish time; copy; save the date; turn on/off; renew after asking).
- **Yoklama** (`feature/panel/attendance/`, `core/.../api/AttendanceApi.kt`, `core/.../panel/AttendanceRules.kt`; web CourseAttendanceTab + CourseAttendanceFormTab): the yoklamas, newest first, 10 a page, a student filter (then each row says Geldi/Gelmedi and the student's summary shows); "Yoklama al" opens the form in place: date, time, the course's lesson times as quick picks (today first, then the last six days), the roster of the day (a new day keeps the ticks and notes of students still on it), a tick and a note per student, Hepsini işaretle / Hiçbirini, the count; a row opens the same form to fix or delete it. 409 ATTENDANCE_ALREADY_EXISTS shows under the time; a stale version reloads. Not on Android: the date-range filter and the Excel file (web).
- **Aidat** (`feature/panel/dues/`, `core/.../api/DuesStaffApi.kt`, `core/.../panel/DuesRules.kt`; web CourseDuesTab + CourseDuesRecordTab): the period of the billing period (Önceki/Sonraki for months and years, a day for terms and lessons, none for one-time), the count and total, Kaydı olmayanlar ("Ödendi" with the pre-filled amount, paid-on day and note; or select several and record them together, skipped ones listed), Kayıtlı olanlar (a record opens to Düzelt or İptal et with a required reason; never deleted), and Ödeme hatırlatması for monthly courses (first and last day, save or turn off). A course that became free shows only old records. Not on Android: several periods at once and the Excel file (web).
- **Kurs alanı** (`feature/panel/space/CourseSpaceTab.kt`, `core/.../api/SpaceStaffApi.kt`, `core/.../panel/SpaceForms.kt`): Duyurular and Etkinlikler (the switch only when the plan has COURSE_SPACE_EVENTS), add, edit in place, delete after asking, read counts, Etkinlikler filter Tümü / Yaklaşan / Geçmiş on the title row, 10 a page with "Daha fazla göster".
- **Takvim** (`feature/panel/space/CourseCalendarTab.kt`, `core/.../panel/CourseCalendar.kt`; web CourseCalendarTab): a Monday-first month with Bugün and the month buttons, thin coloured bars per day (lesson education, dues crafts, announcement music, event sports; never dots), the chosen day's list. Etkinlikler follow the plan; the dues period shows only for a paid monthly course on a plan with Aidat and the reminder on.
- **Not yet:** Malzeme (6).
- **Tests:** PanelLogicTest (plan limits, counts), TabsTest (Başlangıç course tabs), core CourseCalendarTest, JoinCodeRulesTest, AttendanceRulesTest, DuesRulesTest.
- **Checked on the emulator** (kurum1, live data, nothing saved): Kurs alanı (the live announcement and event), Takvim (December 2026 with lessons, the 18 Dec announcement and the 25 Dec event), Üyeler, Yoklama (list and the form with the roster call), Aidat (December 2026, the reminder). Saving, accepting, recording and cancelling were not pressed on the live account.

### İstatistikler (2026-12-24)

As the web StatsView and the phone layout of the approved mock (kursbul-vue-ui `docs/mocks/istatistikler-mock.html`, docs/tabs/panel-stats.md).

- **Code:** `core/.../model/Stats.kt` (doc 22 answers), `core/.../api/StatsApi.kt` (`Stats`, separate from `Providers`), `core/.../panel/StatsCards.kt` (period, change, steps, slices, course rows, number formats; a port of the web `src/stats/cards.ts`), `app/.../feature/panel/stats/` (`PanelStatsViewModel`, `PanelStatsScreen`). No chart library: bars are Compose boxes, the donuts a Canvas.
- **Screen:** chips 7 gün / 30 gün / 90 gün / 1 yıl and "Tüm kurslar ▾" (drafts not offered) in one sideways row; four tiles in a 2×2 grid (Aramada görüldü, Sayfası açıldı with the percent change, Başvuru with the plain change, Kabul edildi); then the cards stacked: Görüntülenme ve başvuru (four steps with "↓ %X bir sonraki adıma geçti"), Haftalık başvurular (bars with their number, the last one music yellow; "Aylık" for 1 yıl), Kurslara göre (one block per course: views · applications · accepted, two thin bars, the rate), Başvuruların durumu (donut + legend + acceptance line), Kimler başvuruyor (ages and gender together, as the phone mock), Bölgenizde talep (branch bars, accessibility line).
- **Not enough data:** every card keeps its title and sub line and says "Yeterli veri yok" when there is nothing to draw; a single merged age group ("0+") counts as nothing; a hidden bucket says it in its own row with the 5-person note.
- **Parts load on their own** (`Part`: Loading, Ready, Failed with its own retry, Locked). Başlangıç: the funnel and demand parts are not asked for and their cards are left out; a 403 PLAN_FEATURE_NOT_INCLUDED shows "Bu bölüm planınızda yok…" in that card.
- **Tests:** StatsCardsTest (core).

### Course form: Kurs ekle and Düzenle (2026-12-23)

- **Rules** (`core/panel/CourseForm.kt`, a port of web `src/panel/courseForm.ts`): every field of the web form, the required answers (format, accessibility, health report, period, gender and so on), slot checks (start before end, no overlap on a day), money in hundredths, the discount preview and end date, the location modes each kurum type allows, what a type or branch change clears, `fromCourse` and `toRequest`. API field codes map back to their field; other codes show at the top.
- **Screen** (`CourseFormScreen`, as web CourseShellView's form): two tabs, Bilgiler (Kurs, Branş, Nerede yapılıyor, Kimler için, Erişilebilirlik ve sağlık, Eğitmenler) and Program ve ücret (Dönem, Haftalık program, Ücret, İndirim, Ekipman, Diğer ücretler). A tab with errors gets a red dot; after the first Kaydet the checks run again as you type. Dates and hours use the Material pickers (24-hour), each with Vazgeç. Leaving with changes asks first.
- **Saving:** a new course is POSTed as a draft and opens with "Kursunuz taslak olarak kaydedildi."; an edit PUTs the whole course with its `version` and goes back with "Kurs kaydedildi.". STALE_VERSION offers "Son hâlini yükle" and then "Değişikliklerimi geri getir", as on the web.
- **Checked on the emulator as kurum1:** the empty form, the type → branch list, Kaydet errors on both tabs, the pickers, the leave dialog, and Düzenle loading a live course (Salı and Perşembe 17:30–18:30). With the owner's OK one test draft was created through the form (Spor › Badminton, free, one lesson), edited (description) and then deleted; the live courses were not touched.
- **Fixed on the way:** `KursbulJson` leaves out fields at their default value, so the first save had no `gender` and the API refused it. `CourseRequest` now always sends its defaulted fields (`@EncodeDefault`), which also lets an edit clear sub-branches, disability types and fee names with empty lists.
- **Tests:** CourseFormTest (required answers, slots, money and discount, type change, request body, defaulted fields in the JSON).

## Push in front, logos square (2026-12-23)

- **A push while the app is open** shows no system notification; the bell number is read again at once (`AppContainer.pushInFront`). In the background Android still shows it (owner).
- **Kurum logos** fill their square (`ProviderLogo`, `ContentScale.Crop`): a wide or tall logo loses its edges, never shows empty sides. The API now cuts new logos to a centre square (API doc 25); the web preview does the same.
