package com.kursbul.app.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import com.kursbul.app.feature.auth.LocalAppContainer

/**
 * Bildirim ayarları (opened from Profil): the email switches and, for a user, the phone notification about new courses, one rounded row each (the whole row toggles), then Kaydet, then the two notes.
 * Android shows switches where the web has tick boxes (a platform habit for settings); the words are the web's.
 */
@Composable
fun NotificationPrefsScreen(account: Account, onBack: () -> Unit) {
    val vm = appViewModel(key = "prefs-${account.id}") { c, _ -> NotificationPrefsViewModel(account.id, account.accountType, c.profileBackend) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.profile_row_notifications), onBack) }) {
        if (state.savedNotice) MessageBox(MessageKind.SUCCESS, stringResource(R.string.prefs_saved))
        state.failed?.let { MessageBox(MessageKind.ERROR, it.text()) }
        PushOffCard()
        SectionCard(title = stringResource(R.string.prefs_email_title)) {
            val on = state.on
            when {
                state.loadError != null -> ErrorState(
                    title = stringResource(R.string.prefs_load_error),
                    detail = state.loadError?.text().orEmpty(),
                    onRetry = vm::load,
                )
                on == null -> LoadingBlock()
                else -> {
                    Switches(vm.emailSwitches, on, state.busy, vm::toggle)
                    if (vm.phoneSwitches.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.prefs_phone_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                            modifier = Modifier.padding(top = KursbulSpacing.s2).semantics { heading() },
                        )
                        Switches(vm.phoneSwitches, on, state.busy, vm::toggle)
                        Text(text = stringResource(R.string.prefs_new_course_match_hint), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    }
                    PrimaryButton(
                        text = stringResource(R.string.action_save),
                        onClick = vm::save,
                        busy = state.busy,
                        enabled = state.changed,
                        icon = R.drawable.ic_check,
                    )
                }
            }
            Text(text = stringResource(R.string.prefs_note_in_app), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            Text(text = stringResource(R.string.prefs_note_security), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
    }
}

@Composable
private fun Switches(switches: List<PrefSwitch>, on: Map<String, Boolean>, busy: Boolean, onToggle: (String, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        for (sw in switches) {
            SwitchRow(label = stringResource(sw.label), checked = on[sw.type] ?: sw.default, enabled = !busy, onChange = { onToggle(sw.type, it) })
        }
    }
}

/** One switch as a rounded row in the field colour (the web `.check` row); the whole row is the touch target. */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .clip(KursbulShapes.card)
            .background(colors.field)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onPrimary,
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surface,
                uncheckedBorderColor = colors.muted,
            ),
        )
    }
}

/**
 * Push (API doc 35): when notifications are off for the app on this phone, say so and open the phone's notification settings of the
 * app. Checked again each time the page comes back to the front.
 */
@Composable
private fun PushOffCard() {
    val push = LocalAppContainer.current.push
    if (!push.available) return
    val context = androidx.compose.ui.platform.LocalContext.current
    var allowed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed = push.permitted() && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    if (allowed) return
    SectionCard(title = stringResource(R.string.push_off_title)) {
        Text(text = stringResource(R.string.push_off_text), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        PrimaryButton(
            text = stringResource(R.string.push_off_action),
            onClick = {
                val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                context.startActivity(intent)
            },
        )
    }
}
