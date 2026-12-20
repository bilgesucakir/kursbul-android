package com.kursbul.app.feature.panel

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.SurfaceBox
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** The panel pages in the order of the web panel menu (DESIGN.md section 6). */
enum class PanelPage(@StringRes val label: Int) {
    OVERVIEW(R.string.panel_overview),
    PROVIDER(R.string.panel_provider),
    COURSES(R.string.panel_courses),
    STUDENTS(R.string.panel_students),
    DUES(R.string.panel_dues),
    EQUIPMENT(R.string.panel_equipment),
    APPLICATIONS(R.string.panel_applications),
    MESSAGES(R.string.panel_messages),
    STATS(R.string.panel_stats),
    NOTIFICATIONS(R.string.panel_notifications),
}

/**
 * Kurum paneli: the list of panel pages. The rows are not clickable yet; each will open inside this tab's
 * back stack (steps Android 5 and 6).
 */
@Composable
fun PanelScreen() {
    PageFrame(title = stringResource(R.string.tab_panel), quiet = true) {
        SurfaceBox {
            for (page in PanelPage.entries) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = KursbulSpacing.target),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(page.label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = KursbulTheme.colors.ink,
                    )
                }
            }
        }
    }
}
