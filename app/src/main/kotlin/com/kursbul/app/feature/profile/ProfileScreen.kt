package com.kursbul.app.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kursbul.app.DebugSideSwitch
import com.kursbul.app.R
import com.kursbul.app.ui.components.PlaceholderPage
import com.kursbul.app.ui.navigation.Side

/** Profil: empty for now. In debug builds it also shows the side switch (until sign-in exists, step Android 2). */
@Composable
fun ProfileScreen(side: Side, onSideChange: (Side) -> Unit) {
    PlaceholderPage(title = stringResource(R.string.tab_profile)) {
        DebugSideSwitch(side = side, onSideChange = onSideChange)
    }
}
