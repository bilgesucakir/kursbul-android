package com.kursbul.app.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.platform.openInBrowser
import com.kursbul.app.ui.components.AuthFrame
import com.kursbul.app.ui.components.BirthDateFields
import com.kursbul.app.ui.components.ChoiceTiles
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.textRes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.SignUpAccountType
import com.kursbul.core.validation.ValidationError

/** Kaydınızı tamamlayın: the form after Google or Apple said SIGNUP_REQUIRED, prefilled; then `POST /auth/social/complete`. */
@Composable
fun SocialSignupScreen(onBack: () -> Unit) {
    val vm = appViewModel { c, _ -> SocialSignupViewModel(c.backend, c.sessionManager, c.pendingSignup) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val versions = (s.legal as? LegalLoad.Ready)?.versions

    AuthFrame(title = stringResource(R.string.social_title), forProvider = s.accountType == SignUpAccountType.PROVIDER_MANAGER) {
        s.error?.let { MessageBox(MessageKind.ERROR, it.text()) }
        if (s.expired) {
            if (s.error == null) MessageBox(MessageKind.ERROR, stringResource(R.string.error_invalid_signup_token))
            PrimaryButton(text = stringResource(R.string.action_back_to_sign_in), onClick = onBack)
            return@AuthFrame
        }
        (s.legal as? LegalLoad.Failed)?.let { failed ->
            MessageBox(MessageKind.ERROR, failed.error.text())
            QuietButton(text = stringResource(R.string.action_retry), onClick = vm::loadLegalVersions)
        }
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4), modifier = Modifier.fillMaxWidth()) {
            Text(text = s.email, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
            KursbulTextField(
                label = stringResource(R.string.field_first_name),
                value = s.firstName,
                onValueChange = vm::onFirstName,
                error = s.firstNameError?.let { stringResource(it.textRes()) },
                enabled = !s.busy,
            )
            KursbulTextField(
                label = stringResource(R.string.field_last_name),
                value = s.lastName,
                onValueChange = vm::onLastName,
                error = s.lastNameError?.let { stringResource(it.textRes()) },
                enabled = !s.busy,
            )
            BirthDateFields(
                day = s.day,
                month = s.month,
                year = s.year,
                onDay = vm::onDay,
                onMonth = vm::onMonth,
                onYear = vm::onYear,
                error = s.birthDateError?.takeIf { it != ValidationError.ADULT_REQUIRED }?.let { stringResource(it.textRes()) },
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
                text = stringResource(R.string.social_submit),
                onClick = vm::submit,
                enabled = s.terms && s.privacy && versions != null,
                busy = s.busy,
            )
        }
        QuietButton(text = stringResource(R.string.action_back_to_sign_in), onClick = onBack)
    }
}
