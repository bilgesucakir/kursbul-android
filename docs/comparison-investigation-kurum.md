# Comparison investigation: web and Android, kurum pages

Started 2026-12-26. Owner's rule: **the web is the guide.** Android takes the web's colours, buttons and sections. If the web misses something that Android has, the web is fixed too.

**Scope:** everything a kurum sees: the panel (every `/panel` page), and the kurum side of Mesajlar, Bildirimler and Profil. The user pages are in [comparison-investigation.md](comparison-investigation.md).
**Left out on purpose:** how bold a text is, font sizes, spacing and line wrapping.
**How it was checked:** by reading the code of both apps; no screen was opened for the comparison itself. The rows KL3, KS1, KS3, KP6, KP10, KP11, KP25, KP30, KP31, KP33, KP36, KP40, KP44, KP49, KP60, KP61, KV1, KV2, KM1, KM2 and KM12 were checked a second time in the code.

**State 2026-12-26:** 128 of the 129 rows are changed in code, on Android and on the web, and all automatic tests pass. KM13 stays as it is. The columns "Web" and "Android" say how it was **before**. The kurum pages were then **opened on the emulator** with the demo kurum account, without saving anything: the main pages in dark and light, the forms, Ayarlar and Geciken iadeler in dark only. Not seen on a screen: the dialogs, the error messages, and what happens after a save, send or delete.

Status words: **to do** = found, not changed yet, **done** = changed in code, **keep** = different on purpose.

**Weight** says how much a row matters:
- **A** = wrong data, a wrong record, or something that cannot be done
- **B** = colours, buttons, sections
- **C** = the rest

**Where the code is.** The last column gives file:line, web first, then Android.
- Web files are under `kursbul-vue-ui-fix/src`. Course tabs are in `views/panel/course/`, their parts in `components/panel/course/`.
- Android files are under `app/src/main/kotlin/com/kursbul/app/feature/panel/`. `FormComponents.kt` is in `ui/components/`. `core` is the core module.

## 0. The rows to look at first

| # | What | Where it is described |
|---|---|---|
| 1 | Yearly aidat can be saved on the wrong 12 months | KP30 |
| 2 | Malzeme item says "nobody has it" when the list failed to load | KP60 |
| 3 | Malzeme forms have an answer already chosen, so a wrong reason can be saved | KV1 |
| 4 | A kurum cannot write to an applicant from Android | KM1 |
| 5 | Course form hides two fields for most courses, and still sends their old values | KP10 |
| 6 | "İndirimli fiyat bu öğrenciye kalsın" is missing when a join request is accepted | KM2 |
| 7 | A join request and its suggested student show too little to decide safely | KP20 |
| 8 | Android sends the kurum to the web for Konumlar, though Android has the page | KP11 |
| 9 | The applicant's health answers carry the text written for the applicant | KP40 |
| 10 | Red, green and yellow buttons and messages do not follow the web | KS1 to KS4, KL1 |

## 1. Light and dark mode

| ID | Where | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KL1 | Yellow warning message in the panel | Yellow, `rgb(255 221 0 / .22)` | `MessageBox` with WARNING uses the brownish warning tint; only `WarningBox` is yellow | Android: use the yellow in the quiet panel | B | done | styles/main.css:485 · FormComponents.kt:321 (right one: 306) |
| KL2 | "+%18" on the İstatistikler tiles, **light mode** | Bright green #2EE88F on a white card: hard to read | The same | **Both**: #12764A in light, #2EE88F in dark | B | done | views/panel/StatsView.vue:367 · stats/PanelStatsScreen.kt:240 |
| KL3 | Ring around the text field in use, dark mode | #5AA6FF | #0067E6, hard to see. The colour `focus` exists but no field uses it. The user file marks this (L3) as done, but the shared field still has the old colour | Android: `colors.focus` in the shared field and in the message box | B | done | styles/tokens.css:404 · FormComponents.kt:142, ../messages/ConversationScreen.kt:494, ui/theme/Color.kt:78 |
| KL4 | Dialogs, dark mode | Raised colour #162640 | Card colour #0F1C30, so the dialog does not stand out from the page | Android: `colors.raised` in every panel dialog | B | done | components/ui/ConfirmDialog.vue:87 · applications/PanelApplicationScreen.kt:206, attendance/CourseAttendanceTab.kt:269, courses/CourseFormFields.kt:221, courses/CourseFormScreen.kt:115, courses/PanelCourseScreen.kt:190, dues/CourseDuesTab.kt:326,355, equipment/EquipmentItemScreen.kt:276,327, info/ProviderInfoScreen.kt:112, locations/LocationsScreen.kt:105,119, members/CourseMembersTab.kt:88,104, settings/ProviderSettingsScreen.kt:187, space/CourseSpaceTab.kt:149, students/StudentScreen.kt:137,269, team/TeamScreen.kt:175 |
| KL5 | Open list of the small filters | Raised colour, the chosen row soft blue | Default colour, the chosen row not marked | Android: same as the form drop-down, which is right | B | done | styles/main.css:138 · applications/PanelApplicationsScreen.kt:167, stats/PanelStatsScreen.kt:191 |
| KL6 | Red error message | Coral tint `rgb(255 90 90 / .14)` | A slightly different red tint | Android: take the web tint | C | done | styles/main.css:486 · FormComponents.kt:323 |
| KL7 | Tabs and filters that are not chosen | Muted text | Full text colour | Android: muted | C | done | components/panel/FilterBar.vue:37 · courses/PanelCoursesScreen.kt:105, courses/PanelCourseScreen.kt:273, courses/CourseFormScreen.kt:145 |
| KL8 | Error line under some fields | Some lines are #D92D3A / #FF5A5A, others #B3202C / #FF8C8C | Always #B3202C / #FF8C8C | **Web**: one error colour | C | done | views/panel/course/CourseInfoTab.vue:259, CourseScheduleTab.vue:193, components/panel/course/BranchPicker.vue:116, PendingJoinsSection.vue:247 · FormComponents.kt |

