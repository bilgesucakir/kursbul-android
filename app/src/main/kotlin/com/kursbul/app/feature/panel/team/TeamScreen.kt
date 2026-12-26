package com.kursbul.app.feature.panel.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.DotHeading
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.courses.LabeledSwitch
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Membership
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun roleName(r: String): String = stringResource(if (r == "OWNER") R.string.pteam_role_owner else R.string.pteam_role_staff)

/** Kurum › Ekip (web TeamView). Owner only; Ekip itself is hidden on Başlangıç. */
@Composable
fun TeamScreen(providerId: String, owner: Boolean, myAccountId: String, membership: Membership?, onBack: () -> Unit, onMyRoleChanged: () -> Unit) {
    val vm = appViewModel(key = "team-$providerId-$owner") { c, _ -> TeamViewModel(providerId, owner, myAccountId, c.teamAdmin, onMyRoleChanged) }
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    val limit = ManagerLimit.of(membership)
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_team), onBack) }, quiet = true) {
        when {
            !owner -> EmptyState(title = stringResource(R.string.pteam_owner_only_title), text = stringResource(R.string.pteam_owner_only_text))
            state.loading -> LoadingBlock()
            state.failed -> ErrorState(title = stringResource(R.string.pteam_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::retry)
            else -> {
                state.notice?.let { MessageBox(kind = if (it.ok) MessageKind.SUCCESS else MessageKind.ERROR, text = stringResource(it.text), onClose = vm::clearNotice) }
                if (limit.enforced) {
                    Text(
                        if (limit.limit == null) stringResource(R.string.pteam_unlimited) else stringResource(R.string.pteam_limit, limit.limit, limit.used),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
                if (limit.full) MessageBox(kind = MessageKind.WARNING, text = stringResource(R.string.pteam_full))
                if (state.inviteOpen) InviteCard(state, vm) else PrimaryButton(text = stringResource(R.string.pteam_invite), onClick = { vm.openInvite(true) }, enabled = !limit.full, icon = R.drawable.ic_send)
                DotHeading(stringResource(R.string.pteam_members), PanelTone.EDUCATION)
                for (m in state.members) {
                    D3Card {
                        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                Text(
                                    m.fullName + if (vm.isMe(m.accountId)) " " + stringResource(R.string.pteam_you) else "",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                RoleLabel(m.role)
                            }
                            Text(m.email, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                            m.joinedAt?.let { Text(stringResource(R.string.pteam_joined, DATE.format(it.atZone(TR_ZONE))), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                if (!vm.isOnlyOwner(m.accountId)) QuietButton(text = stringResource(R.string.pteam_change_role), onClick = { vm.askRole(m) })
                                if (!vm.isMe(m.accountId)) QuietButton(text = stringResource(R.string.pteam_remove), onClick = { vm.askRemove(m) }, icon = R.drawable.ic_x_circle, danger = true)
                            }
                        }
                    }
                }
                DotHeading(stringResource(R.string.pteam_invitations), PanelTone.CRAFTS)
                if (state.invitations.isEmpty()) Text(stringResource(R.string.pteam_no_invitations), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                for (i in state.invitations) {
                    D3Card {
                        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                Text(i.email, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, modifier = Modifier.weight(1f, fill = false))
                                RoleLabel(i.role)
                            }
                            i.expiresAt?.let { Text(expiry(it), style = MaterialTheme.typography.bodySmall, color = colors.muted) }
                            QuietButton(text = stringResource(R.string.pteam_revoke), onClick = { vm.revoke(i) }, icon = R.drawable.ic_x_circle, danger = true)
                        }
                    }
                }
            }
        }
    }

    state.roleChange?.let { rc ->
        Ask(
            title = stringResource(R.string.pteam_role_title, rc.member.fullName, roleName(rc.role)),
            text = stringResource(if (rc.role == "OWNER") R.string.pteam_role_owner_text else R.string.pteam_role_staff_text),
            confirm = stringResource(R.string.pteam_change_role),
            danger = false,
            busy = state.working,
            onCancel = { vm.askRole(null) },
            onConfirm = vm::confirmRole,
        )
    }
    state.toRemove?.let { m ->
        Ask(
            title = stringResource(R.string.pteam_remove_title, m.fullName),
            text = stringResource(R.string.pteam_remove_text),
            confirm = stringResource(R.string.pteam_remove),
            danger = true,
            busy = state.working,
            onCancel = { vm.askRemove(null) },
            onConfirm = vm::confirmRemove,
        )
    }
}

/** The role in its own soft colour, the same everywhere (web `rotatingTone`): Yönetici sky, Personel yellow. */
@Composable
private fun RoleLabel(role: String) {
    val colors = KursbulTheme.colors
    val tone = if (role == "OWNER") colors.typeEducation else colors.typeMusic
    Text(
        text = roleName(role),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colors.ink,
        modifier = Modifier.background(tone.copy(alpha = 0.26f), KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
    )
}

private val TR_ZONE: ZoneId = ZoneId.of("Europe/Istanbul")
private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))

@Composable
private fun expiry(at: Instant): String {
    val ms = Duration.between(Instant.now(), at).toMillis()
    val days = if (ms <= 0) 0 else ((ms + 86_399_999L) / 86_400_000L).toInt()
    return if (days <= 0) stringResource(R.string.pteam_expires_today) else pluralStringResource(R.plurals.pteam_expires_in, days, days)
}

@Composable
private fun InviteCard(state: TeamState, vm: TeamViewModel) {
    D3Card {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            DotHeading(stringResource(R.string.pteam_form_title), PanelTone.EDUCATION)
            KursbulTextField(
                label = stringResource(R.string.pteam_email),
                value = state.email,
                onValueChange = vm::email,
                error = state.emailError?.let { stringResource(it) },
                hint = stringResource(R.string.pteam_form_hint),
                keyboardType = KeyboardType.Email,
            )
            LabeledSwitch(
                label = stringResource(R.string.pteam_role),
                options = listOf("STAFF" to roleName("STAFF"), "OWNER" to roleName("OWNER")),
                selected = state.role,
                onSelect = vm::role,
            )
            PrimaryButton(text = stringResource(R.string.pteam_send), onClick = vm::sendInvite, busy = state.inviting, icon = R.drawable.ic_send)
            QuietButton(text = stringResource(R.string.pc_cancel), onClick = { vm.openInvite(false) }, enabled = !state.inviting)
        }
    }
}

@Composable
private fun Ask(title: String, text: String, confirm: String, danger: Boolean, busy: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val colors = KursbulTheme.colors
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        containerColor = colors.raised,
        title = { Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = colors.ink) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.ink) },
        confirmButton = {
            DialogButtons(cancelText = stringResource(R.string.pc_cancel), onCancel = onCancel, cancelEnabled = !busy) { m ->
                if (danger) DangerButton(text = confirm, onClick = onConfirm, modifier = m, enabled = !busy, icon = R.drawable.ic_x_circle)
                else PrimaryButton(text = confirm, onClick = onConfirm, modifier = m, busy = busy)
            }
        },
    )
}
