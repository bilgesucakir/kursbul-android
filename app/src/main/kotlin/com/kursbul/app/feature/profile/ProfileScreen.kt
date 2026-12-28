package com.kursbul.app.feature.profile

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.kursbul.app.feature.auth.LegalLoad
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.feature.auth.legalUrl
import com.kursbul.app.feature.auth.loadLegal
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.PersonAvatar
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.StatusPill
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import com.kursbul.app.feature.search.FactRow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.search.currentLocale
import com.kursbul.app.ui.components.DialogButtons
import com.kursbul.app.ui.components.DangerButton
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Account
import com.kursbul.core.model.AccountType
import com.kursbul.core.validation.PASSWORD_MAX
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Profil for a signed-in person, in the order of the web account area (Design 3.0): who is signed in with "Çıkış yap" (coral),
 * Hesap bilgileri (name and phone can be changed; email and birth date are shown), Görünüm, the rows that lead to Kaydettiklerim (USER
 * accounts only) and Oturumlar, İlgi alanları (USER), Şifre ve e-posta, Bildirim ayarları, Engellenen kurumlar (USER) and Verilerimi indir, and Hesabı sil in a section with a coral bar.
 */
@Composable
fun ProfileScreen(
    account: Account,
    onSignOut: suspend () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenInterests: () -> Unit,
    onOpenData: () -> Unit,
    /** The bell: Bildirimler (onOpenNotifications is the notification settings page). */
    onOpenInbox: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Pull to refresh (owner 2026-12-23): the account is read again (a name or phone changed on the web shows up)
    val sessions = com.kursbul.app.feature.auth.LocalAppContainer.current.sessionManager
    var refreshing by remember { mutableStateOf(false) }
    val fullName = "${account.firstName} ${account.lastName}".trim()
    val isUser = account.accountType == AccountType.USER
    PageFrame(
        // The kurum side has Bildirimler as a tab, so its Profil has no bell (owner 2026-12-23).
        header = {
            if (isUser) com.kursbul.app.ui.components.BandTitleWithBell(stringResource(R.string.tab_profile), onOpenInbox)
            else com.kursbul.app.ui.components.BandTitle(stringResource(R.string.tab_profile))
        },
        refreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    try {
                        sessions.refreshAccount()
                    } finally {
                        refreshing = false
                    }
                }
            }
        },
    ) {
        SectionCard(title = stringResource(R.string.profile_signed_in_as)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                PersonAvatar(fullName)
                Column {
                    Text(text = fullName, style = MaterialTheme.typography.titleLarge, color = KursbulTheme.colors.ink)
                    Text(text = account.email, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
                }
            }
            DangerButton(
                text = stringResource(R.string.action_sign_out),
                icon = R.drawable.ic_leave,
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch { onSignOut() }
                },
                soft = true,
            )
        }
        DetailsCard(account)
        SectionCard(title = stringResource(R.string.appearance_title), accent = KursbulTheme.colors.typeCrafts) { AppearanceSection() }
        SectionCard(title = stringResource(R.string.profile_more_title)) {
            if (isUser) {
                LinkRow(stringResource(R.string.profile_row_saved), stringResource(R.string.profile_row_saved_text), onOpenSaved)
                LinkRow(stringResource(R.string.profile_row_interests), stringResource(R.string.profile_row_interests_text), onOpenInterests)
            }
            LinkRow(stringResource(R.string.profile_row_sessions), stringResource(R.string.profile_row_sessions_text), onOpenSessions)
            LinkRow(stringResource(R.string.profile_row_security), stringResource(R.string.profile_row_security_text), onOpenSecurity)
            LinkRow(stringResource(R.string.profile_row_notifications), stringResource(R.string.profile_row_notifications_text), onOpenNotifications)
            if (isUser) LinkRow(stringResource(R.string.profile_row_blocked), stringResource(R.string.profile_row_blocked_text), onOpenBlocked)
            LinkRow(stringResource(R.string.profile_row_data), stringResource(R.string.profile_row_data_text), onOpenData)
        }
        LegalTexts()
        DeleteAccountSection(account)
    }
}

/** Aydınlatma Metni and Kullanım Koşulları, opened in the browser (owner 2026-12-28, both sides, as iOS). Without the addresses there is no card. */
@Composable
private fun LegalTexts() {
    val backend = LocalAppContainer.current.backend
    val context = LocalContext.current
    val locale = currentLocale()
    val legal by produceState<LegalLoad>(LegalLoad.Loading) { value = loadLegal(backend) }
    val versions = (legal as? LegalLoad.Ready)?.versions ?: return
    val rows = listOfNotNull(
        legalUrl(versions.privacy, locale)?.let { R.string.profile_legal_privacy to it },
        legalUrl(versions.terms, locale)?.let { R.string.profile_legal_terms to it },
    )
    if (rows.isEmpty()) return
    D3Card { rows.forEach { (title, url) -> LinkRow(stringResource(title), null, onClick = { openInBrowser(context, url) }) } }
}

/**
 * Hesap bilgileri: read-only rows (name, phone, email with its verified state, birth date) with "Düzenle" at the right of the title. After
 * Düzenle the name and phone are text fields, the email and birth date stay rows, and "Vazgeç" / "Kaydet" sit at the bottom, right-aligned.
 */