The base palette (page, card, field, text, and the five type colours) is the same in both apps, light and dark. No other hard-coded colours were found in the Android panel.

## 2. Shared parts

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KS1 | Delete and remove buttons on a page | Soft red with red text and an x-circle icon. Full coral only in dialogs | Full coral on the page | Android: `soft = true` (the button has it already) and the icon | B | done | styles/main.css:217,219 · applications/PanelApplicationScreen.kt:102,103,127, courses/PanelCourseScreen.kt:256, equipment/EquipmentItemScreen.kt:90, students/StudentScreen.kt:107, settings/ProviderSettingsScreen.kt:163 |
| KS2 | Smaller delete buttons | Soft red filled button, mostly with an icon | Only coral text | Android: soft red button | B | done | CourseSpaceTab.vue:327,389, CourseAttendanceFormTab.vue:384, components/panel/student/StudentEnrolments.vue:245, ImageUpload.vue:46 · space/CourseSpaceTab.kt:198, attendance/CourseAttendanceTab.kt:262, dues/CourseDuesTab.kt:410, students/StudentScreen.kt:227, info/ProviderInfoScreen.kt:325 |
| KS3 | Green "yes" buttons: Yayınla, Kabul et | Full green, dark text, tick icon | Blue. Yayınla has no icon | Android: green with a tick | B | done | views/panel/CourseShellView.vue:228,509, ApplicationView.vue:248 · courses/PanelCourseScreen.kt:254, applications/PanelApplicationScreen.kt:95 |
| KS4 | Button and field corners in the panel | 12 px | 24 dp everywhere, though design-3.0.md asks for the 12 dp `quiet` shape in the panel | Android: `KursbulShapes.quiet` in the quiet panel | B | done | styles/tokens.css:492 · FormComponents.kt:116,189,228,252,285,400, courses/CourseFormFields.kt:153, ui/components/D3Components.kt:442 |
| KS5 | Section heading | A small round coloured dot | Most pages have the dot; some have the thick bar of the user pages | Android: `PanelGroupCard` everywhere in the panel | B | done | styles/main.css:539 · applications/PanelApplicationScreen.kt:89, dues/CourseDuesTab.kt:99,121,184,242,274, members/CourseMembersTab.kt:144,164,234, ../applications/ApplicationDetailScreen.kt:195-227 |
| KS6 | Error after an action | A sentence for each API reason (course is full, student is linked to another account, and so on) | One general sentence for most reasons in Üyeler, Başvuru, Yoklama, Kurs alanı and Aidat. Öğrenciler, Malzeme and Ekip are fine | Android: add the texts | A | done | PendingJoinsSection.vue:85, JoinCodeSection.vue:74 · members/CourseMembersViewModel.kt:158, applications/PanelApplicationViewModel.kt:159,181, attendance/CourseAttendanceViewModel.kt:199, space/CourseSpaceViewModel.kt:209, dues/CourseDuesViewModel.kt:255 |
| KS7 | Page could not load | Says why (no connection, no permission ...) | Only a title, the reason is left empty | Android: pass the reason | C | done | components/ui/ErrorState.vue · courses/PanelCoursesScreen.kt:76, courses/PanelCourseScreen.kt:147, applications/PanelApplicationsScreen.kt:108, applications/PanelApplicationScreen.kt:63, messages/PanelMessagesScreen.kt:64, members/CourseMembersTab.kt:77, attendance/CourseAttendanceTab.kt:107, dues/CourseDuesTab.kt:117, duespage/DuesPageScreen.kt:175,228, students/StudentsScreen.kt:76, students/StudentScreen.kt:80, equipment/EquipmentScreen.kt:200, info/ProviderInfoScreen.kt:90, locations/LocationsScreen.kt:96, stats/PanelStatsScreen.kt:92, team/TeamScreen.kt:59, membership/MembershipScreen.kt:97 |
| KS8 | "Bu işlem geri alınamaz" in a delete question | Added to every question that cannot be undone | Missing in most: course, application, yoklama, invite code, student, malzeme, konum. Kurs alanı and Kurumu sil have it | Android: add the line | C | done | components/ui/ConfirmDialog.vue:68 · courses/PanelCourseScreen.kt:198, applications/PanelApplicationScreen.kt:208, students/StudentScreen.kt:125, strings.xml:2071,2434 |
| KS9 | Green and blue messages | Close after 5 seconds and have an × | Stay, no × | Android: same behaviour | C | done | components/ui/PageMessage.vue:13-70 · FormComponents.kt:314-337 |
| KS10 | Status label with a dot inside a tinted label | Still there in the panel | No dot | **Web**: remove the dot ("never a tint and a dot") | B | done | components/ui/StatusText.vue:48, CourseAttendanceTab.vue:249, StudentEnrolments.vue:183, StudentAttendance.vue:154, EquipmentView.vue:130, EquipmentOverdueView.vue:97, ImportPreview.vue:54 |

## 3. Pages

### Genel bakış and the panel menu

