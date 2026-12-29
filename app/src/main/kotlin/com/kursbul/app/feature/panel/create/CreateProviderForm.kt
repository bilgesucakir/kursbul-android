package com.kursbul.app.feature.panel.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.courses.LabeledDropdown
import com.kursbul.app.feature.panel.courses.text
import com.kursbul.app.feature.panel.info.typeLabel
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SurfaceBox
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.panel.ProviderForms

/** Kurum paneli of an account without a kurum (web /panel/new): create one, or join one with an invitation code. */
@Composable
fun CreateProviderForm() {
    val vm = appViewModel(key = "provider-new") { c, _ -> CreateProviderViewModel(c.providerAdmin, c.panel::reload, c.panel::welcome) }
    val state by vm.state.collectAsStateWithLifecycle()
    SurfaceBox {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4)) {
            if (state.joining) JoinFields(state, vm) else CreateFields(state, vm)
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = KursbulTheme.colors.ink)

@Composable
private fun CreateFields(state: CreateProviderState, vm: CreateProviderViewModel) {
    val f = state.form
    Heading(stringResource(R.string.pnew_title))
    LabeledDropdown(
        label = stringResource(R.string.pinfo_type),
        options = ProviderForms.TYPES.map { it to typeLabel(it) },
        selected = f.providerType,
        onSelect = { v -> vm.edit { it.copy(providerType = v) } },
    )
    KursbulTextField(
        label = stringResource(R.string.pinfo_name),
        value = f.name,
        onValueChange = { v -> vm.edit { it.copy(name = v.take(ProviderForms.Limits.NAME)) } },
        error = state.errors["name"]?.text(),
        enabled = !state.busy,
    )
    MessageBox(kind = MessageKind.INFO, text = stringResource(R.string.pinfo_contact_public))
    KursbulTextField(
        label = stringResource(R.string.pinfo_phone),
        value = f.phone,
        onValueChange = { v -> vm.edit { it.copy(phone = v.take(ProviderForms.Limits.PHONE)) } },
        error = state.errors["phone"]?.text() ?: state.phoneError?.let { stringResource(it) },
        keyboardType = KeyboardType.Phone,
        enabled = !state.busy,
    )
    KursbulTextField(
        label = stringResource(R.string.pinfo_email),
        value = f.email,
        onValueChange = { v -> vm.edit { it.copy(email = v.take(ProviderForms.Limits.EMAIL)) } },
        error = state.errors["email"]?.text(),
        keyboardType = KeyboardType.Email,
        imeAction = ImeAction.Done,
        enabled = !state.busy,
    )
    state.error?.let { MessageBox(kind = MessageKind.ERROR, text = stringResource(it)) }
    PrimaryButton(text = stringResource(R.string.pnew_submit), onClick = vm::create, busy = state.busy, icon = R.drawable.ic_check)
    QuietButton(text = stringResource(R.string.pnew_have_code), onClick = { vm.switchTo(true) }, enabled = !state.busy)
}

@Composable
private fun JoinFields(state: CreateProviderState, vm: CreateProviderViewModel) {
    Heading(stringResource(R.string.pnew_code_title))
    Text(stringResource(R.string.pnew_code_intro), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
    KursbulTextField(
        label = stringResource(R.string.pnew_code_label),
        value = state.code,
        onValueChange = vm::code,
        error = state.codeError?.let { stringResource(it) },
        imeAction = ImeAction.Done,
        enabled = !state.busy,
    )
    PrimaryButton(text = stringResource(R.string.pnew_code_submit), onClick = vm::join, busy = state.busy, icon = R.drawable.ic_check)
    QuietButton(text = stringResource(R.string.pnew_back), onClick = { vm.switchTo(false) }, enabled = !state.busy)
}