@Composable
private fun DetailsCard(account: Account) {
    val vm = appViewModel(key = "profile-${account.id}") { c, _ -> ProfileViewModel(account, c.profileBackend) { c.sessionManager.refreshAccount() } }
    val state by vm.state.collectAsStateWithLifecycle()
    // A reloaded account (pull to refresh, or a save) reaches the card; while editing the typed values stay
    LaunchedEffect(account) { vm.sync(account) }
    val colors = KursbulTheme.colors
    val locale = currentLocale()
    val editLabel = stringResource(R.string.profile_edit_cd)
    SectionCard(
        title = stringResource(R.string.profile_details_title),
        action = if (state.editing) {
            null
        } else {
            {
                QuietButton(
                    text = stringResource(R.string.profile_edit),
                    onClick = vm::edit,
                    icon = R.drawable.ic_pencil,
                    modifier = Modifier.semantics { contentDescription = editLabel },
                )
            }
        },
    ) {
        state.message?.let { message ->
            when (message) {
                ProfileMessage.Saved -> MessageBox(MessageKind.SUCCESS, stringResource(R.string.profile_saved_done))
                ProfileMessage.FixFields -> MessageBox(MessageKind.ERROR, stringResource(R.string.validation_fix_fields))
                is ProfileMessage.Failed -> MessageBox(MessageKind.ERROR, message.error.text())
            }
        }
        if (state.editing) {
            KursbulTextField(
                label = stringResource(R.string.field_first_name),
                value = state.firstName,
                onValueChange = vm::onFirstName,
                error = state.firstNameError?.let { stringResource(it.textRes()) },
                enabled = !state.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_last_name),
                value = state.lastName,
                onValueChange = vm::onLastName,
                error = state.lastNameError?.let { stringResource(it.textRes()) },
                enabled = !state.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_phone),
                value = state.phone,
                onValueChange = vm::onPhone,
                error = state.phoneError?.text(),
                hint = stringResource(R.string.field_optional) + " · " + stringResource(R.string.phone_hint),
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
                onImeAction = vm::save,
                enabled = !state.busy,
            )
        } else {
            FactRow(stringResource(R.string.appdetail_name), "${state.firstName} ${state.lastName}".trim())
            FactRow(stringResource(R.string.field_phone), state.phone.ifBlank { stringResource(R.string.profile_phone_none) })
        }
        // The address and a short "Doğrulandı" pill on the same line, like the web (owner 2026-12-23: no extra sentence under it)
        Column {
            Text(text = stringResource(R.string.field_email), style = MaterialTheme.typography.labelMedium, color = colors.muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                Text(text = account.email, style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f, fill = false))
                StatusPill(
                    text = stringResource(if (account.emailVerified) R.string.profile_email_verified else R.string.profile_email_not_verified),
                    kind = if (account.emailVerified) PillKind.SUCCESS else PillKind.WARNING,
                )
            }
        }
        account.birthDate?.let { date ->
            FactRow(stringResource(R.string.field_birth_date), DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date))
        }
        if (state.editing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuietButton(text = stringResource(R.string.action_cancel), onClick = vm::cancel, enabled = !state.busy, icon = R.drawable.ic_close)
                PrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = vm::save,
                    busy = state.busy,
                    icon = R.drawable.ic_check,
                    modifier = Modifier.width(IntrinsicSize.Max),
                    padding = PaddingValues(horizontal = KursbulSpacing.s5),
                )
            }
        }
    }
}

/** Hesabı sil: a section with a coral bar, the warning and one soft red button; the dialog asks for the proof. */
@Composable
private fun DeleteAccountSection(account: Account) {
    val vm = appViewModel(key = "delete-${account.id}") { c, _ ->
        DeleteAccountViewModel(account.id, account.hasPassword, c.profileBackend) { c.sessionManager.signOut() }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    SectionCard(title = stringResource(R.string.delete_title), accent = KursbulTheme.colors.danger) {
        Text(text = stringResource(R.string.delete_text), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
        if (account.accountType == AccountType.PROVIDER_MANAGER) {
            Text(text = stringResource(R.string.delete_sole_owner_note), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
        }
        if (!state.dialogOpen) state.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        DangerButton(text = stringResource(R.string.delete_open), onClick = vm::open, enabled = !state.busy, icon = R.drawable.ic_trash, soft = true)
    }
    if (state.dialogOpen) DeleteDialog(vm, state)
}

@Composable
private fun DeleteDialog(vm: DeleteAccountViewModel, state: DeleteAccountState) {
    val colors = KursbulTheme.colors
    var proof by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!state.busy) vm.dismiss() },
        containerColor = colors.raised,
        titleContentColor = colors.ink,
        textContentColor = colors.muted,
        shape = KursbulShapes.card,
        title = { Text(text = stringResource(R.string.delete_dialog_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                Text(
                    text = stringResource(if (vm.hasPassword) R.string.delete_dialog_text else R.string.delete_dialog_text_code),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (state.codeSent && !vm.hasPassword) MessageBox(MessageKind.INFO, stringResource(R.string.delete_code_sent))
                state.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
                KursbulTextField(
                    label = stringResource(if (vm.hasPassword) R.string.field_password else R.string.field_code),
                    value = proof,
                    onValueChange = { proof = if (vm.hasPassword) it.take(PASSWORD_MAX) else it.filter(Char::isDigit).take(6) },
                    secret = vm.hasPassword,
                    keyboardType = if (vm.hasPassword) KeyboardType.Password else KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                    onImeAction = { vm.confirm(proof) },
                    enabled = !state.busy,
                )
                if (!vm.hasPassword) QuietButton(text = stringResource(R.string.delete_resend), onClick = vm::resend, enabled = !state.busy)
            }
        },
        confirmButton = {
            DialogButtons(stringResource(R.string.action_cancel), vm::dismiss, cancelEnabled = !state.busy) {
                DangerButton(text = stringResource(R.string.delete_confirm), onClick = { vm.confirm(proof) }, enabled = !state.busy && proof.isNotBlank(), icon = R.drawable.ic_trash, modifier = it)
            }
        },
    )
}