| ID | Page | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP1 | Genel bakış, one draft or one closed course | "Tamamla" / "Aç" opens that course | Opens the Kurslar list | Android: open the course | C | done | panel/overview.ts:55,60 · PanelScreen.kt:262 |
| KP2 | Genel bakış, seçmeler line | Opens Başvurular already filtered | Opens Başvurular without a filter | Android: pass the filter | C | done | panel/overview.ts:31 · PanelScreen.kt:260 |
| KP3 | Menu, Başvurular | Coral number of new applications | No number | Android: add it | B | done | layouts/PanelLayout.vue:52,266 · PanelParts.kt:82 |

### Kurslar and the course page

| ID | Page | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP4 | Kurslar, a row | "Spor › Voleybol · Grup" line, "İndirimli" label; "N yeni" and "N katılım isteği" are links | The line and the label are missing; the two counts are plain text | Android: add them, open Başvurular / Üyeler | C | done | views/panel/CoursesView.vue:155,162,167 · courses/PanelCoursesScreen.kt:145-158 |
| KP5 | Course page, Başvuruya kapat / aç | Coral with x-circle / apply icon | No icons | Android: add the icons | B | done | CourseShellView.vue:233 · courses/PanelCourseScreen.kt:256,258 |
| KP6 | Course page, stopped by Kursbul | Yellow box with Kursbul's note | Red box, **the note is not shown** | Android: yellow, show the note | A | done | CourseShellView.vue:540-543 · courses/PanelCourseScreen.kt:154 |
| KP7 | Course page, tabs and title | "Başvurular 3", "Üyeler 2"; "İndirimli" label by the title | No numbers, no label | Android: add | C | done | CourseShellView.vue:208,209,501 · courses/PanelCourseScreen.kt:265-281 |
| KP8 | Course page, changed by someone else | Message with "Son hâlini yükle" | Only the message | Android: add the button | C | done | CourseShellView.vue:401,538 · courses/PanelCourseViewModel.kt:149 |
| KP9 | Course read view | Everything the kurum filled in | Raw dates (2026-12-26), discount percent cut to a whole number, sub-branch always in Turkish. Missing: venue name, para, adaptations, companion, health warnings, other disability text, how equipment is given | Android: show all, format dates and percent | C | done | CourseInfoTab.vue, CourseScheduleTab.vue · courses/PanelCourseScreen.kt:301,318,342,360,362 |

### Course form (Bilgiler, Program ve ücret)

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP10 | "Uyarlamalar" text and "Refakatçi derslere katılabilir" | Always shown | Shown only when the approach is not Standart. For a standard course they cannot be read, filled or cleared, and an old value is still sent | Android: always show | A | done | CourseInfoTab.vue:217-222 · courses/CourseFormScreen.kt:421-428 |
| KP11 | No saved location yet | A link to Konumlar | "Konumları web panelinden ekleyebilirsiniz", which is no longer true | Android: link to its own Konumlar page | A | done | CourseInfoTab.vue:109-112 · courses/CourseFormScreen.kt:311, strings.xml:1449 |
| KP12 | Ücreti kaldır | Coral with x-circle | Blue text, no icon | Android: coral, icon | B | done | CourseScheduleTab.vue:163 · courses/CourseFormScreen.kt:675 |
| KP13 | Discount ended | Yellow warning box | Small red text | Android: yellow box | B | done | DiscountSection.vue:63 · courses/CourseFormScreen.kt:604-609 |
| KP14 | Price preview | Old price struck through, new price and unit | One blue sentence, no unit | Android: as the web | C | done | DiscountSection.vue:64-71 · courses/CourseFormScreen.kt:612-615 |
| KP15 | Section dots | Turn: sky, green, orange, yellow, coral | Another order | Android: same order | B | done | styles/main.css:539-543 · courses/CourseFormScreen.kt:182-220,457-489 |
| KP16 | Order and choices | Ücretsiz first; health report under "Kimler için"; "Yüz yüze / Online" as two chips; branches grouped by category; a new lesson row takes the next day | Ücretli first; health report under accessibility; a drop-down; one alphabetical list; a new row takes the same day | Android: as the web | C | done | CourseScheduleTab.vue:81, CourseInfoTab.vue:91,180, BranchPicker.vue:73, ScheduleEditor.vue:15 · courses/CourseFormScreen.kt:257,299,438,522,540 |
| KP17 | Location without a name | "Adsız konum · ilçe" | No name, address instead | Android: as the web | C | done | CourseInfoTab.vue:109 · courses/CourseFormScreen.kt:316 |
| KP18 | Unsaved changes bar | Yellowish bar with Vazgeç and Kaydet | Only Kaydet at the end of the form | Android: add the bar | B | done | CourseShellView.vue:566-572,629 · courses/CourseFormScreen.kt:106 |

### Üyeler tab

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP20 | Join request | Gender, grade, age, guardian's relationship and phone, the date. A suggested student shows the birth date, why it matches, and a link | Name and little else; the suggested student is only a name. Easy to join to the wrong student | Android: show the same facts | A | done | PendingJoinsSection.vue:133-171,189 · members/CourseMembersTab.kt:253-286 |
| KP21 | Reddet | Soft button, coral text, icon | Coral text, no icon | Android: add | B | done | PendingJoinsSection.vue:208 · members/CourseMembersTab.kt:265 |
| KP22 | Section colours and order | Öğrenciler green, Davet kodu blue, Katılım istekleri yellow, in this order | Requests orange and first, the others blue | Android: web colours. The order can stay | B | done | CourseMembersTab.vue · members/CourseMembersTab.kt:144,164,234 |
| KP23 | Students list | Names open the student, "see all" link | Plain text | Android: make them links | C | done | CourseStudentsSection.vue:44-51 · members/CourseMembersTab.kt:148-155 |
| KP24 | Copy the code | Says it is copied | Says nothing; two buttons have no icon | Android: add | C | done | JoinCodeSection.vue:121 · members/CourseMembersTab.kt:181-205 |

