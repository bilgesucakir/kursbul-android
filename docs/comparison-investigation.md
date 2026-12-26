# Comparison investigation: web and Android, user pages

Started 2026-12-26. Owner's rule: **the web is the guide.** Android takes the web's colours, buttons and section bars. If the web misses something that Android has, the web is fixed too.

**Scope:** the pages of a signed-in user and a guest. The provider (kurum) pages get their own round later.
**Left out on purpose:** how bold a text is, and small size differences. The phone has another resolution (owner, 2026-12-26).
**How it was checked:** by reading the code of both apps. Screens are checked in light and dark after the changes.

Status words: **done** = changed in code, **to do** = decided, not changed yet, **keep** = different on purpose.

## 1. Light and dark mode

| # | Where | Web | Android before | Status |
|---|---|---|---|---|
| L1 | Bildirimler, unread row | A grey row, easy to see | The "raised" colour, which is **white on white in light mode**: unread and read rows looked the same | done |
| L2 | Dialogs: Engeli kaldır, Kurumu engelle, Başvuruyu geri çek | The raised colour | The card colour, so in dark mode they did not stand out | done |
| L3 | Focus ring in dark mode | Light blue #5AA6FF | Dark action blue, hard to see | done; the ring around text fields came with KL3 in [comparison-investigation-kurum.md](comparison-investigation-kurum.md) |
| L4 | Day label in a conversation | Soft blue | Yellow tint | done |

The base palette (page, card, field, text, band and the five type colours) is the same in both apps, light and dark.

## 2. Shared parts

| # | Part | Web | Android before | Status |
|---|---|---|---|---|
| S1 | Status labels | Full colour with dark text, no dot | Pale tint with a coloured dot | done |
| S2 | Application status colours | Sent sky, in review blue, tryout yellow, accepted green, not accepted / removed coral, left orange, withdrawn grey | Only four colours | done |
| S3 | "Mesaj gönder" | Full sports green, dark text | Pale green, green text | done |
| S4 | Red buttons on a page | Soft red with red text (full coral only in dialogs) | Full coral everywhere | done |
| S5 | Section bar | Short thick bar | Thin round bar | done |
| S6 | Empty and not-found pages | From the left edge, main step is a filled blue button | Centred, pale button | done |
| S7 | Chosen row of a drop-down list | Soft blue | No colour | done |
| S8 | Yellow warning message | Has one | Missing, blue was used | done |
| S9 | Leave / withdraw dialogs in Kurslarım and Kurs alanı | Coral button and Vazgeç button | Two plain text buttons | done |
| S10 | Venue pin on small maps | Action blue | Turquoise #3FB1CE | done |

S1, S3, S5 and S6 are shared parts, so the provider pages move toward the web as well.

## 3. Pages

