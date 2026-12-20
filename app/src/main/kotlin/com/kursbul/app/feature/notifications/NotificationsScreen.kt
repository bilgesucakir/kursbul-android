package com.kursbul.app.feature.notifications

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

/** Bildirimler as a tab (kurum side). Empty for now: the list of notifications is a later step. */
@Composable
fun NotificationsScreen() {
    PlaceholderPage(title = stringResource(R.string.tab_notifications))
}

/** Bildirimler opened from the bell on Ara or Kurslarım, with a back arrow. Empty for now. */
@Composable
fun NotificationsPage(onBack: () -> Unit) {
    PlaceholderPage(
        header = {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back), tint = KursbulTheme.colors.onBand)
                }
                PageTitle(stringResource(R.string.tab_notifications))
            }
        },
    )
}