### Yoklama tab

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP25 | Time of a new yoklama | Now | The latest lesson time, which can be an earlier day, so a yoklama can be saved for the wrong day | Android: as the web, or show the day clearly | A | done | CourseAttendanceFormTab.vue:161-163 · attendance/CourseAttendanceViewModel.kt:106-109 |
| KP26 | "Gelmedi" label and the counts | Red label; green and red counts; three tinted tiles (blue, green, red) in the student summary; green bar on present rows | Grey label, grey counts, one plain line, no bar | Android: add the colours | B | done | CourseAttendanceTab.vue:241-252, AttendanceRoster.vue:43 · attendance/CourseAttendanceTab.kt:98-104,148,151,221,241 |
| KP27 | Row and form details | "Son düzenleyen", "silinmiş hesap", link to the yoklama that already has this time, button to Üyeler when there are no students | Missing | Android: add | C | done | CourseAttendanceTab.vue:255, CourseAttendanceFormTab.vue:336,362 · attendance/CourseAttendanceTab.kt:152 |
| KP28 | Icons, changed by someone else | Double tick on Yoklama al, icons on Hepsini işaretle / Hiçbirini; yellow message | Plus, no icons; red message | Android: as the web | B | done | CourseAttendanceTab.vue · attendance/CourseAttendanceTab.kt:207 |

### Aidat tab of a course

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP30 | **Yearly course** | Each student has their own 12 months; the record goes to the student's own period, one by one and in bulk | The page's period is sent for everybody. The app does not even read the student's own period | Android: read `periodStart` and send it for each student; show it in the row | A | done | CourseDuesTab.vue:151-158,173,240-254,379 · dues/CourseDuesViewModel.kt:166,184, core/api/DuesStaffApi.kt:39-48 |
| KP31 | Error in the Ödendi, Düzelt and İptal windows | Shown inside the form | Shown on the page **behind** the open window, so it looks as if nothing happened | Android: show it in the window | A | done | CourseDuesTab.vue · dues/CourseDuesViewModel.kt:254-267 |
| KP32 | A wrong day for the period | Says why | Ignored without a word | Android: say why | A | done | DuesPeriodPicker.vue:47,57 · dues/CourseDuesViewModel.kt:128 |
| KP33 | Row says "Ücret yok" | Shows the course price | "Ücret yok" when the student has no personal price, though Ödendi fills in the course price | Android: show the course price | A | done | CourseDuesTab.vue:373-377 · dues/CourseDuesTab.kt:200 |
| KP34 | Labels in the rows | "Kayıt yok" yellow, "Ödendi" green, "Pasif", "(kişisel ücret)", the note | Missing | Android: add | B | done | CourseDuesTab.vue:342,350,373-377 · dues/CourseDuesTab.kt:212-219,252-260 |
| KP35 | Section colours, skipped students | Missing list coral; skipped box yellow | Missing list orange; skipped box a white card with a coral bar | Android: as the web | B | done | CourseDuesTab.vue:321 · dues/CourseDuesTab.kt:99,121 |
| KP36 | Free course | Blue box, line about old records, link to Program ve ücret | Plain card, and also "Bu kursun ücreti tek seferliktir", which is wrong for a free course | Android: as the web | A | done | CourseDuesTab.vue:292-297 · dues/CourseDuesTab.kt:176, core DuesRules.kt:25-30 |
| KP37 | Record details | Course, status, times of record, change and cancel, link to the student | Missing | Android: add | C | done | CourseDuesRecordTab.vue:189-222 · dues/CourseDuesTab.kt:374-389 |
| KP38 | Reminder | A switch, first days 1 to 5, above the lists | No switch, first days 1 to 10, at the bottom | Android: switch and 1 to 5 | C | done | DuesReminder.vue:20,100 · dues/CourseDuesViewModel.kt:63, dues/CourseDuesTab.kt:270-297 |
| KP39 | Ödendi button | Tick icon | No icon | Android: add | B | done | CourseDuesTab.vue:382 · dues/CourseDuesTab.kt:220 |

### Başvurular

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP40 | Health answers | Soft blue block with "Bu bilgi dışa aktarılmaz ve başka bir yerde gösterilmez."; who agreed is named from the kurum's side | Texts written for the applicant: "Bu bilgileri yalnızca başvurduğunuz kurum görür. Onayınızı geri çekerseniz silinir." | Android: kurum texts and the blue block | A | done | components/applications/ApplicationAnswers.vue:63 · ../applications/ApplicationDetailScreen.kt:215-216, strings.xml:814-822,837 |
| KP41 | İşlemler | Sky dot; Kabul etme, Kurstan çıkar and send buttons soft red with icons | Coral bar; full coral | Android: as the web (with KS1, KS5) | B | done | ApplicationView.vue:251,293,306,339 · applications/PanelApplicationScreen.kt:89,102,103,127 |
| KP42 | Links and formats | Course name is a link; phones are formatted; not-found page has "Başvurulara dön" | None of these | Android: add | C | done | ApplicationView.vue:223 · applications/PanelApplicationScreen.kt:64,70, ../applications/ApplicationDetailScreen.kt:264,277 |