| # | Page | What differs from the web | Status |
|---|---|---|---|
| P1 | Engellenen kurumlar | Bar coral; each kurum its own grey block; "Engeli kaldır" is a soft blue button with words | done |
| P2 | Oturumlar | Bar coral; grey blocks; soft red buttons | done |
| P3 | Bildirimler | Tümü / Okunmamış under the band, chosen one blue; bell on the empty page | done |
| P4 | Mesajlar | Unread number coral; course name in a soft blue label | done |
| P5 | Conversation | Blocked note in a grey block with a soft blue button | done |
| P6 | Yeni mesaj | Title was shown twice | done |
| P7 | Profil | Round yellow initials; Görünüm bar orange; Çıkış yap and Hesabı sil soft red | done |
| P8 | Şifre ve e-posta | E-posta bar green | done |
| P9 | İlgi alanları | Limit note is a yellow warning | done |
| P10 | Kaydettiklerim | Heart on the empty page, filled blue button. "Geri al" belongs inside the message | done |
| P11 | Kurslarım | Card with a top bar in the type colour and a full-width blue "Kurs alanına git"; white "Davet kodu ile katıl"; sky info card; navy date blocks; pages of 10 | done |
| P12 | Kurs alanı | Tabs under the band, chosen one blue; green attendance meter; unpaid dues yellow, late dues coral; one dues card per student | done |
| P13 | Davet kodu | Large centred code field; info card with a yellow top and numbered circles; consents bar orange | done |
| P14 | Başvurularım | Left bar in the type colour, arrow, "Başvuru nasıl ilerler?" card | done |
| P15 | Başvuru detayı | Green "Gönderildi" card; blue bars, green for İşlemler; Geri çek / Kurstan ayrıl soft coral; decision in a soft red block | done |
| P16 | Kurs ara, rows | "Ücretsiz" is a green label, not green text; no small icons before the facts | done |
| P17 | Kurs ara, filter button | White circle with a navy icon when a filter is on (Android: blue) | done |
| P18 | Kurs ara, map list | Heading with a sky bar; each course its own grey block | done |
| P19 | Bana kurs bul | Blue bar at the question; the "who" and "format" answers are full-width rows with an arrow | done |
| P20 | Course page | Solid type label and blue branch label; round heart on the band; first card has price, Başvur and key facts in coloured circles; **fixed** section colours (Android gave each section the next colour, so a section's colour changed from course to course) | done |
| P21 | Kurum page | Type, place and course count as glass labels; courses inside a card with a coral bar; fixed section colours; contact rows with a blue icon circle | done |
| P22 | Başvuru formu | Solid type label and blue branch label | done |

Fixed section colours, from the web:

| Course page | Colour | Kurum page | Colour |
|---|---|---|---|
| Hakkında | green | Hakkında | green |
| Program, Ücret, Malzeme | coral | Kurslar | coral |
| Bilgiler | yellow | Kurum profili | yellow |
| Yer | orange | Konumlar | orange |
| Erişilebilirlik, Sağlık | sky | Çalışma saatleri | sky |

## 4. Field validation

The rules themselves are the same in both apps: name (starts with a letter, up to 100), email (up to 254), new password (10 to 128 with a letter and a digit), birth date and 18+, course age / grade / gender rules, guardian fields under 18, height 50 to 250, weight 10 to 300, davet kodu (8 characters), report reason (500), message (2000). These differ:

| # | Field | Web | Android | Fix | Status |
|---|---|---|---|---|---|
| V1 | Filter: hours a week | "1,5" is read as 1.5 | The comma is thrown away, so **"1,5" becomes 15** | Android: accept the comma | done |
| V2 | Filter: hours a week, price, sessions | Hours up to 168, price up to 1,000,000, sessions up to 100; a wrong number is put back | No upper limit for hours and price, so a too large number is sent to the server | Android: same limits | done |
| V3 | Filter: dates | A calendar | Typed by hand as YYYY-AA-GG on a number keyboard, with no message when it is wrong | Android: the calendar field the course form already has | done |
| V4 | Sign-up, social sign-up, apply, davet kodu, forgot password | A field stops at its limit while typing | Typing goes on, the error comes after sending | Android: stop at the limit | done |
| V5 | Report reason | A box of several lines | One line | Android: several lines | done |
| V6 | Forgot password: code | Said at the field | A message at the top | Android: at the field | done |
| V7 | Forgot password: new password | Only the length is checked; a password without a digit goes to the server | Letter and digit are checked first | **Web:** same check as sign-up | done |
| V8 | Profil: phone refused by the server | A message at the top | A message at the top | **Both:** at the phone field | done |
| V9 | Davet kodu: guardian phone refused by the server | A message at the top | A message at the top | **Both:** at the phone field | done |
| V10 | Apply: "gender required" from the server | A message at the top | At the gender field | **Web:** at the field | done |
| V11 | 18+ check | The computer's own date | The date in Istanbul, like the server | **Web:** Istanbul date | done |

## 5. Kept different on purpose

| What | Why |
|---|---|
| Yellow "Bana kurs bul" button | Owner's decision |
| Message page: header, bubbles, green send button | Owner's decision, 2026-12-20 |
| Google and Apple buttons with an outline | Google's brand rules |
| Prices as "₺900/ders" | Owner's decision, 2026-12-13; the web writes "900 TL / ders" |
| Kurs ara: no "Kurslar" card with the count and the sort above the results | The sort is in Filtreler on Android, so the results start higher |
| Status filters stay open in Başvurularım | The web folds them behind a button on phones; on Android they scroll sideways in one row |

## 6. Not compared yet

The page for changed legal texts, and the provider (kurum) pages.

## 7. How it was checked (2026-12-26)

- The web side: its code at the current main, and the live site (kursbul.app) opened in the browser for Kurs ara, a course page and a kurum page.
- The Android side, on the emulator: Kurs ara (list and map), a course, a kurum, Başvurularım and Bana kurs bul in dark; a course, a kurum, Başvurularım, Mesajlar, Profil and Filtreler in light.
- Found on the way: a kurum's social media links and the stops near its locations were missing on Android. Both added.
- The validation rows are covered by tests, not tried against the live server: V1, V2, V6, V8 on Android; V9, V10, V11 on the web. V3, V4, V5, V7, the web half of V8 and the Android half of V9 have no test of their own.
