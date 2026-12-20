package com.kursbul.app.feature.mycourses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.components.PageTitle
import com.kursbul.app.ui.components.PlaceholderPage
import com.kursbul.app.ui.theme.KursbulTheme

/** Kurslarım: the title and the bell (Bildirimler). The list of courses is a later step. */
@Composable
fun MyCoursesScreen(onOpenNotifications: () -> Unit) {
    PlaceholderPage(
        header = {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                PageTitle(stringResource(R.string.tab_my_courses))
                IconButton(onClick = onOpenNotifications) {
                    Icon(painterResource(R.drawable.ic_tab_bell), contentDescription = stringResource(R.string.notifications_open), tint = KursbulTheme.colors.onBand)
                }
            }
        },
    )
}