### Kurs alanı and Takvim

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP43 | Rows | Tint with a left bar: duyuru yellow, etkinlik green. "Sabitlendi" a blue label | Plain cards; grey text | Android: add the colours | B | done | CourseSpaceTab.vue:305,318,368 · space/CourseSpaceTab.kt:208 |
| KP44 | Event link | Can be opened | Blue text that does nothing | Android: open it | A | done | CourseSpaceTab.vue:383-385 · space/CourseSpaceTab.kt:226 |
| KP45 | Forms and notes | Yayınla / Ekle; characters left; hint for the link; archived and plan notes; the delete question names the item | Kaydet; no hints; no notes; item not named | Android: add | C | done | CourseSpaceTab.vue:286,404, components/panel/space/EventForm.vue:69 · space/CourseSpaceTab.kt:150 |

Takvim: no differences found, apart from week and month (section 6).

### Aidat (menu)

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP46 | Course under "Ücretli kurslarım" | Opens its Aidat tab | Opens the course on Bilgiler | Android: open Aidat | C | done | views/panel/DuesView.vue:382 · duespage/DuesPageScreen.kt:155, ui/navigation/KursbulAppShell.kt:189 |
| KP47 | Student and course names in the lists | Links | Not tappable | Android: links | C | done | DuesView.vue:324,359 · duespage/DuesPageScreen.kt:190-212,235 |
| KP48 | Totals, Göster, section colours | Blue and green tiles; Göster full blue with a filter icon; Ödeme durumu coral, Kayıtlar blue, Ücretli kurslarım green | Plain last line; soft blue, no icon; green, coral, yellow | Android: as the web | B | done | DuesView.vue:268,279-288 · duespage/DuesPageScreen.kt:162,218,224,232,259 |
| KP49 | Archived courses in the course filter | Stay in the list | Left out, so their old records cannot be picked | Android: keep them | A | done | DuesView.vue:77 · duespage/DuesPageScreen.kt:95 |

### Öğrenciler

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP50 | List | "Uygulamada: Evet / Hayır", box for waiting join requests, green "Aktif", buttons on the empty page, one chip per filter | Missing (only "Temizle") | Android: add | C | done | views/panel/StudentsView.vue:193,229-244,273 · students/StudentsScreen.kt:73-79,117-147 |
| KP51 | Student page, a course | Course price beside a personal price, first aidat period, course name is a link, "Kişisel ücreti kaldır" | Missing | Android: add | C | done | StudentEnrolments.vue:182-226 · students/StudentScreen.kt:197-213 |
| KP52 | Yoklama, Aidat and Malzeme history | A row opens that yoklama or record; three tinted counts; malzeme status labels | A row opens only the tab; plain line; plain or red text | Android: as the web | B | done | StudentAttendance.vue:116,143, StudentDues.vue:50, StudentEquipment.vue:103,122 · students/StudentHistoryCards.kt:104,106,131,158-182 |
| KP53 | Section dots | Form and Kurslar blue, Yoklama green, Sil coral | Form green / coral / yellow, Kurslar green, Yoklama blue, Sil orange | Android: as the web | B | done | StudentView.vue · students/StudentScreen.kt:105, students/StudentParts.kt:113,145,171 |
| KP54 | Under 18, own phone and e-mail | One line of text | Disabled fields | Android: the line | C | done | StudentFormFields.vue:84-95 · students/StudentParts.kt:171-187 |
| KP55 | Words | "ekle" was decided | "yazılı değil", "Yazılabilecek kurs yok" are still there | Android: use kayıtlı / ekle | C | done | i18n/tr.ts · strings.xml `pstu_enrol_none`, `pstu_no_course_to_add` |

### Malzeme

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP60 | **Item page, who has it** | If this list fails, an error with "Tekrar dene" | The failure is hidden and the page says nobody has the item: **wrong** | Android: show the error. Also say when there are more than 100 | A | done | views/panel/equipment/EquipmentItemView.vue:153,279,311 · equipment/EquipmentItemViewModel.kt:120, equipment/EquipmentItemScreen.kt:200 |
| KP61 | Student search in Ver | Works with an empty box, shows courses | A failed search looks like "no such student"; empty box shows nothing | Android: show the error, list students | A | done | GiveStudents.vue:36,73 · equipment/EquipmentItemViewModel.kt:230-238 |
| KP62 | List rows | Buttons Ver, Geri al, Adet artır; numbers in colour (out orange, storage green or red) | One grey line, no buttons | Android: add | B | done | EquipmentView.vue:169-184 · equipment/EquipmentScreen.kt:255-269 |
| KP63 | Item page numbers and labels | Stock blue, out orange, storage green; "Gecikti" a red label; student is a link | No colours; red text; no link | Android: add | B | done | EquipmentItemView.vue:296-302,365-371 · equipment/EquipmentItemScreen.kt:131-138,203-209 |
| KP64 | Section colours | Edit, open and history blue, Sil coral | Green, coral, blue, yellow, blue; Sil orange | Android: as the web | B | done | EquipmentItemView.vue:377-381 · equipment/EquipmentItemScreen.kt |
| KP65 | Sil | Hidden when the item was ever given out | Offered when none are out now, then refused | Android: same rule | C | done | EquipmentItemView.vue:205 · equipment/EquipmentItemScreen.kt:86-91 |
| KP66 | Sums while typing | New total, how many are out, how many will be left | Missing | Android: add | C | done | EquipmentAdjustView.vue:55,113, EquipmentGiveView.vue:204 · equipment/EquipmentItemScreen.kt |
| KP67 | New item with a name that exists | Box with the total and an "Adet artır" button | Only a sentence | Android: add the button | C | done | EquipmentNewView.vue:98-101 · strings.xml `peq_err_exists` |
| KP68 | Excel import | Names per group before the last step, line number for each error, yellow "stok değişti" | Only counts; no line number for some errors; blue message | Android: add | C | done | ImportPreview.vue:50-91 · excel/EquipmentImportScreen.kt:91,101-121 |

