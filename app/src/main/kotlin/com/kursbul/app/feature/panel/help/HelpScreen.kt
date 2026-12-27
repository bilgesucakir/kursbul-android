package com.kursbul.app.feature.panel.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.R
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** The topics the guides will cover (web `help.guides`), in the web's order. */
private val GUIDES = listOf(
    R.string.phelp_info to R.string.phelp_info_text,
    R.string.phelp_course to R.string.phelp_course_text,
    R.string.phelp_applications to R.string.phelp_applications_text,
    R.string.phelp_students to R.string.phelp_students_text,
    R.string.phelp_attendance to R.string.phelp_attendance_text,
    R.string.phelp_dues to R.string.phelp_dues_text,
    R.string.phelp_equipment to R.string.phelp_equipment_text,
    R.string.phelp_space to R.string.phelp_space_text,
)

/** Kurum paneli › Yardım (web HelpView): the topics; the guides and the questions are still being written. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_help), onBack) }, quiet = true) {
        PanelGroupCard(title = stringResource(R.string.phelp_guides), tone = PanelTone.EDUCATION) {
            Text(stringResource(R.string.phelp_soon), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            for ((title, text) in GUIDES) {
                Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                }
            }
        }
        PanelGroupCard(title = stringResource(R.string.phelp_faq), tone = PanelTone.SPORTS) {
            Text(stringResource(R.string.phelp_faq_soon), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
    }
}
