# Android platform notes

The screens and words come from the web spec (`kursbul-vue-ui/docs/sides/` and `docs/tabs/`). This file lists **only where Android differs**. Add a row when a difference is decided; don't copy the web spec here.

| Area | Web | Android | Why |
|---|---|---|---|
| Navigation | header + left panel menu | bottom navigation bar per side; user 5 tabs, kurum 3 tabs (Keşfet, Kurum paneli, Profil); one back stack per tab; system back gesture | owner decision 2026-12-12 |
| Map | MapLibre with OpenFreeMap | MapLibre Android with OpenFreeMap (iOS uses MapKit) | same tiles and transit-stop reading as the web, no key |
| Sign in with Google | Google Identity Services | Credential Manager, web client ID as `serverClientId` | doc 13 "Calls for each client" |
| Sign in with Apple | JS flow (popup) | Apple web sign-in in a Custom Tab, Services ID `com.kursbul.web`, back through an API handoff and an App Link (architecture section 5) | owner decision 2026-12-12; Apple has no Android SDK |
| Membership (Üyelik) | shows the plan, says it is bought in the apps | buy, upgrade, restore with Google Play Billing | doc 27; API side still TODO |
| Refresh token | `sessionStorage` | encrypted with an Android Keystore key, stored in DataStore, excluded from backup | survives restarts, never leaves the phone |
| Signed-out app | public pages and a login page | the app opens on the user tabs; Keşfet works, the other tabs show a "sign in" prompt; auth screens are full-screen destinations above the tabs | mirrors the web |
| Email verify vs legal update | n/a | the verify-email screen comes before the legal update screen | the consent call is refused for an unverified email (doc 13 allow-list) |
| Sign-in buttons | official Google button, Apple JS button | text-only Google and Apple buttons (no logos bundled until the owner confirms the logo download) | brand assets not yet added |
| Language | `kursbul.lang` in localStorage | per-app language, system default (tr / en) | Android 13+ per-app language |
| Exports | file download | share sheet | |
| Confirmations | `ConfirmDialog` | Material 3 `AlertDialog` with our colours | |
| Pull to refresh | none | on every list | platform habit |
| Photo picking | file input | system Photo Picker, no storage permission | |
| Push notifications | none | later, with Firebase Cloud Messaging | API sending not built yet |