Excel export: no differences found, except two date fields in place of one (KV4).

### Kurum bilgileri, Konumlar

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP70 | "Engelli bireylerle çalışıyor musunuz?" | Can go back to "Seçin" | Once answered, it cannot be emptied | Android: add the empty choice | A | done | views/panel/ProviderInfoView.vue:289-293 · info/ProviderInfoScreen.kt:453-458 |
| KP71 | Section dots | Görseller coral, İletişim blue, Kilit kişiler orange, Engelli green, E-posta coral | Other colours | Android: as the web | B | done | ProviderInfoView.vue:357-361 · info/ProviderInfoScreen.kt:381,451,505 |
| KP72 | Removing a person, area or stop | Coral words | Grey icon only | Android: coral with words | B | done | ProviderInfoView.vue:276, ServiceAreasSection.vue:89 · info/ProviderInfoScreen.kt:396,539, locations/LocationsScreen.kt |
| KP73 | Contact note, working hours | Blue box; a preview line of the hours | Grey text; no preview | Android: add | C | done | ProviderInfoView.vue:241, WorkingHoursPicker.vue:122 · info/ProviderInfoScreen.kt:340 |
| KP74 | Service areas do not load | "Tekrar dene" | Error with no retry | Android: add | C | done | ServiceAreasSection.vue:80-83 · info/ProviderInfoScreen.kt:202 |
| KP75 | Konum: tick "exact address" without a pin | Greyed out | Looks active, does nothing | Android: grey it out | C | done | LocationForm.vue · locations/LocationsScreen.kt:271-276 |
| KP76 | Konum: Vazgeç after changes | Not checked | Closes without asking, while the back arrow asks | Android: ask in both | C | done | LocationForm.vue · locations/LocationsScreen.kt:75-83,332 |
| KP77 | Konum: district list does not load | Handles the error | No message | Android: say so | C | done | components/panel/AreaSelect.vue:46 · locations/LocationsViewModel.kt:133-139 |
| KP78 | Konum: buttons and transit | Pin icons on "Haritada bul" and "Durak öner"; wheelchair line and vehicle icon at a stop; "Durak önerileri için önce konumu bir pinle kaydedin." | Missing | Android: add | B | done | LocationForm.vue:150,173,243, TransitStopsEditor.vue:46,130,136 · locations/LocationsScreen.kt:205,261,302 |

### Ekip, Ayarlar, Üyelik, new kurum

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP80 | Ekip, limit reached | Yellow message; Davet et stays, greyed out | Blue message; the button is gone | Android: yellow | B | done | views/panel/TeamView.vue:188,201 · team/TeamScreen.kt:69-70 |
| KP81 | Ekip, role labels and headings | Each role has its own soft colour; headings have dots (blue, orange) | Yönetici green, others grey; no dots | Android: as the web | B | done | TeamView.vue:231,253,288-289 · team/TeamScreen.kt:71,82,93,100 |
| KP82 | Ayarlar, "Kurumu sil" section | Coral dot, soft red button | **Green** dot, full coral button | Android: coral dot, soft button | B | done | views/panel/SettingsView.vue:135,162 · settings/ProviderSettingsScreen.kt:158,163 |
| KP83 | Ayarlar, the last question | Repeats what will be deleted | Asks only for the password or code | Android: add the list | C | done | SettingsView.vue:64,143 · settings/ProviderSettingsScreen.kt:191-195 |
| KP84 | Üyelik, comparison table | "Var" a green label, "Yok" a grey label; plan names are labels (sky, blue); own column soft blue | Plain text; own plan's head is full blue | Android: add the labels | B | done | views/panel/MembershipView.vue:185,194-199 · membership/MembershipScreen.kt:242-268 |
| KP85 | New kurum | Tick icon on the two main buttons | No icon | Android: add | B | done | views/panel/ProviderNewView.vue:125,137 · create/CreateProviderForm.kt:81,97 |

### Mesajlar and Bildirimler of the kurum

| ID | Part | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KP86 | Open conversation | Quiet look: plain head, bubbles without a colour bar, **blue** send button | The user's look: navy head, coloured bar on the other side's messages, green send button | Android: quiet look when the kurum is reading | B | done | components/chat/MessageThread.vue:201-213, MessageComposer.vue:123 · ../messages/ConversationScreen.kt:199,389,508 |
| KP87 | Engelle | Soft red button with the word | Only a coral icon | Android: add the word if there is room | B | done | views/messages/MessagesView.vue:175 · ../messages/ConversationScreen.kt:259 |
| KP88 | Conversation list | Course name plain grey; no round badge for the person | Course in a blue label; a coloured badge with initials | Android: quieter row. The badge is worth asking the owner | B | done | ConversationList.vue:62-69,148 · ../messages/MessagesScreen.kt:130,144 |
| KP89 | Bildirimler, the course line | Shows the course name for the kurum too | Never shown: the names are loaded only for users | Android: load them on the kurum side | C | done | views/notifications/NotificationsView.vue:99-108,250 · ../notifications/NotificationsViewModel.kt:72 |

Profil of a kurum account: no differences found that belong to the kurum. İlgi alanları, Kaydettiklerim and Engellenen kurumlar are hidden for a kurum on Android, as they should be.

## 4. Field validation

The rules of the course, student, equipment, dues and kurum forms (required fields, limits, decimal comma, phone, e-mail, dates) are written the same way in both apps. The differences are in what is chosen beforehand, when the person is told, and where.

There is no IBAN, tax number or TC number field on either side.

