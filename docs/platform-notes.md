# Android platform notes

The screens and words come from the web spec (`kursbul-vue-ui/docs/sides/` and `docs/tabs/`). This file lists **only where Android differs**. Add a row when a difference is decided; don't copy the web spec here.

| Area | Web | Android | Why |
|---|---|---|---|
| Navigation | header + left panel menu | bottom navigation bar per side; user 5 tabs (Ara, Kurslarım, Başvurularım, Mesajlar, Profil), kurum 4 tabs (Kurs ara, Kurum paneli, Bildirimler, Profil); one back stack per tab; system back gesture | owner decision 2026-12-13 (replaces 2026-12-12) |
| Map | MapLibre with OpenFreeMap | MapLibre Android with OpenFreeMap (iOS uses MapKit) | same tiles and transit-stop reading as the web, no key |
| Sign in with Google | Google Identity Services | Credential Manager, web client ID as `serverClientId` | doc 13 "Calls for each client" |
| Sign in with Apple | JS flow (popup) | Apple web sign-in in a Custom Tab, Services ID `com.kursbul.web`, back through an API handoff and an App Link (architecture section 5) | owner decision 2026-12-12; Apple has no Android SDK |
| Membership (Üyelik) | shows the plan, says it is bought in the apps | buy, upgrade, downgrade, restore with Google Play Billing; an App Store membership is only shown | doc 27 |
| Refresh token | `sessionStorage` | encrypted with an Android Keystore key, stored in DataStore, excluded from backup | survives restarts, never leaves the phone |
| Signed-out app | public pages and a login page | **changed 2026-12-13 (owner), code done 2026-12-13 (Android 3a):** the app opens on the sign-in screen, unchanged except for one link under the sign-up link, **"Kurslara göz at"** (EN "Browse courses", a search icon). It opens Ara (list, map, filters, search) as a full screen over sign-in with a "Kapat" button; **no bottom bar for guests** (the tabs come only after sign-in). Course pages and kurum pages (also the kurum link on a course page) are public and open normally | owner 2026-12-13, same on iOS; replaces "user tabs with sign-in prompts" |
| Email verify vs legal update | n/a | the verify-email screen comes before the legal update screen | the consent call is refused for an unverified email (doc 13 allow-list) |
| Sign-in buttons | official Google button, Apple JS button | **as on the web (owner, 2026-12-13):** Google first, then Apple; both full width, the same height and corners, white with a thin grey border (Google light theme: white, #747775 border, #1F1F1F text), the logo on the left and the text centred: "Google ile oturum açın" with the coloured "G" (`ic_google_g.xml`, from Google's official pack), then "Apple ile giriş yap" with the Apple logo | web look; iOS does the same |
| Language | `kursbul.lang` in localStorage | per-app language, system default; **Turkish is the main language, English the second** (owner 2026-12-13). The email language (`account.language`, doc 13/17) is a separate choice under Profil | Android 13+ per-app language |
| Exports | file download | share sheet for kurum exports (xlsx); **Verilerimi indir uses the system save dialog** (`CreateDocument`): the person picks the place, the JSON is written only there | personal data should not go through another app by default |
| Settings switches | tick boxes (Bildirimler) | Material switches, one rounded row each, the whole row toggles | platform habit for settings |
| Confirmations | `ConfirmDialog` | Material 3 `AlertDialog` with our colours; the action button full width with **Vazgeç as a full-width soft button right under it** (`DialogButtons`, owner 2026-12-20) | the two buttons line up; a text link at the side looked misplaced |
| Pull to refresh | none | on every list | platform habit |
| Guest actions | a signed-out person is sent to sign-in | a dialog with **Giriş yap** and **Vazgeç**: "Bu kursu kaydetmek için giriş yapmanız gerekiyor." (heart and Kaydet), "Bu kursa başvurmak için giriş yapmanız gerekiyor." (Başvur), "Mesaj göndermek için giriş yapmanız gerekiyor." (Mesaj gönder). Giriş yap closes Ara and goes back to sign-in. **Şikayet et is not shown** to guests | owner 2026-12-13, same on iOS |
| Course card price | "₺600,00 · Ders başına" | whole amounts without kuruş, the period after a slash: "₺600/ders", "₺1.800/ay", "₺3.600/dönem", "₺15.000/yıl" (EN /lesson, /month, /term, /year); one-time stays "₺500 · tek sefer" | owner 2026-12-13, same on iOS |
| Lesson times | "17:30 – 19:00" | the API sends `HH:mm:ss`; show `HH:mm` | |
| Photo picking | file input | system Photo Picker, no storage permission; for the logo, course photos and venue photos only (no kurum cover photo, removed 2026-12-13) | |
| Push notifications | none (web push not offered, owner 2026-12-23) | Firebase Cloud Messaging with installation IDs (architecture.md "Push") | |
