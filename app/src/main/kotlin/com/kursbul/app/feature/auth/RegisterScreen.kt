package com.kursbul.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.BirthDateFields
import com.kursbul.app.ui.components.ChoiceTiles
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.LinkLine
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.core.model.SignUpAccountType
import com.kursbul.core.validation.ValidationError

/** Kayıt ol: the web form (names, email, password, birth date, account type, both consents). */
@Composable
fun RegisterScreen(onSignIn: () -> Unit) {
    val vm = appViewModel { c, _ -> RegisterViewModel(c.backend, c.sessionManager) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val versions = (s.legal as? LegalLoad.Ready)?.versions

    AuthFrame(title = stringResource(R.string.action_sign_up), forProvider = s.accountType == SignUpAccountType.PROVIDER_MANAGER) {
        s.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        (s.legal as? LegalLoad.Failed)?.let { failed ->
            MessageBox(MessageKind.ERROR, failed.error.text())
            QuietButton(text = stringResource(R.string.action_retry), onClick = vm::loadLegalVersions)
        }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            KursbulTextField(
                label = stringResource(R.string.field_first_name),
                value = s.firstName,
                onValueChange = vm::onFirstName,
                error = s.errors.firstName?.let { stringResource(it.textRes()) },
                enabled = !s.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_last_name),
                value = s.lastName,
                onValueChange = vm::onLastName,
                error = s.errors.lastName?.let { stringResource(it.textRes()) },
                enabled = !s.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_email),
                value = s.email,
                onValueChange = vm::onEmail,
                keyboardType = KeyboardType.Email,
                error = s.errors.email?.let { stringResource(it.textRes()) },
                enabled = !s.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_password),
                value = s.password,
                onValueChange = vm::onPassword,
                secret = true,
                imeAction = ImeAction.Done,
                error = s.errors.password?.let { stringResource(it.textRes()) },
                hint = stringResource(R.string.register_password_rule),
                enabled = !s.busy,
            )
            BirthDateFields(
                day = s.day,
                month = s.month,
                year = s.year,
                onDay = vm::onDay,
                onMonth = vm::onMonth,
                onYear = vm::onYear,
                // The 18+ sentence is the standing note already; only another problem is shown as the red line.
                error = s.errors.birthDate?.takeIf { it != ValidationError.ADULT_REQUIRED }?.let { stringResource(it.textRes()) },
                note = stringResource(R.string.register_adult_note),
            )
            ChoiceTiles(
                label = stringResource(R.string.field_account_type),
                options = listOf(
                    SignUpAccountType.USER to stringResource(R.string.account_type_user),
                    SignUpAccountType.PROVIDER_MANAGER to stringResource(R.string.account_type_provider),
                ),
                selected = s.accountType,
                onSelect = vm::onAccountType,
                // Who each type is for (owner 2026-12-23)
                hint = stringResource(if (s.accountType == SignUpAccountType.PROVIDER_MANAGER) R.string.account_type_provider_hint else R.string.account_type_user_hint),
            )
            ConsentRow(
                checked = s.terms,
                onCheckedChange = vm::onTerms,
                text = stringResource(R.string.register_accept_terms),
                linkText = stringResource(R.string.register_read_terms).takeIf { versions != null },
                onLinkClick = { versions?.let { v -> legalUrl(v.terms, locale)?.let { openInBrowser(context, it) } } },
            )
            ConsentRow(
                checked = s.privacy,
                onCheckedChange = vm::onPrivacy,
                text = stringResource(R.string.register_accept_privacy),
                linkText = stringResource(R.string.register_read_privacy).takeIf { versions != null },
                onLinkClick = { versions?.let { v -> legalUrl(v.privacy, locale)?.let { openInBrowser(context, it) } } },
            )
            PrimaryButton(
                text = stringResource(R.string.action_sign_up),
                onClick = vm::submit,
                enabled = s.terms && s.privacy && versions != null,
                busy = s.busy,
            )
        }
        LinkLine(
            text = stringResource(R.string.register_have_account),
            linkText = stringResource(R.string.action_sign_in),
            onClick = onSignIn,
        )
    }
}