| ID | Field | Web | Android | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KV1 | Malzeme: "Geri alınacak mı?", reason of a count change, condition on return | Empty; the person must choose | Already chosen: "Geri alınacak", "Kayboldu", "Sağlam". A wrong reason can be saved by accident | Android: start empty and make it required | A | done | EquipmentGiveView.vue:50-55,181, EquipmentAdjustView.vue:36,108, EquipmentReturnView.vue:57,172 · equipment/EquipmentItemViewModel.kt:44,69,76 |
| KV2 | Aidat, bulk record with a wrong payment day | Says what is wrong | The button does nothing, only a red border | Android: show the text | A | done | CourseDuesTab.vue:228-239 · dues/CourseDuesViewModel.kt:182, dues/CourseDuesTab.kt:225 |
| KV3 | Kaydı bitir, end date in the future | Refused at the field | The window closes, then an error at the top of the page | Android: check in the window | A | done | StudentEnrolments.vue:108,234 · students/StudentViewModel.kt:156,187, students/StudentScreen.kt:142 |
| KV4 | Every date | Days that are not allowed are grey; a range is one field | Every day can be picked, the error comes later; two fields | Android: give the picker a first and last day | C | done | components/ui/DateField.vue · courses/CourseFormFields.kt:174-201 |
| KV5 | Time | Can be cleared | Cannot be cleared once chosen | Android: add "Temizle" | C | done | EventForm.vue:69 · courses/CourseFormFields.kt:206 |
| KV6 | Course form, errors from the API | Shown at the field | Not shown for para, seçme gerekli, health report, location when the mode is not a venue, grades, dates, price | Android: show them | A | done | CourseInfoTab.vue:120,151,184, CourseScheduleTab.vue:97 · courses/CourseFormScreen.kt:381-385,438-445 |
| KV7 | Student: errors of the course form, end and add | At the field (start date, price, course) | At the top of the page; for a new student only at the bottom | Android: at the field | C | done | StudentEnrolments.vue:82,148, StudentCoursePicker.vue:78 · students/StudentViewModel.kt:153-176, students/StudentNewScreen.kt:116,166 |
| KV8 | Malzeme: errors | At each field or student row | One line at the bottom or top | Android: at the field | C | done | EquipmentGiveView.vue, EquipmentNewView.vue:69-73 · equipment/EquipmentItemScreen.kt:175,190 |
| KV9 | Text limits in the course, kurum, konum and new kurum forms | Typing stops at the limit | Typing goes on, error at Kaydet. Student, malzeme, ekip and Kurs alanı fields do stop | Android: stop at the limit | C | done | `maxlength` in the forms · courses/CourseFormScreen.kt, info/ProviderInfoScreen.kt, locations/LocationsScreen.kt:242,260,293, create/CreateProviderForm.kt:55-79 |
| KV10 | "(isteğe bağlı)" | On every optional field | Missing on the course, student and malzeme forms. Kurum bilgileri and Konumlar have it | Android: add | C | done | components/ui/FormField.vue · students/StudentParts.kt:129-185, equipment/EquipmentScreen.kt:245, equipment/EquipmentItemScreen.kt:187, students/StudentScreen.kt:186,244 |
| KV11 | Sub-branches, at most 10 | The 11th cannot be ticked | Can be ticked, error at Kaydet | Android: stop at 10 | C | done | BranchPicker.vue:99 · courses/CourseFormScreen.kt:257 |
| KV12 | Ages in the wrong order | Both fields are marked | Only the upper age | Android: mark both | C | done | CourseInfoTab.vue · courses/CourseFormScreen.kt:366-372 |
| KV13 | Birth year of a student | Up to 110 years back | Up to 100 | Android: 110 | C | done | StudentFormFields.vue:36 · students/StudentParts.kt:127 |
| KV14 | Yoklama time and note | Time problem said at once; note stops at 500 | Time problem said at Kaydet; note error after 500 | Android: as the web | C | done | CourseAttendanceFormTab.vue:177-186 · attendance/CourseAttendanceViewModel.kt:176-183 |
| KV15 | Başvuru: seçme date, reason | No past day; stops at 500 | Past days can be picked; the note on Çıkar gives an error after 500 | Android: as the web | C | done | ApplicationView.vue:260 · applications/PanelApplicationScreen.kt:195 |
| KV16 | Aidat menu, date range | Two texts: "required" and "wrong order" | One text for both | Android: two texts | C | done | DuesView.vue · duespage/DuesPageScreen.kt:221 |

## 5. Missing on one side

