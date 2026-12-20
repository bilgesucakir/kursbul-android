package com.kursbul.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.kursbul.app.R

/** The two sides of the app, decided by the account type (API doc 01 option A). */
enum class Side { USER, KURUM }

/** One bottom-bar tab. Each tab has its own nested graph, so each keeps its own back stack. */
enum class Tab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    /** User side: Ara. */
    EXPLORE("explore", R.string.tab_explore, R.drawable.ic_tab_search),

    /** Kurum side: Kurs ara (the same search, its own tab name). */
    FIND("find", R.string.tab_find, R.drawable.ic_tab_search),
    MY_COURSES("my_courses", R.string.tab_my_courses, R.drawable.ic_tab_courses),
    APPLICATIONS("applications", R.string.tab_applications, R.drawable.ic_tab_applications),
    MESSAGES("messages", R.string.tab_messages, R.drawable.ic_tab_messages),
    PROFILE("profile", R.string.tab_profile, R.drawable.ic_tab_profile),
    PANEL("panel", R.string.tab_panel, R.drawable.ic_tab_panel),

    /** Kurum side only; the user side opens the same screen from the bell on Ara and Kurslarım. */
    NOTIFICATIONS("notifications", R.string.tab_notifications, R.drawable.ic_tab_bell),
    ;

    /** Route of the tab's nested graph (what the bar navigates to and what "selected" is matched against). */
    val graphRoute: String get() = "$route-tab"
}

/** User side (owner 2026-12-13): Ara, Kurslarım, Başvurularım, Mesajlar, Profil. Kurum side: Kurs ara, Kurum paneli, Bildirimler, Profil. */
fun Side.tabs(): List<Tab> = when (this) {
    Side.USER -> listOf(Tab.EXPLORE, Tab.MY_COURSES, Tab.APPLICATIONS, Tab.MESSAGES, Tab.PROFILE)
    Side.KURUM -> listOf(Tab.FIND, Tab.PANEL, Tab.NOTIFICATIONS, Tab.PROFILE)
}
