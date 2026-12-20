package com.kursbul.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import kotlinx.coroutines.launch

/**
 * Profil for a signed-in person (the rest of the page comes in step Android 4): the account's name and email, and
 * "Çıkış yap" (`POST /auth/logout`, then the stored token is cleared). The side follows the account, so there is no switch.
 */
@Composable
fun ProfileScreen(account: Account, onSignOut: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val fullName = "${account.firstName} ${account.lastName}".trim()
    PageFrame(title = stringResource(R.string.tab_profile)) {
        SectionCard(title = stringResource(R.string.profile_signed_in_as)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                ProviderLogo(url = null, name = fullName, size = KursbulSpacing.logo, typeColor = KursbulTheme.colors.typeEducation)
                Column {
                    Text(text = fullName, style = MaterialTheme.typography.titleLarge, color = KursbulTheme.colors.ink)
                    Text(text = account.email, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
                }
            }
            SecondaryButton(
                text = stringResource(R.string.action_sign_out),
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch { onSignOut() }
                },
            )
        }
        SectionCard(title = stringResource(R.string.appearance_title)) { AppearanceSection() }
    }
}