| ID | What | Has it | Missing on | What to change | Weight | Status | Code |
|---|---|---|---|---|---|---|---|
| KM1 | **Mesaj gönder / Konuşmayı aç** on an application, and Mesaj gönder on a row of the list. Android's empty Mesajlar page even says that applicants can be written to from the application page | Web | Android | Build the button, the window and the API call | A | done | ApplicationView.vue:229-230, ApplicationList.vue:202, components/entry/ProviderMessageDialog.vue · applications/PanelApplicationScreen.kt, core/panel/PanelApplications.kt:80,92 (rules ready, not used), strings.xml:2567 |
| KM2 | **"İndirimli fiyat bu öğrenciye kalsın"** when a join request is accepted. The other two add forms on Android have it | Web | Android | Add the tick and send it | A | done | PendingJoinsSection.vue:194-200 · members/CourseMembersViewModel.kt:130 |
| KM3 | Aidat: record several periods at once ("Birkaç dönem") | Web | Android | Add | A | done | CourseDuesTab.vue:383,394-405 · dues/CourseDuesTab.kt |
| KM4 | Aidat: name of the term ("Dönem adı") for a course paid by term | Web | Android | Add and send it (replaced 2026-12-27 by a first and a last month, on both) | A | done | DuesPeriodPicker.vue:86-97 · dues/CourseDuesTab.kt:171-175 |
| KM5 | Aidat: pick a month directly; "Yalnızca kaydı olmayanlar" | Web | Android (only arrows) | Add | C | done | DuesPeriodPicker.vue:71, CourseDuesTab.vue:317 · dues/CourseDuesTab.kt:159-170 |
| KM6 | Yoklama tab: filter by date | Web | Android | Add | C | done | CourseAttendanceTab.vue:219-230 · attendance/CourseAttendanceTab.kt |
| KM7 | Malzeme: **Geciken iadeler** as its own page with pages, links and Geri al | Web | Android has a card at the bottom with the first page only | Build the page and the red label on top of the list | A | done | EquipmentOverdueView.vue:92-107, EquipmentView.vue:129 · equipment/EquipmentScreen.kt:140,210-227 |
| KM8 | Malzeme: note when changing the count or adding pieces | Web | Android | Add the field | C | done | EquipmentAdjustView.vue:115, EquipmentIncreaseView.vue:95 · equipment/EquipmentItemScreen.kt |
| KM9 | Malzeme import: template file and the table of columns | Web | Android has one line of text | Add | C | done | EquipmentImportView.vue:178-222 · excel/EquipmentImportScreen.kt |
| KM10 | Kurum bilgileri: "Herkese açık sayfayı gör" | Web | Android | Add the link | C | done | ProviderInfoView.vue:167 · info/ProviderInfoScreen.kt |
| KM11 | "Başka bir kursa ekle" / "Kursa ekle": the web still says "yaz" | Android | **Web** | Change the two texts | C | done | i18n/tr.ts:2401,2403 · strings.xml |
| KM12 | A question before leaving a form with unsaved changes (course, student, kurum, konum) | Android | **Web** has only the text "Kaydedilmemiş değişiklikler var" | Ask before leaving | A | done | no `onBeforeRouteLeave` or `beforeunload` in the web · courses/CourseFormScreen.kt, info/ProviderInfoScreen.kt, locations/LocationsScreen.kt:75-83 |
| KM13 | Öğrenciler: choose the order of the list | Android | **Web** (always by name) | Nothing: **Sırala** was taken off the web page on 2026-12-11 (web `docs/tabs/panel-students.md`); it is useful on the phone | C | keep | panel/studentForm.ts:294 · students/StudentsScreen.kt:99-109 |
| KM14 | Conversation: the course name opens the course in the panel | Android | **Web** (plain text for the kurum) | Add the link | C | done | MessageThread.vue:32,87 · ../messages/ConversationScreen.kt:234, ui/navigation/KursbulAppShell.kt:356 |

**Pages that neither side has:** a kurum-wide Yoklama page, a kurum-wide Takvim page and a promotions page for the kurum. Yoklama and Takvim are tabs of a course. The Excel file of all attendance is on Öğrenciler in both apps. Kampanyalar is only planned, and only for users.

## 6. Kept different on purpose

| What | Why |
|---|---|
| The panel is quieter than the user pages | Owner. All rows above compare with the web's quiet look |
| Four tabs on Android: Kurs ara, Kurum paneli, Bildirimler, Profil | Owner |
| No bell on the kurum's Profil | Bildirimler is a tab (owner, 2026-12-23) |
| 10 rows a page in phone lists | Owner |
| "₺900/ders" on Android, "900 TL / ders" on the web | Owner |
| "Pasife al" is orange, Excel download is green | Owner |
| Membership is bought with Google Play on Android; the web only says where to buy | Payment route is different |
| The blue Profesyonel plan card with a yellow badge | Owner, 2026-12-24. The web has a white card with a blue bar |
| Takvim shows a week on Android, a month on the web | Owner decision in STATUS.md |
| Filters in one row without labels | Phone layout in STATUS.md |
| Başlangıç plan: Üyeler, Yoklama and Aidat are hidden | Same rule in both apps |
| İstatistikler: first 5 courses then "Tümünü göster", one bar per course, ages and gender in one card | The approved phone design |
| Switches instead of tick boxes in Bildirim ayarları | Phone habit |
| Bildirimler grouped by day on Android, one list in the web panel | Small; the user pages group by day in both apps |
| No photos of people, no cover photo of the kurum | Owner |
| Konumlar: the add button is hidden with an explanation when the plan is full | Android is clearer; the web lets you try and then refuses |

## 7. Not sure / not compared

| What | What is missing |
|---|---|
| More than one kurum on one account | Settled: the server allows only one kurum per account (ProviderServiceImpl.java:474), so Android needs no switch |
| KP88, the badge with initials in the kurum's conversation list | Taken off on Android, as on the web. It can come back if the owner wants it |
| İstatistikler, inside the charts | The page and its colours were compared. The web's small chart parts (BarList, FunnelSteps, StatCard) were not read to the end. The web also shows a second bar and "Başvuru oranı" for each course; the phone design leaves them out |
| Konumlar, Vazgeç on the web (KP76) | It was not checked whether the web's Vazgeç asks. The Android difference between Vazgeç and the back arrow is certain |
| Kurum bilgileri and Konumlar rules | Limits and API error fields match. The full check functions were not compared line by line |
| Şifre ve e-posta, Oturumlar, Verilerimi indir | The same pages as for a user; covered by the first file, not read again |
| Google Play purchase | Only the look and the information were compared, not the purchase itself |
| Real screens | Nothing was opened, in light or in dark. Contrast is judged from the colour values |
